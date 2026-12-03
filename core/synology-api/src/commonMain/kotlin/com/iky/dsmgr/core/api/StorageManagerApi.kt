package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DiskDriveInfo
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.StorageOverviewSnapshot
import com.iky.dsmgr.core.model.StoragePoolInfo
import com.iky.dsmgr.core.model.StorageVolumeInfo
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

class StorageManagerApi(
    private val client: SynologyApiClient,
) {
    suspend fun loadOverview(): DsmResult<StorageOverviewSnapshot> {
        val endpoint = client.registry.resolve(CoreApiSpecs.StorageOverview)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.StorageOverview.apiName))

        return try {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "load_info",
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(JsonElement.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                val obj = envelope.data.jsonObject
                DsmResult.Success(
                    StorageOverviewSnapshot(
                        volumes = parseVolumes(obj),
                        pools = parsePools(obj),
                        disks = parseDisks(obj),
                    ),
                )
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.StorageOverview.apiName, envelope.error))
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            DsmResult.Failure(DsmError.Network(t.message ?: "Failed to load storage overview", t))
        }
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

    private fun parseDisks(obj: JsonObject): List<DiskDriveInfo> {
        val array = runCatching { obj["disks"]?.jsonArray }.getOrNull() ?: return emptyList()
        return array.mapNotNull { element ->
            val d = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            val id = d.stringValue("id") ?: return@mapNotNull null
            DiskDriveInfo(
                id = id,
                name = d.stringValue("name") ?: d.stringValue("longName") ?: id,
                model = d.stringValue("model")?.trim().orEmpty(),
                vendor = d.stringValue("vendor")?.trim().orEmpty(),
                serial = d.stringValue("serial")?.trim().orEmpty(),
                diskType = d.stringValue("diskType") ?: "",
                sizeBytes = d.longValue("size_total") ?: 0L,
                temperature = d.intValue("temp"),
                status = d.stringValue("status") ?: "unknown",
                smartStatus = d.stringValue("smart_status") ?: "unknown",
            )
        }
    }

    private fun JsonObject.stringValue(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.intValue(key: String): Int? =
        (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }

    private fun JsonObject.longValue(key: String): Long? =
        (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
}
