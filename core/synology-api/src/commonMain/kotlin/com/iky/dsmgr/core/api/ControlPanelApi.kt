package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmNotification
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.DsmUserInfo
import com.iky.dsmgr.core.model.ScheduledTask
import com.iky.dsmgr.core.model.SharedFolderInfo
import com.iky.dsmgr.core.model.SshSettings
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

@Serializable
private data class TaskItemDto(
    val id: Int = 0,
    val name: String = "",
    val owner: String = "",
    val type: String = "",
    val enable: Boolean = false,
    @SerialName("next_trigger_time")
    val nextTriggerTime: String = "",
)

@Serializable
private data class TaskListDataDto(
    val tasks: List<TaskItemDto> = emptyList(),
)

@Serializable
private data class ShareAdditionalDto(
    @SerialName("enable_recycle_bin")
    val enableRecycleBin: Boolean? = null,
    val encryption: Int? = null,
)

@Serializable
private data class ShareItemDto(
    val name: String = "",
    @SerialName("vol_path")
    val volPath: String = "",
    val desc: String = "",
    @SerialName("enable_recycle_bin")
    val enableRecycleBin: Boolean = false,
    val encryption: Int = 0,
    val additional: ShareAdditionalDto? = null,
)

@Serializable
private data class CoreShareListDataDto(
    val shares: List<ShareItemDto> = emptyList(),
)

@Serializable
private data class UserItemDto(
    val name: String = "",
    val description: String = "",
    val email: String = "",
    val expired: String = "normal",
)

@Serializable
private data class UserListDataDto(
    val users: List<UserItemDto> = emptyList(),
)

@Serializable
private data class TerminalDataDto(
    @SerialName("enable_telnet")
    val enableTelnet: Boolean = false,
    @SerialName("enable_ssh")
    val enableSsh: Boolean = false,
    @SerialName("ssh_port")
    val sshPort: Int = 22,
)

class ControlPanelApi(
    private val client: SynologyApiClient,
) {
    private fun taskSchedulerCandidates(): List<ResolvedEndpoint> {
        val resolved = client.registry.resolve(CoreApiSpecs.TaskScheduler)
        val path = resolved?.path ?: "entry.cgi"
        val versions = buildList {
            if (resolved != null) add(resolved.version)
            add(2)
            add(1)
            add(3)
        }.distinct()
        return versions.map { ver ->
            ResolvedEndpoint(
                apiName = CoreApiSpecs.TaskScheduler.apiName,
                path = path,
                version = ver,
            )
        }
    }

    suspend fun listTasks(): DsmResult<List<ScheduledTask>> {
        val candidates = taskSchedulerCandidates()

        return safeCall(CoreApiSpecs.TaskScheduler.apiName) {
            var lastError: DsmError? = null
            for (endpoint in candidates) {
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "list",
                    extraParams = mapOf(
                        "offset" to "0",
                        "limit" to "200",
                        "sort_by" to "next_trigger_time",
                        "sort_direction" to "ASC",
                    ),
                )
                val envelope = DsmJson.decodeFromString(
                    SynoEnvelope.serializer(TaskListDataDto.serializer()),
                    raw,
                )
                if (envelope.success && envelope.data != null) {
                    return@safeCall DsmResult.Success(
                        envelope.data.tasks.map {
                            ScheduledTask(
                                id = it.id,
                                name = it.name,
                                owner = it.owner,
                                type = it.type,
                                enabled = it.enable,
                                nextTriggerTime = it.nextTriggerTime,
                            )
                        },
                    )
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                val code = envelope.error?.code
                if (code != 102 && code != 103 && code != 104) {
                    break
                }
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(CoreApiSpecs.TaskScheduler.apiName))
        }
    }

    suspend fun runTask(taskId: Int): DsmResult<Unit> {
        val candidates = taskSchedulerCandidates()

        return safeCall(CoreApiSpecs.TaskScheduler.apiName) {
            var lastError: DsmError? = null
            for (endpoint in candidates) {
                // DSM 7 expects [{"id":6}]; legacy DSM 6 expects [6]
                val dsm7Raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "run",
                    extraParams = mapOf("tasks" to """[{"id":$taskId}]"""),
                )
                val dsm7Env = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), dsm7Raw)
                if (dsm7Env.success) return@safeCall DsmResult.Success(Unit)

                if (dsm7Env.error?.code == 120) {
                    val legacyRaw = client.postAuthenticatedForm(
                        endpoint = endpoint,
                        method = "run",
                        extraParams = mapOf("tasks" to "[$taskId]"),
                    )
                    val legacyRes = decodeUnit(endpoint.apiName, legacyRaw)
                    if (legacyRes is DsmResult.Success) return@safeCall legacyRes
                    lastError = (legacyRes as DsmResult.Failure).error
                    break
                }

                lastError = SynoErrorMapper.map(endpoint.apiName, dsm7Env.error)
                val code = dsm7Env.error?.code
                if (code != 102 && code != 103 && code != 104) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(CoreApiSpecs.TaskScheduler.apiName))
        }
    }

    suspend fun setTaskEnabled(taskId: Int, enabled: Boolean): DsmResult<Unit> {
        val candidates = taskSchedulerCandidates()

        return safeCall(CoreApiSpecs.TaskScheduler.apiName) {
            var lastError: DsmError? = null
            for (endpoint in candidates) {
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "set_enable",
                    extraParams = mapOf("status" to """[{"id":$taskId,"enable":$enabled}]"""),
                )
                val env = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
                if (env.success) return@safeCall DsmResult.Success(Unit)
                lastError = SynoErrorMapper.map(endpoint.apiName, env.error)
                val code = env.error?.code
                if (code != 102 && code != 103 && code != 104) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(CoreApiSpecs.TaskScheduler.apiName))
        }
    }

    suspend fun listSharedFolders(): DsmResult<List<SharedFolderInfo>> {
        val endpoint = client.registry.resolve(CoreApiSpecs.CoreShare)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.CoreShare.apiName))

        return safeCall(endpoint.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list",
                extraParams = mapOf(
                    "shareType" to "all",
                    "additional" to """["encryption","recyclebin"]""",
                ),
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(CoreShareListDataDto.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                DsmResult.Success(
                    envelope.data.shares.map {
                        val recycleBin = it.additional?.enableRecycleBin ?: it.enableRecycleBin
                        val encryptionState = it.additional?.encryption ?: it.encryption
                        SharedFolderInfo(
                            name = it.name,
                            volPath = it.volPath,
                            description = it.desc,
                            enableRecycleBin = recycleBin,
                            isEncrypted = encryptionState > 0,
                        )
                    },
                )
            } else {
                DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, envelope.error))
            }
        }
    }

    suspend fun listUsers(): DsmResult<List<DsmUserInfo>> {
        val endpoint = client.registry.resolve(CoreApiSpecs.CoreUser)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.CoreUser.apiName))

        return safeCall(endpoint.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list",
                extraParams = mapOf(
                    "offset" to "0",
                    "limit" to "200",
                    "type" to "local",
                    "additional" to """["description","email","expired"]""",
                ),
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(UserListDataDto.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                DsmResult.Success(
                    envelope.data.users.map {
                        DsmUserInfo(
                            name = it.name,
                            description = it.description,
                            email = it.email,
                            expired = it.expired,
                        )
                    },
                )
            } else {
                DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, envelope.error))
            }
        }
    }

    suspend fun getSshSettings(): DsmResult<SshSettings> {
        val endpoint = client.registry.resolve(CoreApiSpecs.CoreTerminal)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.CoreTerminal.apiName))

        return safeCall(endpoint.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "get",
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(TerminalDataDto.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                DsmResult.Success(
                    SshSettings(
                        enabled = envelope.data.enableSsh,
                        port = envelope.data.sshPort,
                        enableTelnet = envelope.data.enableTelnet,
                    ),
                )
            } else {
                DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, envelope.error))
            }
        }
    }

    suspend fun setSshSettings(
        enabled: Boolean,
        port: Int,
        enableTelnet: Boolean = false,
    ): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.CoreTerminal)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.CoreTerminal.apiName))

        return safeCall(endpoint.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "set",
                extraParams = mapOf(
                    "enable_telnet" to enableTelnet.toString(),
                    "enable_ssh" to enabled.toString(),
                    "ssh_port" to port.toString(),
                ),
            )
            decodeUnit(endpoint.apiName, raw)
        }
    }

    suspend fun listNotifications(): DsmResult<List<DsmNotification>> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DsmNotify)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DsmNotify.apiName))

        return safeCall(endpoint.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "notify",
                extraParams = mapOf("action" to "load"),
            )
            val envelope = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
            if (!envelope.success || envelope.data == null) {
                return@safeCall DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, envelope.error))
            }
            val root = envelope.data as? JsonObject
            val arr = (root?.get("items") as? JsonArray)
                ?: (root?.get("notifications") as? JsonArray)
                ?: (envelope.data as? JsonArray)
                ?: JsonArray(emptyList())
            val items = arr.mapIndexedNotNull { idx, el ->
                val obj = el as? JsonObject ?: return@mapIndexedNotNull null
                val title = (obj["title"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val msgList = (obj["msg"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    ?.joinToString("\n")
                val message = msgList?.takeIf { it.isNotBlank() }
                    ?: (obj["msg"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["message"] as? JsonPrimitive)?.contentOrNull
                    ?: title
                if (title.isBlank() && message.isBlank()) return@mapIndexedNotNull null
                val timeSec = (obj["time"] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() } ?: 0L
                val level = (obj["level"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["type"] as? JsonPrimitive)?.contentOrNull
                    ?: "info"
                val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: "${timeSec}_${idx}_${message.hashCode()}"
                DsmNotification(
                    id = id,
                    title = title.ifBlank { "DSM" },
                    message = message,
                    timeEpochSec = timeSec,
                    level = level,
                )
            }.sortedByDescending { it.timeEpochSec }
            DsmResult.Success(items)
        }
    }

    suspend fun clearNotifications(): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DsmNotify)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DsmNotify.apiName))

        return safeCall(endpoint.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "notify",
                extraParams = mapOf("action" to "clear"),
            )
            decodeUnit(endpoint.apiName, raw)
        }
    }

    private fun decodeUnit(apiName: String, raw: String): DsmResult<Unit> {
        val envelope = DsmJson.decodeFromString(
            SynoEnvelope.serializer(JsonElement.serializer()),
            raw,
        )
        return if (envelope.success) {
            DsmResult.Success(Unit)
        } else {
            DsmResult.Failure(SynoErrorMapper.map(apiName, envelope.error))
        }
    }

    private suspend inline fun <T> safeCall(
        apiName: String,
        block: () -> DsmResult<T>,
    ): DsmResult<T> = try {
        block()
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        DsmResult.Failure(DsmError.Network(t.message ?: "Control Panel request failed: $apiName", t))
    }
}
