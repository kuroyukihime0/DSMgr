package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.data.ControlPanelRepository
import com.iky.dsmgr.core.data.DownloadStationRepository
import com.iky.dsmgr.core.data.LogCenterRepository
import com.iky.dsmgr.core.data.PackageRepository
import com.iky.dsmgr.core.data.StorageRepository
import com.iky.dsmgr.core.data.VmmRepository
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.toLocalizedMessage
import kotlinx.serialization.json.JsonObject

internal fun createSystemOpsTools(
    storageRepository: StorageRepository,
    packageRepository: PackageRepository,
    logCenterRepository: LogCenterRepository,
    controlPanelRepository: ControlPanelRepository,
    vmmRepository: VmmRepository,
    downloadStationRepository: DownloadStationRepository,
): List<DsmTool> = listOf(
    GetStorageHealthTool(storageRepository),
    ListPackagesTool(packageRepository),
    ControlPackageTool(packageRepository),
    GetSystemLogsTool(logCenterRepository),
    ListScheduledTasksTool(controlPanelRepository),
    ControlScheduledTaskTool(controlPanelRepository),
    GetControlPanelInfoTool(controlPanelRepository),
    ClearDsmNotificationsTool(controlPanelRepository),
    UpdateSshSettingsTool(controlPanelRepository),
    ListVmmGuestsTool(vmmRepository),
    ControlVmmGuestTool(vmmRepository),
    ListDownloadTasksTool(downloadStationRepository),
    CreateDownloadTaskTool(downloadStationRepository),
    ControlDownloadTaskTool(downloadStationRepository),
)

private class GetStorageHealthTool(
    private val storageRepository: StorageRepository,
) : DsmTool {
    override val name = "get_storage_health"
    override val displayTitle = "查询存储空间与硬盘健康"
    override val description = "Fetch detailed Synology storage health: volumes (filesystem, capacity, status), storage pools (RAID type, status), and physical disk drives (model, vendor, serial, capacity, temperature °C, status, SMART status)."
    override val inputSchema = jsonSchema()

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "获取存储池、卷与各硬盘温度/SMART 健康状态"

    override suspend fun execute(args: JsonObject): DsmToolResult =
        when (val res = storageRepository.loadOverview()) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                val snap = res.data
                val text = buildString {
                    appendLine("Volumes (${snap.volumes.size}):")
                    if (snap.volumes.isEmpty()) {
                        appendLine("  (none)")
                    } else {
                        snap.volumes.forEach { v ->
                            val pct = if (v.totalBytes > 0L) ((v.usedBytes * 100) / v.totalBytes) else 0L
                            val fs = v.fsType.ifBlank { "unknown" }
                            appendLine("- ${v.displayName} (id=${v.id}, fs=$fs, status=${v.status}): ${formatByteSize(v.usedBytes)} / ${formatByteSize(v.totalBytes)} ($pct%)")
                        }
                    }
                    appendLine()
                    appendLine("Storage Pools (${snap.pools.size}):")
                    if (snap.pools.isEmpty()) {
                        appendLine("  (none)")
                    } else {
                        snap.pools.forEach { p ->
                            appendLine("- ${p.id}: raid=${p.raidType.ifBlank { "unknown" }}, status=${p.status}")
                        }
                    }
                    appendLine()
                    appendLine("Physical Disks (${snap.disks.size}):")
                    if (snap.disks.isEmpty()) {
                        appendLine("  (none)")
                    } else {
                        snap.disks.forEach { d ->
                            val temp = d.temperature?.let { "${it}°C" } ?: "N/A"
                            val modelStr = listOf(d.vendor, d.model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Unknown" }
                            appendLine("- ${d.name} (id=${d.id}): $modelStr | ${d.diskType.ifBlank { "DISK" }} | ${formatByteSize(d.sizeBytes)} | temp=$temp | status=${d.status} | SMART=${d.smartStatus}")
                        }
                    }
                }
                DsmToolResult.ok(truncateOutput(text.trim()))
            }
        }
}

private class ListPackagesTool(
    private val packageRepository: PackageRepository,
) : DsmTool {
    override val name = "list_packages"
    override val displayTitle = "列出已安装套件"
    override val description = "List installed Synology DSM packages with package ID, display name, version, running status, and available update version."
    override val inputSchema = jsonSchema()

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "查询已安装的 DSM 套件及运行状态"

    override suspend fun execute(args: JsonObject): DsmToolResult =
        when (val res = packageRepository.listInstalled()) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("No installed packages found.")
                } else {
                    val running = res.data.count { it.isRunning }
                    val text = buildString {
                        appendLine("Installed packages: ${res.data.size} ($running running)")
                        res.data.forEach { pkg ->
                            val state = if (pkg.isRunning) "RUNNING" else pkg.status.uppercase()
                            val updatePart = pkg.availableUpdateVersion?.takeIf { it.isNotBlank() }?.let { " | update=v$it" }.orEmpty()
                            appendLine("- id=${pkg.id} | ${pkg.name} | v${pkg.version} | $state$updatePart")
                        }
                    }
                    DsmToolResult.ok(truncateOutput(text.trim()))
                }
            }
        }
}

private class ControlPackageTool(
    private val packageRepository: PackageRepository,
) : DsmTool {
    override val name = "control_package"
    override val displayTitle = "控制/升级 DSM 套件"
    override val description = "Start, stop, or upgrade an installed Synology DSM package by package ID."
    override val inputSchema = jsonSchema(
        required = listOf("package_id", "action"),
        properties = mapOf(
            "package_id" to stringProp("Package ID from list_packages, e.g. ContainerManager, SynologyPhotos"),
            "action" to stringProp("Lifecycle action", enumValues = listOf("start", "stop", "upgrade")),
        ),
    )

    override fun riskFor(args: JsonObject): AgentToolRisk =
        if (args.str("action").lowercase() == "upgrade") AgentToolRisk.DANGEROUS else AgentToolRisk.MUTATION

    override fun summaryFor(args: JsonObject): String {
        val verb = when (args.str("action").lowercase()) {
            "start" -> "启动"
            "stop" -> "停止"
            "upgrade" -> "升级"
            else -> args.str("action")
        }
        return "${verb}套件 ${args.str("package_id")}"
    }

    override fun previewFor(args: JsonObject): String =
        "package_id: ${args.str("package_id")}\naction: ${args.str("action").lowercase()}"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val pkgId = args.str("package_id")
        val action = args.str("action").lowercase()
        if (pkgId.isBlank()) return DsmToolResult.error("Parameter 'package_id' is required.")
        val res = when (action) {
            "start" -> packageRepository.start(pkgId)
            "stop" -> packageRepository.stop(pkgId)
            "upgrade" -> {
                val installed = when (val listRes = packageRepository.listInstalled()) {
                    is DsmResult.Success -> listRes.data
                    is DsmResult.Failure -> return DsmToolResult.error(
                        "Failed to verify package '$pkgId' before upgrade: ${listRes.error.toLocalizedMessage()}",
                    )
                }
                val matched = installed.firstOrNull { it.id == pkgId }
                    ?: return DsmToolResult.error("Package '$pkgId' not found in installed packages.")
                if (matched.availableUpdateVersion.isNullOrBlank()) {
                    return DsmToolResult.error("Package '$pkgId' (v${matched.version}) has no available update.")
                }
                packageRepository.upgrade(pkgId, matched.upgradeUrl)
            }
            else -> return DsmToolResult.error("Unsupported action '$action'. Use 'start', 'stop', or 'upgrade'.")
        }
        return when (res) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("Package '$pkgId' action '$action' succeeded.")
        }
    }
}

private class GetSystemLogsTool(
    private val logCenterRepository: LogCenterRepository,
) : DsmTool {
    override val name = "get_system_logs"
    override val displayTitle = "查询系统日志"
    override val description = "Fetch recent Synology DSM Log Center entries (timestamp, level, user, log type, message)."
    override val inputSchema = jsonSchema(
        properties = mapOf(
            "limit" to intProp("Number of recent log entries to fetch (default 50, max 200)"),
            "level" to stringProp("Optional level filter (case-insensitive substring, e.g. err, warn, info)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject): String {
        val limit = args.intOr("limit", 50).coerceIn(1, 200)
        val level = args.str("level")
        return if (level.isNotBlank()) "查询最近 $limit 条 $level 级别系统日志" else "查询最近 $limit 条 DSM 系统日志"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val limit = args.intOr("limit", 50).coerceIn(1, 200)
        val levelFilter = args.str("level")
        return when (val res = logCenterRepository.listLogs(limit)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                val filtered = if (levelFilter.isBlank()) {
                    res.data
                } else {
                    res.data.filter { it.level.contains(levelFilter, ignoreCase = true) }
                }
                if (filtered.isEmpty()) {
                    DsmToolResult.ok("No matching DSM system logs found.")
                } else {
                    val text = buildString {
                        appendLine("System logs (${filtered.size}):")
                        filtered.forEach { log ->
                            val userPart = if (log.user.isNotBlank()) " user=${log.user}" else ""
                            val typePart = if (log.logType.isNotBlank()) " [${log.logType}]" else ""
                            appendLine("[${log.time}] [${log.level.uppercase()}]$typePart$userPart ${log.description}")
                        }
                    }
                    DsmToolResult.ok(truncateOutput(text.trim()))
                }
            }
        }
    }
}

private class ListScheduledTasksTool(
    private val controlPanelRepository: ControlPanelRepository,
) : DsmTool {
    override val name = "list_scheduled_tasks"
    override val displayTitle = "列出计划任务"
    override val description = "List Synology DSM Task Scheduler tasks with ID, name, owner, type, enabled state, and next trigger time."
    override val inputSchema = jsonSchema()

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "查询 DSM 任务计划列表"

    override suspend fun execute(args: JsonObject): DsmToolResult =
        when (val res = controlPanelRepository.listTasks()) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("No scheduled tasks found.")
                } else {
                    val text = buildString {
                        appendLine("Scheduled tasks (${res.data.size}):")
                        res.data.forEach { t ->
                            val state = if (t.enabled) "ENABLED" else "DISABLED"
                            val next = t.nextTriggerTime.ifBlank { "-" }
                            appendLine("- id=${t.id} | ${t.name} | $state | owner=${t.owner} | type=${t.type} | next=$next")
                        }
                    }
                    DsmToolResult.ok(truncateOutput(text.trim()))
                }
            }
        }
}

private class ControlScheduledTaskTool(
    private val controlPanelRepository: ControlPanelRepository,
) : DsmTool {
    override val name = "control_scheduled_task"
    override val displayTitle = "控制计划任务"
    override val description = "Run, enable, or disable a DSM scheduled task by task ID."
    override val inputSchema = jsonSchema(
        required = listOf("task_id", "action"),
        properties = mapOf(
            "task_id" to intProp("Numeric task ID from list_scheduled_tasks"),
            "action" to stringProp("Action to perform", enumValues = listOf("run", "enable", "disable")),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.MUTATION
    override fun summaryFor(args: JsonObject): String {
        val verb = when (args.str("action").lowercase()) {
            "run" -> "立即运行"
            "enable" -> "启用"
            "disable" -> "禁用"
            else -> args.str("action")
        }
        return "${verb}计划任务 #${args.intOrNull("task_id") ?: "?"}"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val taskId = args.intOrNull("task_id")
            ?: return DsmToolResult.error("Parameter 'task_id' must be an integer.")
        val action = args.str("action").lowercase()
        val res = when (action) {
            "run" -> controlPanelRepository.runTask(taskId)
            "enable" -> controlPanelRepository.setTaskEnabled(taskId, true)
            "disable" -> controlPanelRepository.setTaskEnabled(taskId, false)
            else -> return DsmToolResult.error("Unsupported action '$action'. Use 'run', 'enable', or 'disable'.")
        }
        return when (res) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("Scheduled task #$taskId action '$action' succeeded.")
        }
    }
}

private class GetControlPanelInfoTool(
    private val controlPanelRepository: ControlPanelRepository,
) : DsmTool {
    override val name = "get_control_panel_info"
    override val displayTitle = "查询控制面板信息"
    override val description = "Query DSM Control Panel information: shared folders (volume path, recycle bin, encryption), DSM users, SSH/Telnet settings, and recent DSM system notifications/alerts."
    override val inputSchema = jsonSchema(
        properties = mapOf(
            "section" to stringProp(
                "Which section to fetch (default: all)",
                enumValues = listOf("all", "shared_folders", "users", "ssh", "notifications"),
            ),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject): String = when (args.str("section").lowercase()) {
        "shared_folders" -> "查询共享文件夹列表"
        "users" -> "查询 DSM 用户列表"
        "ssh" -> "查询 SSH / Telnet 配置"
        "notifications" -> "查询 DSM 系统告警通知"
        else -> "查询共享文件夹、用户、SSH 与系统通知"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val section = args.str("section").lowercase().ifBlank { "all" }
        if (section !in setOf("all", "shared_folders", "users", "ssh", "notifications")) {
            return DsmToolResult.error("Unsupported section '$section'. Use 'all', 'shared_folders', 'users', 'ssh', or 'notifications'.")
        }
        val text = buildString {
            if (section == "all" || section == "shared_folders") {
                when (val res = controlPanelRepository.listSharedFolders()) {
                    is DsmResult.Success -> {
                        appendLine("Shared Folders (${res.data.size}):")
                        res.data.forEach { sf ->
                            val flags = buildList {
                                if (sf.enableRecycleBin) add("recycle_bin")
                                if (sf.isEncrypted) add("encrypted")
                            }.joinToString(", ").ifBlank { "standard" }
                            appendLine("- ${sf.name} (${sf.volPath}) [$flags] ${sf.description}".trim())
                        }
                    }
                    is DsmResult.Failure -> appendLine("Shared Folders error: ${res.error.toLocalizedMessage()}")
                }
                appendLine()
            }
            if (section == "all" || section == "users") {
                when (val res = controlPanelRepository.listUsers()) {
                    is DsmResult.Success -> {
                        appendLine("DSM Users (${res.data.size}):")
                        res.data.forEach { u ->
                            val email = if (u.email.isNotBlank()) " <${u.email}>" else ""
                            appendLine("- ${u.name}$email | status=${u.expired} ${u.description}".trim())
                        }
                    }
                    is DsmResult.Failure -> appendLine("DSM Users error: ${res.error.toLocalizedMessage()}")
                }
                appendLine()
            }
            if (section == "all" || section == "ssh") {
                when (val res = controlPanelRepository.getSshSettings()) {
                    is DsmResult.Success -> {
                        val s = res.data
                        appendLine("Terminal / SSH Settings:")
                        appendLine("- SSH enabled=${s.enabled}, port=${s.port}, Telnet enabled=${s.enableTelnet}")
                    }
                    is DsmResult.Failure -> appendLine("SSH Settings error: ${res.error.toLocalizedMessage()}")
                }
                appendLine()
            }
            if (section == "all" || section == "notifications") {
                when (val res = controlPanelRepository.listNotifications()) {
                    is DsmResult.Success -> {
                        appendLine("DSM Notifications (${res.data.size}):")
                        if (res.data.isEmpty()) {
                            appendLine("- No unread system notifications.")
                        } else {
                            res.data.take(50).forEach { n ->
                                val title = n.title.takeIf { it.isNotBlank() }?.let { "$it: " }.orEmpty()
                                appendLine("- [${n.level.uppercase()}] $title${n.message}".trim())
                            }
                        }
                    }
                    is DsmResult.Failure -> appendLine("DSM Notifications error: ${res.error.toLocalizedMessage()}")
                }
            }
        }
        return DsmToolResult.ok(truncateOutput(text.trim()))
    }
}

private class ClearDsmNotificationsTool(
    private val controlPanelRepository: ControlPanelRepository,
) : DsmTool {
    override val name = "clear_dsm_notifications"
    override val displayTitle = "清空 DSM 系统通知"
    override val description = "Clear all DSM Control Panel / desktop system notifications (requires confirmation)."
    override val inputSchema = jsonSchema()

    override fun riskFor(args: JsonObject) = AgentToolRisk.DANGEROUS
    override fun summaryFor(args: JsonObject) = "清空所有 DSM 系统通知"
    override fun previewFor(args: JsonObject) = "CLEAR ALL DSM SYSTEM NOTIFICATIONS"

    override suspend fun execute(args: JsonObject): DsmToolResult =
        when (val res = controlPanelRepository.clearNotifications()) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("Cleared all DSM system notifications.")
        }
}

private class UpdateSshSettingsTool(
    private val controlPanelRepository: ControlPanelRepository,
) : DsmTool {
    override val name = "update_ssh_settings"
    override val displayTitle = "修改 SSH / Telnet 设置"
    override val description = "Enable or disable Synology DSM SSH/Telnet service and configure SSH port (security-sensitive, requires confirmation)."
    override val inputSchema = jsonSchema(
        required = listOf("enabled"),
        properties = mapOf(
            "enabled" to boolProp("Whether SSH service should be enabled"),
            "port" to intProp("SSH listening port (1-65535, default 22)"),
            "enable_telnet" to boolProp("Whether Telnet service should be enabled (default false)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.DANGEROUS
    override fun summaryFor(args: JsonObject): String {
        val enabled = args.boolOrNull("enabled") == true
        val port = args.intOrNull("port")
        val telnet = args.boolOrNull("enable_telnet") == true
        val portPart = port?.let { "，端口 $it" } ?: "（保持当前端口）"
        val telnetPart = if (telnet) "，并开启 Telnet" else ""
        return (if (enabled) "开启 SSH 服务$portPart" else "关闭 SSH 服务") + telnetPart
    }

    override fun previewFor(args: JsonObject): String {
        val enabled = args.boolOrNull("enabled") ?: false
        val port = args.intOrNull("port")?.toString() ?: "(keep current)"
        val telnet = args.boolOrNull("enable_telnet")?.toString() ?: "(keep current)"
        return "ssh_enabled: $enabled\nssh_port: $port\ntelnet_enabled: $telnet"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val enabled = args.boolOrNull("enabled")
            ?: return DsmToolResult.error("Parameter 'enabled' (boolean) is required.")
        val explicitPort = args.intOrNull("port")
        val explicitTelnet = args.boolOrNull("enable_telnet")
        if (explicitPort != null && explicitPort !in 1..65535) {
            return DsmToolResult.error("Parameter 'port' must be between 1 and 65535.")
        }
        val currentSettings = if (explicitPort == null || explicitTelnet == null) {
            when (val cur = controlPanelRepository.getSshSettings()) {
                is DsmResult.Success -> cur.data
                is DsmResult.Failure -> return DsmToolResult.error(
                    "Failed to read current SSH settings before updating: ${cur.error.toLocalizedMessage()}",
                )
            }
        } else {
            null
        }
        val finalPort = explicitPort ?: currentSettings!!.port
        val finalTelnet = explicitTelnet ?: currentSettings!!.enableTelnet
        return when (val res = controlPanelRepository.setSshSettings(enabled, finalPort, finalTelnet)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("SSH settings updated: enabled=$enabled, port=$finalPort, telnet=$finalTelnet.")
        }
    }
}

private class ListVmmGuestsTool(
    private val vmmRepository: VmmRepository,
) : DsmTool {
    override val name = "list_vmm_guests"
    override val displayTitle = "列出 VMM 虚拟机"
    override val description = "List Synology Virtual Machine Manager (VMM) virtual machines with ID, name, status, vCPU count, and RAM."
    override val inputSchema = jsonSchema()

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "查询 VMM 虚拟机列表与运行状态"

    override suspend fun execute(args: JsonObject): DsmToolResult =
        when (val res = vmmRepository.listGuests()) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("No VMM virtual machines found.")
                } else {
                    val text = buildString {
                        appendLine("VMM Virtual Machines (${res.data.size}):")
                        res.data.forEach { vm ->
                            val state = if (vm.isRunning) "RUNNING" else vm.status.uppercase()
                            appendLine("- id=${vm.id} | ${vm.name} | $state | ${vm.vcpuCount} vCPU | ${vm.vramMb} MB RAM ${vm.description}".trim())
                        }
                    }
                    DsmToolResult.ok(truncateOutput(text.trim()))
                }
            }
        }
}

private class ControlVmmGuestTool(
    private val vmmRepository: VmmRepository,
) : DsmTool {
    override val name = "control_vmm_guest"
    override val displayTitle = "控制 VMM 虚拟机"
    override val description = "Power on, gracefully shut down, or force power off a VMM virtual machine by guest ID."
    override val inputSchema = jsonSchema(
        required = listOf("guest_id", "action"),
        properties = mapOf(
            "guest_id" to stringProp("VM guest ID from list_vmm_guests"),
            "action" to stringProp("Power action", enumValues = listOf("power_on", "shutdown", "force_power_off")),
        ),
    )

    override fun riskFor(args: JsonObject): AgentToolRisk =
        if (args.str("action").lowercase() == "force_power_off") AgentToolRisk.DANGEROUS else AgentToolRisk.MUTATION

    override fun summaryFor(args: JsonObject): String {
        val verb = when (args.str("action").lowercase()) {
            "power_on" -> "开机"
            "shutdown" -> "正常关机"
            "force_power_off" -> "强制断电"
            else -> args.str("action")
        }
        return "虚拟机 ${args.str("guest_id")}：$verb"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val guestId = args.str("guest_id")
        val action = args.str("action").lowercase()
        if (guestId.isBlank()) return DsmToolResult.error("Parameter 'guest_id' is required.")
        val res = when (action) {
            "power_on" -> vmmRepository.powerOn(guestId)
            "shutdown" -> vmmRepository.shutdown(guestId)
            "force_power_off" -> vmmRepository.forcePowerOff(guestId)
            else -> return DsmToolResult.error("Unsupported action '$action'. Use 'power_on', 'shutdown', or 'force_power_off'.")
        }
        return when (res) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("VMM guest '$guestId' action '$action' succeeded.")
        }
    }
}

private class ListDownloadTasksTool(
    private val downloadStationRepository: DownloadStationRepository,
) : DsmTool {
    override val name = "list_download_tasks"
    override val displayTitle = "列出 Download Station 任务"
    override val description = "List Synology Download Station tasks with ID, title, status, progress, transfer speeds, and destination."
    override val inputSchema = jsonSchema()

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "查询 Download Station 下载任务列表"

    override suspend fun execute(args: JsonObject): DsmToolResult =
        when (val res = downloadStationRepository.listTasks()) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("No Download Station tasks found.")
                } else {
                    val text = buildString {
                        appendLine("Download tasks (${res.data.size}):")
                        res.data.forEach { t ->
                            val pct = (t.progressFraction * 100).toInt()
                            val downSpeed = formatByteSize(t.downloadSpeedBytesPerSec) + "/s"
                            val upSpeed = formatByteSize(t.uploadSpeedBytesPerSec) + "/s"
                            appendLine("- id=${t.id} | ${t.title} | ${t.status} | $pct% (${formatByteSize(t.downloadedBytes)} / ${formatByteSize(t.totalBytes)}) | ↓$downSpeed ↑$upSpeed | dest=${t.destination}")
                        }
                    }
                    DsmToolResult.ok(truncateOutput(text.trim()))
                }
            }
        }
}

private class CreateDownloadTaskTool(
    private val downloadStationRepository: DownloadStationRepository,
) : DsmTool {
    override val name = "create_download_task"
    override val displayTitle = "新建下载任务"
    override val description = "Create a new download task in Synology Download Station using an HTTP/HTTPS/FTP/Magnet URI."
    override val inputSchema = jsonSchema(
        required = listOf("uri"),
        properties = mapOf(
            "uri" to stringProp("Download URL or magnet link"),
            "destination" to stringProp("Optional destination folder path (without leading slash, e.g. downloads/movies)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.MUTATION
    override fun summaryFor(args: JsonObject) = "新建下载任务：${args.str("uri").take(60)}"
    override fun previewFor(args: JsonObject) = buildString {
        append("uri: ${args.str("uri")}")
        val dest = args.str("destination")
        if (dest.isNotBlank()) append("\ndestination: $dest")
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val uri = args.str("uri")
        if (uri.isBlank()) return DsmToolResult.error("Parameter 'uri' is required.")
        val destination = args.str("destination").takeIf { it.isNotBlank() }
        return when (val res = downloadStationRepository.createTask(uri, destination)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("Download task created for '$uri'.")
        }
    }
}

private class ControlDownloadTaskTool(
    private val downloadStationRepository: DownloadStationRepository,
) : DsmTool {
    override val name = "control_download_task"
    override val displayTitle = "控制下载任务"
    override val description = "Pause, resume, or delete a Download Station task by task ID."
    override val inputSchema = jsonSchema(
        required = listOf("task_id", "action"),
        properties = mapOf(
            "task_id" to stringProp("Task ID from list_download_tasks"),
            "action" to stringProp("Action to perform", enumValues = listOf("pause", "resume", "delete")),
        ),
    )

    override fun riskFor(args: JsonObject): AgentToolRisk =
        if (args.str("action").lowercase() == "delete") AgentToolRisk.DANGEROUS else AgentToolRisk.MUTATION

    override fun summaryFor(args: JsonObject): String {
        val verb = when (args.str("action").lowercase()) {
            "pause" -> "暂停"
            "resume" -> "继续"
            "delete" -> "删除"
            else -> args.str("action")
        }
        return "${verb}下载任务 ${args.str("task_id")}"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val taskId = args.str("task_id")
        val action = args.str("action").lowercase()
        if (taskId.isBlank()) return DsmToolResult.error("Parameter 'task_id' is required.")
        val res = when (action) {
            "pause" -> downloadStationRepository.pause(taskId)
            "resume" -> downloadStationRepository.resume(taskId)
            "delete" -> downloadStationRepository.delete(taskId)
            else -> return DsmToolResult.error("Unsupported action '$action'. Use 'pause', 'resume', or 'delete'.")
        }
        return when (res) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("Download task '$taskId' action '$action' succeeded.")
        }
    }
}
