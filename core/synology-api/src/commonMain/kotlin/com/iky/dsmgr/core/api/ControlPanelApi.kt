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
    @SerialName("app_name")
    val appName: String = "",
    val app: String = "",
    val action: String = "",
    val operation: String = "",
    val cmd: String = "",
    val extra: JsonElement? = null,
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
                        envelope.data.tasks.map { dto ->
                            ScheduledTask(
                                id = dto.id,
                                name = dto.name,
                                owner = dto.owner,
                                type = dto.type,
                                enabled = dto.enable,
                                nextTriggerTime = dto.nextTriggerTime,
                                appName = DsmTaskSchedulerParser.resolveAppName(dto),
                                action = DsmTaskSchedulerParser.resolveAction(dto),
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
                val rawTitle = (obj["title"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val rawMessage = extractRawNotificationMessage(obj)
                if (rawTitle.isBlank() && rawMessage.isBlank()) return@mapIndexedNotNull null
                val (parsedTitle, parsedMessage) = DsmNotificationParser.format(rawTitle, rawMessage)
                val timeSec = (obj["time"] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() } ?: 0L
                val level = (obj["level"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["type"] as? JsonPrimitive)?.contentOrNull
                    ?: inferNotificationLevel(rawTitle)
                val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: "${timeSec}_${idx}_${rawMessage.hashCode()}"
                DsmNotification(
                    id = id,
                    title = parsedTitle.ifBlank { "DSM" },
                    message = parsedMessage,
                    timeEpochSec = timeSec,
                    level = level,
                )
            }.sortedByDescending { it.timeEpochSec }
            DsmResult.Success(items)
        }
    }

    private fun extractRawNotificationMessage(obj: JsonObject): String {
        val msgEl = obj["msg"]
        when (msgEl) {
            is JsonArray -> {
                val joined = msgEl.mapNotNull { item ->
                    when (item) {
                        is JsonPrimitive -> item.contentOrNull
                        is JsonObject -> item.toString()
                        else -> null
                    }
                }.filter { it.isNotBlank() }.joinToString("\n")
                if (joined.isNotBlank()) return joined
            }
            is JsonObject -> return msgEl.toString()
            is JsonPrimitive -> {
                val s = msgEl.contentOrNull.orEmpty()
                if (s.isNotBlank()) return s
            }
            else -> Unit
        }
        return (obj["message"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    }

    private fun inferNotificationLevel(rawTitle: String): String {
        val lower = rawTitle.lowercase()
        return when {
            lower.contains("alarm") || lower.contains("fail") || lower.contains("crash") ||
                lower.contains("error") || lower.contains("critical") || lower.contains("overheat") -> "error"
            lower.contains("warn") || lower.contains("outofdate") || lower.contains("degraded") ||
                lower.contains("full") || lower.contains("expire") || lower.contains("block") -> "warning"
            else -> "info"
        }
    }

    suspend fun clearNotifications(): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DsmNotify)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DsmNotify.apiName))

        return safeCall(endpoint.apiName) {
            val attempts = listOf(
                mapOf("action" to "apply", "clean" to "all"),
                mapOf("action" to "clean"),
            )
            var lastError: DsmError? = null
            for (params in attempts) {
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "notify",
                    extraParams = params,
                )
                val envelope = DsmJson.decodeFromString(
                    SynoEnvelope.serializer(JsonElement.serializer()),
                    raw,
                )
                if (envelope.success) {
                    return@safeCall DsmResult.Success(Unit)
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                if (envelope.error?.code != 120) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(endpoint.apiName))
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

internal object DsmNotificationParser {

    private data class NotificationTemplate(
        val title: String,
        val render: (Map<String, String>) -> String,
    )

    private val internalParamPrefixes = listOf(
        "DESKTOP_NOTIFY_",
        "MAIL_",
        "PUSH_",
        "HTML_",
    )

    private val paramDisplayNames = mapOf(
        "HOSTNAME" to "主机",
        "OSNAME" to "系统",
        "NUMBER" to "数量",
        "COUNT" to "数量",
        "PACKAGE" to "套件",
        "PKG_NAME" to "套件",
        "VOLUME" to "存储空间",
        "VOL_NAME" to "存储空间",
        "DISK" to "硬盘",
        "DISK_ID" to "硬盘",
        "POOL" to "存储池",
        "USER" to "用户",
        "USERNAME" to "用户",
        "IP" to "IP",
        "TASK" to "任务",
        "TASK_NAME" to "任务",
        "SHARE" to "共享文件夹",
        "VERSION" to "版本",
        "TEMP" to "温度",
        "TEMPERATURE" to "温度",
        "REASON" to "原因",
        "ERROR" to "错误",
    )

    private val knownTemplates: Map<String, NotificationTemplate> = mapOf(
        "SecurityScanPackageOutOfDate" to NotificationTemplate("安全顾问：套件有可用更新") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            val num = p["NUMBER"] ?: p["COUNT"]
            val core = if (!num.isNullOrBlank()) {
                "$host 检测到 $num 个已安装套件存在安全或版本更新，建议前往套件中心升级。"
            } else {
                "$host 检测到部分已安装套件需要更新，建议前往套件中心升级。"
            }
            appendTimeMeta(core, p)
        },
        "SecurityScanAlarm" to NotificationTemplate("安全顾问：发现安全警告") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            val num = p["NUMBER"] ?: p["COUNT"]
            val core = if (!num.isNullOrBlank()) {
                "$host 安全顾问扫描发现 $num 项需要注意的安全风险，请及时排查。"
            } else {
                "$host 安全顾问扫描发现安全风险，请及时排查。"
            }
            appendTimeMeta(core, p)
        },
        "SecurityScanWarn" to NotificationTemplate("安全顾问：安全提醒") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            appendTimeMeta("$host 安全顾问检测到需要关注的安全配置项。", p)
        },
        "SecurityScanFinish" to NotificationTemplate("安全顾问：扫描完成") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            appendTimeMeta("$host 安全顾问已完成系统安全扫描。", p)
        },
        "SystemUpdate" to NotificationTemplate("DSM 系统更新可用") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            val ver = p["VERSION"]
            val core = if (!ver.isNullOrBlank()) "$host 有新的 DSM 版本（$ver）可供更新。" else "$host 有新的 DSM 系统更新可用。"
            appendTimeMeta(core, p)
        },
        "PackageUpdate" to NotificationTemplate("套件中心：有可用更新") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            val pkg = p["PACKAGE"] ?: p["PKG_NAME"]
            val core = if (!pkg.isNullOrBlank()) "$host 上的套件「$pkg」有新版本可用。" else "$host 上有套件可更新。"
            appendTimeMeta(core, p)
        },
        "VolumeDegraded" to NotificationTemplate("存储空间已降级") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            val vol = p["VOLUME"] ?: p["VOL_NAME"] ?: p["POOL"] ?: "存储空间"
            appendTimeMeta("$host 的 $vol 已降级，请立即检查硬盘状态并备份数据。", p)
        },
        "VolumeCrashed" to NotificationTemplate("存储空间损毁") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            val vol = p["VOLUME"] ?: p["VOL_NAME"] ?: "存储空间"
            appendTimeMeta("$host 的 $vol 已损毁，请尽快联系技术支持或恢复备份。", p)
        },
        "VolumeFull" to NotificationTemplate("存储空间容量不足") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            val vol = p["VOLUME"] ?: p["VOL_NAME"] ?: "存储空间"
            appendTimeMeta("$host 的 $vol 可用空间不足，请及时清理或扩容。", p)
        },
        "DiskHealth" to NotificationTemplate("硬盘健康状态提醒") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            val disk = p["DISK"] ?: p["DISK_ID"] ?: "硬盘"
            appendTimeMeta("$host 的 $disk 存在健康异常，请检查 S.M.A.R.T. 信息。", p)
        },
        "AutoBlock" to NotificationTemplate("IP 已被自动封锁") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            val ip = p["IP"]
            val core = if (!ip.isNullOrBlank()) "$host 已自动封锁异常登录来源 IP：$ip。" else "$host 触发了自动封锁策略。"
            appendTimeMeta(core, p)
        },
        "ImproperShutdown" to NotificationTemplate("系统异常关机") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            appendTimeMeta("$host 上次发生意外断电或异常关机，建议检查电源与 UPS 状态。", p)
        },
        "UPSOnBattery" to NotificationTemplate("UPS 切换至电池供电") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            appendTimeMeta("$host 检测到市电中断，已切换至 UPS 电池供电。", p)
        },
        "UPSPowerRestored" to NotificationTemplate("UPS 市电已恢复") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            appendTimeMeta("$host 市电供电已恢复正常。", p)
        },
        "BackupSuccess" to NotificationTemplate("备份任务已完成") { p ->
            val task = p["TASK"] ?: p["TASK_NAME"]
            val core = if (!task.isNullOrBlank()) "备份任务「$task」已成功完成。" else "备份任务已成功完成。"
            appendTimeMeta(core, p)
        },
        "BackupFail" to NotificationTemplate("备份任务失败") { p ->
            val task = p["TASK"] ?: p["TASK_NAME"]
            val core = if (!task.isNullOrBlank()) "备份任务「$task」执行失败，请检查日志详情。" else "备份任务执行失败，请检查日志详情。"
            appendTimeMeta(core, p)
        },
        "CertificateExpire" to NotificationTemplate("SSL 证书即将过期") { p ->
            val host = p["HOSTNAME"] ?: "NAS"
            appendTimeMeta("$host 的 SSL 证书即将到期，请及时续期。", p)
        },
    )

    fun format(rawTitle: String, rawMessage: String): Pair<String, String> {
        val trimmedTitle = rawTitle.trim()
        val colonSuffix = trimmedTitle.substringAfterLast(':')
        val cleanKey = if (!trimmedTitle.contains(' ') && colonSuffix.isNotEmpty()) {
            colonSuffix
        } else if (knownTemplates.containsKey(colonSuffix)) {
            colonSuffix
        } else {
            trimmedTitle
        }
        val parsedParams = parseParamMap(rawMessage)
        val template = knownTemplates[cleanKey]
            ?: knownTemplates.entries.firstOrNull { (k, _) -> k.equals(cleanKey, ignoreCase = true) }?.value

        if (template != null && parsedParams != null) {
            return template.title to template.render(parsedParams)
        }
        if (template != null && rawMessage.isBlank()) {
            return template.title to template.render(emptyMap())
        }

        val finalTitle = template?.title ?: humanizeKey(cleanKey).ifBlank { "DSM" }
        val finalMessage = if (parsedParams != null) {
            formatGenericParams(parsedParams).ifBlank { finalTitle }
        } else {
            rawMessage.trim().ifBlank { finalTitle }
        }
        return finalTitle to finalMessage
    }

    private fun parseParamMap(raw: String): Map<String, String>? {
        val lines = raw.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val merged = LinkedHashMap<String, String>()
        var parsedAny = false
        for (line in lines) {
            if (!line.startsWith("{") || !line.endsWith("}")) continue
            val jsonObj = runCatching {
                DsmJson.parseToJsonElement(line) as? JsonObject
            }.getOrNull() ?: continue
            parsedAny = true
            for ((k, v) in jsonObj) {
                val normalizedKey = k.trim().removePrefix("%").removeSuffix("%").trim().uppercase()
                if (normalizedKey.isEmpty()) continue
                if (internalParamPrefixes.any { normalizedKey.startsWith(it, ignoreCase = true) }) continue
                val value = when (v) {
                    is JsonPrimitive -> v.contentOrNull?.trim().orEmpty()
                    is JsonArray -> v.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
                        .filter { it.isNotEmpty() }
                        .joinToString(", ")
                    else -> ""
                }
                if (value.isNotEmpty()) {
                    merged[normalizedKey] = value
                }
            }
        }
        return if (parsedAny) merged else null
    }

    private fun appendTimeMeta(base: String, params: Map<String, String>): String {
        val os = params["OSNAME"]
        val date = params["DATE"]
        val time = params["TIME"]
        val dateTime = listOfNotNull(date, time).joinToString(" ").trim()
        val meta = listOfNotNull(
            os?.takeIf { it.isNotBlank() },
            dateTime.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        return if (meta.isNotEmpty()) "$base（$meta）" else base
    }

    private fun formatGenericParams(params: Map<String, String>): String {
        val date = params["DATE"]
        val time = params["TIME"]
        val dateTime = listOfNotNull(date, time).joinToString(" ").trim()
        val parts = mutableListOf<String>()
        for ((key, value) in params) {
            if (key == "DATE" || key == "TIME") continue
            val label = paramDisplayNames[key.uppercase()] ?: humanizeKey(key)
            parts.add("$label: $value")
        }
        if (dateTime.isNotEmpty()) {
            parts.add("时间: $dateTime")
        }
        return parts.joinToString(" · ")
    }

    private fun humanizeKey(raw: String): String {
        if (raw.isBlank()) return ""
        // Keep already readable text containing spaces or non-ASCII characters (e.g. Chinese) as-is
        if (raw.any { it == ' ' || it.code > 127 }) return raw
        val spaced = raw
            .replace('_', ' ')
            .replace(Regex("([a-z0-9])([A-Z])"), "$1 $2")
            .replace(Regex("([A-Z]+)([A-Z][a-z])"), "$1 $2")
            .replace(Regex("\\s+"), " ")
            .trim()
        return spaced
    }
}

private object DsmTaskSchedulerParser {

    private val knownAppDisplayNames = mapOf(
        "SYNO.SDS.Backup.Application" to "Hyper Backup",
        "SYNO.SDS.Backup.Client.Main" to "Hyper Backup",
        "SYNO.SDS.HyperBackup.Application" to "Hyper Backup",
        "SYNO.SDS.StorageManager.Application" to "Storage Manager",
        "SYNO.SDS.Storage.Application" to "Storage Manager",
        "SYNO.SDS.TaskScheduler.Application" to "Task Scheduler",
        "SYNO.SDS.AdminCenter.Application" to "Control Panel",
        "SYNO.SDS.SnapshotReplication.Application" to "Snapshot Replication",
        "SYNO.SDS.DisasterRecovery.Application" to "Snapshot Replication",
        "SYNO.SDS.ActiveBackup.Application" to "Active Backup",
        "SYNO.SDS.ActiveBackup.Overview" to "Active Backup",
        "SYNO.SDS.CloudSync.Application" to "Cloud Sync",
        "SYNO.SDS.SynologyDrive.Application" to "Synology Drive",
        "SYNO.SDS.AntivirusEssential.Application" to "Antivirus Essential",
        "SYNO.SDS.SecurityScan.Application" to "Security Advisor",
        "SYNO.SDS.FileBrowser.Application" to "File Station",
        "SYNO.SDS.Photos.Application" to "Synology Photos",
        "SYNO.SDS.Docker.Application" to "Container Manager",
        "SYNO.SDS.ContainerManager.Application" to "Container Manager",
        "SYNO.SDS.Virtualization.Application" to "Virtual Machine Manager",
        "SYNO.SDS.DownloadStation.Application" to "Download Station",
        "SYNO.SDS.PkgManApp.Instance" to "Package Center",
        "TaskScheduler" to "Task Scheduler",
        "Backup" to "Hyper Backup",
    )

    private val knownTypeActions = mapOf(
        "script" to "User-defined script",
        "user-defined script" to "User-defined script",
        "recycle" to "Empty Recycle Bin",
        "service" to "Service",
        "beep" to "Beep Control",
    )

    fun resolveAppName(dto: TaskItemDto): String {
        val extraObj = dto.extra as? JsonObject
        val raw = firstNonBlank(
            dto.appName,
            extraObj.stringField("app_name"),
            dto.app,
            extraObj.stringField("app"),
        )
        if (raw.isEmpty()) return ""
        knownAppDisplayNames[raw]?.let { return it }
        knownAppDisplayNames.entries.firstOrNull { (k, _) -> k.equals(raw, ignoreCase = true) }?.let { return it.value }
        if (raw.startsWith("SYNO.SDS.", ignoreCase = true)) {
            val core = raw.substringAfter("SYNO.SDS.", "")
                .removeSuffix(".Application")
                .removeSuffix(".Instance")
                .removeSuffix(".Main")
                .replace('.', ' ')
                .replace(Regex("([a-z0-9])([A-Z])"), "$1 $2")
                .trim()
            if (core.isNotEmpty()) return core
        }
        return raw
    }

    fun resolveAction(dto: TaskItemDto): String {
        val extraObj = dto.extra as? JsonObject
        val direct = firstNonBlank(
            dto.action,
            dto.operation,
            extraObj.stringField("action"),
            extraObj.stringField("operation"),
            dto.cmd,
        )
        if (direct.isNotEmpty()) return direct

        val scriptLine = extraObj.stringField("script")
            .lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("#!") }
            .orEmpty()
        if (scriptLine.isNotEmpty()) {
            return if (scriptLine.length > 80) "${scriptLine.take(80)}…" else scriptLine
        }

        val normalizedType = dto.type.trim().lowercase()
        return knownTypeActions[normalizedType].orEmpty()
    }

    private fun JsonObject?.stringField(key: String): String {
        val el = this?.get(key) as? JsonPrimitive ?: return ""
        return el.contentOrNull?.trim().orEmpty()
    }

    private fun firstNonBlank(vararg candidates: String): String =
        candidates.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
}
