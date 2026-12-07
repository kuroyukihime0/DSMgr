package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ConnectedUser
import com.iky.dsmgr.core.model.DashboardSnapshot
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.DsmSystemInfo
import com.iky.dsmgr.core.model.StoragePoolInfo
import com.iky.dsmgr.core.model.StorageVolumeInfo
import com.iky.dsmgr.core.model.SystemUtilization
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

class DashboardApi(
    private val client: SynologyApiClient,
) {
    suspend fun fetchSnapshot(includeStorageAndConnections: Boolean = true): DsmResult<DashboardSnapshot> {
        val requests = buildList {
            client.registry.resolve(CoreApiSpecs.DsmInfo)?.let {
                add(CompoundSubRequest(it.apiName, "getinfo", it.version))
            }
            client.registry.resolve(CoreApiSpecs.SystemPower)?.let {
                add(CompoundSubRequest(it.apiName, "info", it.version))
            }
            client.registry.resolve(CoreApiSpecs.SystemUtilization)?.let {
                add(
                    CompoundSubRequest(
                        api = it.apiName,
                        method = "get",
                        version = it.version,
                        params = mapOf(
                            "type" to "current".toJsonPrimitive(),
                            "resource" to JsonArray(
                                listOf("cpu", "memory", "network").map(String::toJsonPrimitive),
                            ),
                        ),
                    ),
                )
            }
            if (includeStorageAndConnections) {
                client.registry.resolve(CoreApiSpecs.StorageOverview)?.let {
                    add(CompoundSubRequest(it.apiName, "load_info", it.version))
                }
                client.registry.resolve(CoreApiSpecs.CurrentConnection)?.let {
                    add(CompoundSubRequest(it.apiName, "list", it.version))
                }
            }
        }

        if (requests.isEmpty()) {
            return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.EntryRequest.apiName))
        }

        val compoundResult = client.executeCompound(requests = requests, mode = "parallel", stopWhenError = false)
        return when (compoundResult) {
            is DsmResult.Failure -> compoundResult
            is DsmResult.Success -> runCatching {
                parseSnapshot(compoundResult.data)
            }.fold(
                onSuccess = { it },
                onFailure = { DsmResult.Failure(DsmError.Network(it.message ?: "Failed to parse dashboard", it)) },
            )
        }
    }

    suspend fun reboot(): DsmResult<Unit> = executePowerAction("reboot")

    suspend fun shutdown(): DsmResult<Unit> = executePowerAction("shutdown")

    private suspend fun executePowerAction(method: String): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.SystemPower)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.SystemPower.apiName))
        return try {
            val raw = client.postAuthenticatedForm(endpoint = endpoint, method = method)
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(JsonElement.serializer()),
                raw,
            )
            if (envelope.success) {
                DsmResult.Success(Unit)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.SystemPower.apiName, envelope.error))
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            DsmResult.Failure(DsmError.Network(t.message ?: "Power action failed", t))
        }
    }

    private fun parseSnapshot(items: List<CompoundItemResultDto>): DsmResult<DashboardSnapshot> {
        var systemInfo: DsmSystemInfo? = null
        var coreSystemTemp: Int? = null
        var coreSystemTempWarn: Boolean? = null
        var utilization: SystemUtilization? = null
        var volumes: List<StorageVolumeInfo> = emptyList()
        var pools: List<StoragePoolInfo> = emptyList()
        var connections: List<ConnectedUser> = emptyList()
        var anySucceeded = false
        var firstError: DsmError? = null

        items.forEach { item ->
            if (!item.success || item.data == null) {
                val mapped = SynoErrorMapper.map(item.api, item.error)
                if (mapped is DsmError.SessionExpired) {
                    return DsmResult.Failure(mapped)
                }
                if (firstError == null) firstError = mapped
                return@forEach
            }
            anySucceeded = true
            val obj = runCatching { item.data.jsonObject }.getOrNull() ?: return@forEach
            when (item.api) {
                CoreApiSpecs.DsmInfo.apiName -> {
                    val dto = runCatching { DsmJson.decodeFromJsonElement(DsmInfoDataDto.serializer(), obj) }.getOrNull()
                    if (dto != null) {
                        systemInfo = DsmSystemInfo(
                            model = dto.model,
                            versionString = dto.versionString,
                            ramMb = dto.ram,
                            temperature = dto.temperature,
                            temperatureWarn = dto.temperatureWarn,
                            uptimeSeconds = dto.uptime,
                            hostname = dto.hostname?.takeIf { it.isNotBlank() },
                        )
                    }
                }

                CoreApiSpecs.SystemPower.apiName -> {
                    // DSM Control Panel > Info Center reads thermal status from SYNO.Core.System (sys_temp),
                    // which is more accurate than SYNO.DSM.Info (temperature) on certain hardware / DIY builds.
                    coreSystemTemp = obj.intValue("sys_temp")?.takeIf { it > 0 }
                    coreSystemTempWarn = obj.booleanValue("sys_tempwarn")
                }

                CoreApiSpecs.SystemUtilization.apiName -> {
                    utilization = parseUtilization(obj)
                }

                CoreApiSpecs.StorageOverview.apiName -> {
                    volumes = parseVolumes(obj)
                    pools = parsePools(obj)
                }

                CoreApiSpecs.CurrentConnection.apiName -> {
                    connections = parseConnections(obj)
                }
            }
        }

        if (!anySucceeded && firstError != null) {
            return DsmResult.Failure(firstError!!)
        }

        val resolvedSystemInfo = systemInfo?.let { info ->
            if (coreSystemTemp != null) {
                info.copy(
                    temperature = coreSystemTemp,
                    temperatureWarn = coreSystemTempWarn ?: info.temperatureWarn,
                )
            } else {
                info
            }
        }

        return DsmResult.Success(
            DashboardSnapshot(
                systemInfo = resolvedSystemInfo,
                utilization = utilization,
                volumes = volumes,
                pools = pools,
                connections = connections,
            ),
        )
    }

    private fun parseUtilization(obj: JsonObject): SystemUtilization {
        val cpu = obj["cpu"] as? JsonObject
        val userLoad = cpu?.intValue("user_load") ?: 0
        val systemLoad = cpu?.intValue("system_load") ?: 0
        val totalCpu = (userLoad + systemLoad).coerceIn(0, 100)

        val mem = obj["memory"] as? JsonObject
        val memUsage = mem?.intValue("real_usage") ?: 0
        val memTotal = mem?.longValue("memory_size") ?: 0L
        val memUsed = if (memTotal > 0) (memTotal * memUsage) / 100L else 0L

        val netList = runCatching { obj["network"]?.jsonArray }.getOrNull().orEmpty()
        val totalNet = netList
            .mapNotNull { runCatching { it.jsonObject }.getOrNull() }
            .firstOrNull { it.stringValue("device") == "total" }
            ?: netList.firstOrNull()?.let { runCatching { it.jsonObject }.getOrNull() }

        val rx = totalNet?.longValue("rx") ?: 0L
        val tx = totalNet?.longValue("tx") ?: 0L

        return SystemUtilization(
            cpuTotalPercent = totalCpu,
            cpuUserPercent = userLoad,
            cpuSystemPercent = systemLoad,
            memoryUsagePercent = memUsage.coerceIn(0, 100),
            memoryTotalKb = memTotal,
            memoryUsedKb = memUsed,
            networkRxBytesPerSec = rx,
            networkTxBytesPerSec = tx,
        )
    }

    private fun parseVolumes(obj: JsonObject): List<StorageVolumeInfo> {
        val array = runCatching { obj["volumes"]?.jsonArray }.getOrNull() ?: return emptyList()
        return array.mapNotNull { element ->
            val v = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            val id = v.stringValue("id") ?: return@mapNotNull null
            val sizeObj = runCatching { v["size"]?.jsonObject }.getOrNull()
            StorageVolumeInfo(
                id = id,
                displayName = v.stringValue("display_name") ?: id.replace("_", " ").replaceFirstChar(Char::uppercaseChar),
                status = v.stringValue("status") ?: "unknown",
                fsType = v.stringValue("fs_type") ?: "",
                totalBytes = sizeObj?.longValue("total") ?: 0L,
                usedBytes = sizeObj?.longValue("used") ?: 0L,
            )
        }
    }

    private fun parsePools(obj: JsonObject): List<StoragePoolInfo> {
        val array = runCatching { obj["storagePools"]?.jsonArray }.getOrNull() ?: return emptyList()
        return array.mapNotNull { element ->
            val p = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            val id = p.stringValue("id") ?: return@mapNotNull null
            StoragePoolInfo(
                id = id,
                status = p.stringValue("status") ?: "unknown",
                raidType = p.stringValue("raidType") ?: "",
            )
        }
    }

    private fun parseConnections(obj: JsonObject): List<ConnectedUser> {
        val array = runCatching { obj["items"]?.jsonArray }.getOrNull() ?: return emptyList()
        return array.mapNotNull { element ->
            val c = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            ConnectedUser(
                username = c.stringValue("who") ?: "unknown",
                ipAddress = c.stringValue("from") ?: "-",
                protocol = c.stringValue("type") ?: "DSM",
                connectedAt = c.stringValue("time") ?: "",
            )
        }
    }

    private fun JsonObject.stringValue(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.intValue(key: String): Int? =
        (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }

    private fun JsonObject.longValue(key: String): Long? =
        (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }

    private fun JsonObject.booleanValue(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.let { it.booleanOrNull ?: it.contentOrNull?.toBooleanStrictOrNull() }
}
