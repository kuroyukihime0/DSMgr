package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.api.TerminalConnectionState
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.ContainerRepository
import com.iky.dsmgr.core.data.ControlPanelRepository
import com.iky.dsmgr.core.data.DashboardRepository
import com.iky.dsmgr.core.data.DownloadStationRepository
import com.iky.dsmgr.core.data.FileStationRepository
import com.iky.dsmgr.core.data.HostShellManager
import com.iky.dsmgr.core.data.HostShellSpec
import com.iky.dsmgr.core.data.HostShellStatus
import com.iky.dsmgr.core.data.LogCenterRepository
import com.iky.dsmgr.core.data.PackageRepository
import com.iky.dsmgr.core.data.PhotosRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.data.StorageRepository
import com.iky.dsmgr.core.data.TransferRepository
import com.iky.dsmgr.core.data.VmmRepository
import com.iky.dsmgr.core.data.currentEpochMillis
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.toLocalizedMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject

fun createBuiltinDsmTools(
    authRepository: AuthRepository,
    dashboardRepository: DashboardRepository,
    containerRepository: ContainerRepository,
    hostShellManager: HostShellManager? = null,
    preferencesRepository: PreferencesRepository? = null,
    fileStationRepository: FileStationRepository,
    transferRepository: TransferRepository,
    storageRepository: StorageRepository,
    packageRepository: PackageRepository,
    logCenterRepository: LogCenterRepository,
    controlPanelRepository: ControlPanelRepository,
    vmmRepository: VmmRepository,
    downloadStationRepository: DownloadStationRepository,
    photosRepository: PhotosRepository,
): List<DsmTool> = buildList {
    // 系统概览、进程监控与等待工具
    add(GetNasOverviewTool(authRepository, dashboardRepository))
    add(ListSystemProcessesTool(dashboardRepository))
    add(WaitSecondsTool())
    // Docker 容器、Compose 与镜像
    add(ListContainersTool(containerRepository))
    add(GetContainerLogsTool(containerRepository))
    add(GetContainerDetailTool(containerRepository))
    add(ControlContainerTool(containerRepository))
    add(ListComposeProjectsTool(containerRepository))
    add(GetComposeProjectTool(containerRepository))
    add(CreateComposeProjectTool(containerRepository))
    add(UpdateComposeProjectTool(containerRepository))
    add(ControlComposeProjectTool(containerRepository))
    add(ListDockerImagesTool(containerRepository))
    add(ManageDockerImageTool(containerRepository))
    add(ExecContainerShellTool(containerRepository))
    if (hostShellManager != null && preferencesRepository != null) {
        add(ExecHostShellTool(containerRepository, hostShellManager, preferencesRepository))
    }
    // File Station（读/写/分享链接）
    add(ListFilesTool(fileStationRepository))
    add(ReadTextFileTool(fileStationRepository))
    addAll(createFileStationExtraTools(fileStationRepository, transferRepository))
    // Synology Photos 相册
    addAll(createPhotosTools(photosRepository))
    // 存储健康、套件中心、日志中心、控制面板、VMM 虚拟机、Download Station
    addAll(
        createSystemOpsTools(
            storageRepository = storageRepository,
            packageRepository = packageRepository,
            logCenterRepository = logCenterRepository,
            controlPanelRepository = controlPanelRepository,
            vmmRepository = vmmRepository,
            downloadStationRepository = downloadStationRepository,
        ),
    )
}

private val AnsiEscapeRegex = Regex("\u001B\\[[0-?]*[ -/]*[@-~]|\u001B\\][^\u0007]*\u0007")

private class WaitSecondsTool : DsmTool {
    override val name = "wait_seconds"
    override val displayTitle = "等待指定时间"
    override val description = "Pause execution for a specified number of seconds (1-120) before the next tool call, e.g. waiting for a restarted container, package, or VM to finish initializing before inspecting logs or health."
    override val inputSchema = jsonSchema(
        required = listOf("seconds"),
        properties = mapOf(
            "seconds" to intProp("Duration to wait in seconds (1 to 120)"),
            "reason" to stringProp("Optional short explanation of what you are waiting for"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY

    override fun summaryFor(args: JsonObject): String {
        val sec = args.intOr("seconds", 0)
        val reason = args.str("reason")
        return if (reason.isNotBlank()) "等待 ${sec}s · $reason" else "等待 ${sec}s"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val sec = args.intOrNull("seconds")
            ?: return DsmToolResult.error("Parameter 'seconds' (integer 1..120) is required.")
        if (sec !in 1..120) {
            return DsmToolResult.error("Parameter 'seconds' must be between 1 and 120.")
        }
        val reason = args.str("reason")
        delay(sec * 1_000L)
        val detail = if (reason.isNotBlank()) " ($reason)" else ""
        return DsmToolResult.ok("Waited $sec seconds$detail. You can now proceed with the next check.")
    }
}

private class GetNasOverviewTool(
    private val authRepository: AuthRepository,
    private val dashboardRepository: DashboardRepository,
) : DsmTool {
    override val name = "get_nas_overview"
    override val displayTitle = "查询 NAS 概览与存储状态"
    override val description = "Fetch Synology NAS model, DSM version, CPU/RAM/network utilization, storage volumes, and active connections."
    override val inputSchema = jsonSchema()

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "获取 NAS 系统资源与存储卷健康状态"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val session = authRepository.activeSession.value
            ?: return DsmToolResult.error("Not connected to any Synology NAS.")
        return when (val res = dashboardRepository.fetchDashboard()) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                val snap = res.data
                val sys = snap.systemInfo ?: session.systemInfo
                val util = snap.utilization
                val text = buildString {
                    appendLine("Server: ${session.serverName} (${sys?.model ?: "Unknown"})")
                    appendLine("DSM Version: ${sys?.versionString ?: "Unknown"}")
                    if (sys?.temperature != null) appendLine("Temperature: ${sys.temperature}°C")
                    if (util != null) {
                        appendLine("CPU: ${util.cpuTotalPercent}% (user ${util.cpuUserPercent}%, sys ${util.cpuSystemPercent}%)")
                        appendLine("Memory: ${util.memoryUsagePercent}% (${util.memoryUsedKb / 1024} MB / ${util.memoryTotalKb / 1024} MB)")
                        appendLine("Network: RX ${util.networkRxBytesPerSec / 1024} KB/s, TX ${util.networkTxBytesPerSec / 1024} KB/s")
                    }
                    if (snap.volumes.isNotEmpty()) {
                        appendLine("Volumes:")
                        snap.volumes.forEach { v ->
                            val usedGb = v.usedBytes / (1024.0 * 1024.0 * 1024.0)
                            val totalGb = v.totalBytes / (1024.0 * 1024.0 * 1024.0)
                            val pct = if (v.totalBytes > 0) ((v.usedBytes * 100) / v.totalBytes) else 0
                            appendLine("- ${v.displayName} (${v.status}): ${usedGb.toInt()} GB / ${totalGb.toInt()} GB ($pct%)")
                        }
                    }
                    appendLine("Active connections: ${snap.connections.size}")
                }
                DsmToolResult.ok(text.trim())
            }
        }
    }
}

private class ListSystemProcessesTool(
    private val dashboardRepository: DashboardRepository,
) : DsmTool {
    override val name = "list_system_processes"
    override val displayTitle = "查询系统进程"
    override val description = "List active NAS system processes with PID, command name, CPU%, and memory usage to diagnose high CPU or RAM load."
    override val inputSchema = jsonSchema(
        properties = mapOf(
            "sort_by" to stringProp("Sort order (default: cpu)", enumValues = listOf("cpu", "memory")),
            "limit" to intProp("Max processes to return (default 25, max 100)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY

    override fun summaryFor(args: JsonObject): String {
        val sort = args.str("sort_by").ifBlank { "cpu" }
        val limit = args.intOr("limit", 25).coerceIn(1, 100)
        return "查询系统进程（按 $sort 排序，前 $limit 项）"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val rawSort = args.str("sort_by").lowercase().ifBlank { "cpu" }
        val normalizedSort = when (rawSort) {
            "cpu" -> "cpu"
            "memory", "mem" -> "memory"
            else -> return DsmToolResult.error("Invalid 'sort_by'. Use 'cpu' or 'memory'.")
        }
        val limit = args.intOr("limit", 25).coerceIn(1, 100)
        return when (val res = dashboardRepository.listProcesses()) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("No running processes reported.")
                } else {
                    val sorted = when (normalizedSort) {
                        "memory" -> res.data.sortedByDescending { it.memoryKb }
                        else -> res.data.sortedByDescending { it.cpuPermille }
                    }
                    val top = sorted.take(limit)
                    val text = buildString {
                        appendLine("System processes (total=${res.data.size}, showing top ${top.size} by $normalizedSort):")
                        top.forEach { p ->
                            val mem = formatByteSize(p.memoryKb * 1024L)
                            val st = if (p.status.isNotBlank()) " | status=${p.status}" else ""
                            appendLine("- pid=${p.pid} | ${p.command} | cpu=${p.cpuPercent}% | mem=$mem$st")
                        }
                    }
                    DsmToolResult.ok(truncateOutput(text.trim()))
                }
            }
        }
    }
}

private class ListContainersTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "list_containers"
    override val displayTitle = "列出 Docker 容器"
    override val description = "List all Docker containers in Synology Container Manager with running status, image, CPU%, and RAM usage."
    override val inputSchema = jsonSchema()

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "获取所有容器及运行状态"

    override suspend fun execute(args: JsonObject): DsmToolResult =
        when (val res = containerRepository.listContainers()) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("No containers found.")
                } else {
                    val lines = res.data.joinToString("\n") { c ->
                        val memMb = c.memoryBytes / (1024 * 1024)
                        val cpu = ((c.cpuPercent * 10).toInt() / 10.0)
                        val status = if (c.isRunning) "RUNNING" else "STOPPED"
                        "- ${c.name} | $status | image=${c.image} | CPU=${cpu}% | RAM=${memMb}MB"
                    }
                    DsmToolResult.ok("Total ${res.data.size} containers:\n$lines")
                }
            }
        }
}

private class GetContainerLogsTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "get_container_logs"
    override val displayTitle = "读取容器日志"
    override val description = "Fetch recent log lines of a specified Docker container."
    override val inputSchema = jsonSchema(
        required = listOf("name"),
        properties = mapOf(
            "name" to stringProp("Exact container name"),
            "limit" to intProp("Max number of recent log entries (default 60, max 200)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "读取容器 ${args.str("name")} 最近 ${args.intOr("limit", 60)} 条日志"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val name = args.str("name")
        if (name.isEmpty()) return DsmToolResult.error("Missing required parameter: name")
        val limit = args.intOr("limit", 60).coerceIn(1, 200)
        return when (val res = containerRepository.fetchLogs(name, limit)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("Container '$name' has no recent log entries.")
                } else {
                    val text = res.data.joinToString("\n") { "[${it.timestamp}] ${it.message}" }
                    DsmToolResult.ok(truncateOutput(text))
                }
            }
        }
    }
}

private class GetContainerDetailTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "get_container_detail"
    override val displayTitle = "查询容器详情"
    override val description = "Get detailed configuration (ports, volumes, env, network, entrypoint) of a Docker container."
    override val inputSchema = jsonSchema(
        required = listOf("name"),
        properties = mapOf("name" to stringProp("Exact container name")),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "查看容器 ${args.str("name")} 的详细配置"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val name = args.str("name")
        if (name.isEmpty()) return DsmToolResult.error("Missing required parameter: name")
        return when (val res = containerRepository.fetchContainerDetail(name)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok(truncateOutput(res.data))
        }
    }
}

private class ControlContainerTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "control_container"
    override val displayTitle = "操作容器生命周期"
    override val description = "Start, stop, restart, force_stop, or delete a Docker container by name."
    override val inputSchema = jsonSchema(
        required = listOf("name", "action"),
        properties = mapOf(
            "name" to stringProp("Exact container name"),
            "action" to stringProp("Action to perform", listOf("start", "stop", "restart", "force_stop", "delete")),
        ),
    )

    override fun riskFor(args: JsonObject): AgentToolRisk =
        when (args.str("action").lowercase()) {
            "delete", "force_stop" -> AgentToolRisk.DANGEROUS
            else -> AgentToolRisk.MUTATION
        }

    override fun summaryFor(args: JsonObject) = "对容器 ${args.str("name")} 执行 ${args.str("action")}"
    override fun previewFor(args: JsonObject) = "容器: ${args.str("name")}\n操作: ${args.str("action")}"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val name = args.str("name")
        val action = args.str("action").lowercase()
        if (name.isEmpty()) return DsmToolResult.error("Missing required parameter: name")
        val res = when (action) {
            "start" -> containerRepository.start(name)
            "stop" -> containerRepository.stop(name)
            "restart" -> containerRepository.restart(name)
            "force_stop" -> containerRepository.forceStop(name)
            "delete" -> containerRepository.deleteContainer(name)
            else -> return DsmToolResult.error("Unsupported action: $action")
        }
        return when (res) {
            is DsmResult.Success -> DsmToolResult.ok("Container '$name' action '$action' succeeded.")
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
        }
    }
}

private class ListComposeProjectsTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "list_compose_projects"
    override val displayTitle = "列出 Compose 项目"
    override val description = "List all Docker Compose projects managed in Synology Container Manager."
    override val inputSchema = jsonSchema()

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "获取所有 Compose 项目列表"

    override suspend fun execute(args: JsonObject): DsmToolResult =
        when (val res = containerRepository.listProjects()) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("No Compose projects found.")
                } else {
                    val text = res.data.joinToString("\n") { p ->
                        "- id=${p.id} | name=${p.name} | status=${p.status} | path=${p.path}"
                    }
                    DsmToolResult.ok(text)
                }
            }
        }
}

private class CreateComposeProjectTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "create_compose_project"
    override val displayTitle = "创建 Compose 项目"
    override val description = "Create a new Docker Compose project in Synology Container Manager with a docker-compose.yml definition."
    override val inputSchema = jsonSchema(
        required = listOf("name", "share_path", "yaml_content"),
        properties = mapOf(
            "name" to stringProp("Project name (alphanumeric/dash/underscore)"),
            "share_path" to stringProp("Target shared folder path on NAS, e.g. /docker/my-app"),
            "yaml_content" to stringProp("Complete docker-compose.yml YAML content"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.DANGEROUS
    override fun summaryFor(args: JsonObject) = "创建 Compose 项目 ${args.str("name")} (${args.str("share_path")})"
    override fun previewFor(args: JsonObject) = buildString {
        appendLine("项目名: ${args.str("name")}")
        appendLine("路径: ${args.str("share_path")}")
        appendLine("--- docker-compose.yml ---")
        append(args.str("yaml_content").take(1200))
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val name = args.str("name")
        val sharePath = args.str("share_path")
        val yaml = args.str("yaml_content")
        if (name.isEmpty() || sharePath.isEmpty() || yaml.isEmpty()) {
            return DsmToolResult.error("Missing required parameters: name, share_path, yaml_content")
        }
        validateNasAbsolutePath(sharePath, minSegments = 1)?.let {
            return DsmToolResult.error("Invalid 'share_path': $it")
        }
        return when (val res = containerRepository.createProject(name, sharePath, yaml)) {
            is DsmResult.Success -> DsmToolResult.ok("Compose project '$name' created at '$sharePath'.")
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
        }
    }
}

private class ControlComposeProjectTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "control_compose_project"
    override val displayTitle = "操作 Compose 项目"
    override val description = "Start, stop, restart, or build an existing Docker Compose project by project ID."
    override val inputSchema = jsonSchema(
        required = listOf("project_id", "action"),
        properties = mapOf(
            "project_id" to stringProp("Project ID from list_compose_projects"),
            "action" to stringProp("Action to execute", listOf("start", "stop", "restart", "build")),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.MUTATION
    override fun summaryFor(args: JsonObject) = "对 Compose 项目 ${args.str("project_id")} 执行 ${args.str("action")}"
    override fun previewFor(args: JsonObject) = "项目 ID: ${args.str("project_id")}\n操作: ${args.str("action")}"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val id = args.str("project_id")
        val action = args.str("action").lowercase()
        if (id.isEmpty()) return DsmToolResult.error("Missing required parameter: project_id")
        val res = when (action) {
            "start" -> containerRepository.startProject(id)
            "stop" -> containerRepository.stopProject(id)
            "restart" -> containerRepository.restartProject(id)
            "build" -> containerRepository.buildProject(id)
            else -> return DsmToolResult.error("Unsupported action: $action")
        }
        return when (res) {
            is DsmResult.Success -> DsmToolResult.ok("Compose project '$id' action '$action' succeeded.")
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
        }
    }
}

private suspend fun executeNonInteractiveTerminalCommand(
    containerRepository: ContainerRepository,
    containerName: String,
    shell: String,
    command: String,
    bootstrapCommand: String? = null,
): DsmToolResult {
    val nowMs = currentEpochMillis()
    val prefix = "__DSMGR_DONE_"
    val suffix = "${nowMs}__"
    val sentinel = "$prefix$suffix"
    val sentinelRegex = Regex("(^|\\n)${Regex.escape(sentinel)}:(-?\\d+)\\n")

    val readyPrefix = "__DSMGR_READY_"
    val readySuffix = "${nowMs}__"
    val readySentinel = "$readyPrefix$readySuffix"
    val readyRegex = Regex("(^|\\n)${Regex.escape(readySentinel)}\\n")

    return coroutineScope {
        val session = containerRepository.openTerminal(
            containerName = containerName,
            command = shell,
            scope = this,
        ) ?: return@coroutineScope DsmToolResult.error("Not connected to Synology NAS.")

        val outputMutex = Mutex()
        val maxCaptureChars = 256 * 1024
        val outputBuilder = StringBuilder()
        val readyDeferred = CompletableDeferred<Boolean>()
        val completionDeferred = CompletableDeferred<Int?>()

        val collector = launch {
            try {
                session.outputChunks.collect { chunk ->
                    val cleaned = AnsiEscapeRegex.replace(chunk, "").replace("\r", "")
                    var sawReady = false
                    val matchCode = outputMutex.withLock {
                        val tailChunk = if (cleaned.length > maxCaptureChars) {
                            cleaned.takeLast(maxCaptureChars)
                        } else {
                            cleaned
                        }
                        val overflow = (outputBuilder.length + tailChunk.length) - maxCaptureChars
                        if (overflow > 0) {
                            outputBuilder.deleteRange(0, overflow.coerceAtMost(outputBuilder.length))
                        }
                        outputBuilder.append(tailChunk)
                        val scanStart = (outputBuilder.length - cleaned.length - 128).coerceAtLeast(0)
                        if (!readyDeferred.isCompleted && readyRegex.containsMatchIn(outputBuilder.substring(scanStart))) {
                            sawReady = true
                        }
                        val match = sentinelRegex.find(outputBuilder, startIndex = scanStart)
                        match?.groupValues?.getOrNull(2)?.toIntOrNull()
                    }
                    if (sawReady && !readyDeferred.isCompleted) {
                        readyDeferred.complete(true)
                    }
                    if (matchCode != null && !completionDeferred.isCompleted) {
                        completionDeferred.complete(matchCode)
                    }
                }
            } finally {
                if (!readyDeferred.isCompleted) {
                    readyDeferred.complete(false)
                }
                if (!completionDeferred.isCompleted) {
                    completionDeferred.complete(null)
                }
            }
        }

        try {
            val finalState = withTimeoutOrNull(12_000L) {
                session.state.first {
                    it == TerminalConnectionState.Connected ||
                        it is TerminalConnectionState.Error ||
                        it is TerminalConnectionState.Closed
                }
            }
            if (finalState != TerminalConnectionState.Connected) {
                val reason = when (finalState) {
                    is TerminalConnectionState.Error -> finalState.message
                    is TerminalConnectionState.Closed -> "Terminal closed (${finalState.code ?: finalState.reason})"
                    else -> "Timed out connecting to container terminal"
                }
                return@coroutineScope DsmToolResult.error(reason)
            }

            // Allow initial shell prompt to settle.
            delay(250L)
            if (!bootstrapCommand.isNullOrBlank()) {
                session.sendInput("$bootstrapCommand\r")
                delay(200L)
                session.sendInput("printf '\\n%s%s\\n' '$readyPrefix' '$readySuffix'\r")
                val readyOk = withTimeoutOrNull(8_000L) { readyDeferred.await() }
                if (readyOk != true) {
                    val bootstrapOutput = outputMutex.withLock { truncateOutput(outputBuilder.toString().trim()) }
                    val detail = if (bootstrapOutput.isNotEmpty()) "\n$bootstrapOutput" else ""
                    val reason = if (readyOk == false) {
                        "Host shell bootstrap exited unexpectedly$detail"
                    } else {
                        "Timed out waiting for host shell bootstrap$detail"
                    }
                    return@coroutineScope DsmToolResult.error(reason)
                }
            }
            outputMutex.withLock { outputBuilder.clear() }

            // Separate command by newline (safe against trailing comments/semicolons) and split
            // the sentinel via printf format args so PTY echo never matches the sentinel regex.
            val wrapped = "$command\nprintf '\\n%s%s:%d\\n' '$prefix' '$suffix' \"\$?\"\r"
            session.sendInput(wrapped)

            val exitCode = withTimeoutOrNull(15_000L) { completionDeferred.await() }
            val timedOut = !completionDeferred.isCompleted

            val rawOutput = outputMutex.withLock { outputBuilder.toString() }
            val sentinelMatch = sentinelRegex.find(rawOutput)
            val beforeSentinel = if (sentinelMatch != null) {
                rawOutput.substring(0, sentinelMatch.range.first)
            } else {
                rawOutput
            }
            // Strip echoed command/printf lines if PTY echoed them back.
            val firstCmdLine = command.lineSequence().firstOrNull()?.trim().orEmpty()
            val cleanLines = beforeSentinel.lines().filterNot { line ->
                val t = line.trim()
                t.contains("printf '\\n%s%s:%d\\n'") ||
                    t.contains(prefix) ||
                    (firstCmdLine.isNotEmpty() && (t == firstCmdLine || t.endsWith("# $firstCmdLine") || t.endsWith("$ $firstCmdLine")))
            }
            val cleanStdout = truncateOutput(cleanLines.joinToString("\n").trim())
            when {
                exitCode != null -> DsmToolResult.ok("Exit code: $exitCode\n$cleanStdout".trim())
                timedOut -> DsmToolResult.ok("Timed out after 15s (partial output returned)\n$cleanStdout".trim())
                else -> DsmToolResult.error(
                    ("Terminal session closed before command completed" +
                        if (cleanStdout.isNotEmpty()) "\n$cleanStdout" else ""),
                )
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            DsmToolResult.error("Shell execution failed: ${t.message}")
        } finally {
            collector.cancel()
            session.close()
        }
    }
}

private class ExecContainerShellTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "exec_container_shell"
    override val displayTitle = "容器 Shell 执行命令"
    override val description = "Execute a non-interactive shell command inside a running Docker container via native Synology /docker/ws and return stdout + exit code."
    override val inputSchema = jsonSchema(
        required = listOf("container_name", "command"),
        properties = mapOf(
            "container_name" to stringProp("Exact running container name"),
            "command" to stringProp("Shell command to execute (must be non-interactive, e.g. 'nginx -t', 'ls -la /app')"),
            "description" to stringProp("Short 1-sentence human-readable summary of what this command does (in the user's language, e.g. '查看日志目录并检索 API 鉴权代码')"),
            "shell" to stringProp("Shell entrypoint (default '/bin/sh', e.g. '/bin/bash' or 'ash')"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.DANGEROUS
    override fun summaryFor(args: JsonObject) = "在容器 ${args.str("container_name")} 中执行命令"
    override fun previewFor(args: JsonObject): String {
        val shell = args.str("shell").ifEmpty { "/bin/sh" }
        return "容器: ${args.str("container_name")}\n入口: $shell\n命令: ${args.str("command")}"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val containerName = args.str("container_name")
        val command = args.str("command")
        val shell = args.str("shell").ifEmpty { "/bin/sh" }
        if (containerName.isEmpty() || command.isEmpty()) {
            return DsmToolResult.error("Missing required parameters: container_name, command")
        }
        return executeNonInteractiveTerminalCommand(
            containerRepository = containerRepository,
            containerName = containerName,
            shell = shell,
            command = command,
        )
    }
}

private class ExecHostShellTool(
    private val containerRepository: ContainerRepository,
    private val hostShellManager: HostShellManager,
    private val preferencesRepository: PreferencesRepository,
) : DsmTool {
    override val name = "exec_host_shell"
    override val displayTitle = "NAS 宿主机执行命令"
    override val description =
        "Execute a non-interactive shell command on the Synology NAS host via the DSMgr managed host-shell container (no SSH needed). Only available when the user has installed the managed host-shell container and allowed AI access."
    override val inputSchema = jsonSchema(
        required = listOf("command"),
        properties = mapOf(
            "command" to stringProp("Non-interactive host shell command (e.g. 'df -h', 'free -h', 'uname -a', 'uptime')"),
            "description" to stringProp("Short 1-sentence human-readable summary of what this command does (in the user's language, e.g. '检查宿主机磁盘占用与内存使用情况')"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.DANGEROUS
    override fun summaryFor(args: JsonObject) = "在 NAS 宿主机执行命令"
    override fun previewFor(args: JsonObject): String =
        "目标: NAS 宿主机 (${HostShellSpec.CONTAINER_NAME})\n命令: ${args.str("command")}"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val command = args.str("command")
        if (command.isEmpty()) {
            return DsmToolResult.error("Missing required parameter: command")
        }
        if (!preferencesRepository.hostShellAllowAiExec.value) {
            return DsmToolResult.error(
                "AI host-shell access is disabled in DSMgr Host Shell settings. Ask the user to enable it if needed.",
            )
        }
        val status = when (val inspected = hostShellManager.inspectStatus()) {
            is DsmResult.Failure -> return DsmToolResult.error(inspected.error.toLocalizedMessage())
            is DsmResult.Success -> inspected.data
        }
        val installed = when (status) {
            is HostShellStatus.Installed -> status
            HostShellStatus.NotInstalled -> return DsmToolResult.error(
                "Managed host-shell container is not installed yet. Ask the user to install it in DSMgr → Host Shell first.",
            )
            is HostShellStatus.Unavailable -> return DsmToolResult.error(
                "Container Manager is unavailable on this NAS: ${status.error.toLocalizedMessage()}",
            )
        }

        val leased = when (val res = hostShellManager.acquireSessionLease()) {
            is DsmResult.Failure -> return DsmToolResult.error(
                "Failed to start host-shell container: ${res.error.toLocalizedMessage()}",
            )
            is DsmResult.Success -> res.data
        }

        return try {
            executeNonInteractiveTerminalCommand(
                containerRepository = containerRepository,
                containerName = leased.containerName,
                shell = HostShellSpec.CONTAINER_PTY_ENTRYPOINT,
                bootstrapCommand = HostShellSpec.NON_INTERACTIVE_BOOTSTRAP_COMMAND,
                command = command,
            )
        } finally {
            withContext(NonCancellable) {
                runCatching {
                    hostShellManager.releaseSessionLease(
                        autoStop = preferencesRepository.hostShellAutoStopOnExit.value,
                        onlyIfWokenByLease = true,
                    )
                }
            }
        }
    }
}

private class ListFilesTool(
    private val fileStationRepository: FileStationRepository,
) : DsmTool {
    override val name = "list_files"
    override val displayTitle = "浏览 NAS 目录"
    override val description = "List shared folders (when path is empty or '/') or files inside a specific NAS directory."
    override val inputSchema = jsonSchema(
        properties = mapOf(
            "path" to stringProp("Directory path on NAS, e.g. '/' or '/docker'"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "列出目录 ${args.str("path").ifEmpty { "/" }}"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val rawPath = args.str("path").ifEmpty { "/" }
        val path = rawPath.takeUnless { it == "/" }
        if (path != null) {
            validateNasAbsolutePath(path, minSegments = 1)?.let { return DsmToolResult.error(it) }
        }
        return when (val res = fileStationRepository.listDirectory(path)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("Directory is empty.")
                } else {
                    val text = res.data.take(100).joinToString("\n") { e ->
                        val kind = if (e.isDirectory) "DIR " else "FILE"
                        "- [$kind] ${e.path} (${e.sizeBytes} bytes)"
                    }
                    DsmToolResult.ok(truncateOutput(text))
                }
            }
        }
    }
}

private class ReadTextFileTool(
    private val fileStationRepository: FileStationRepository,
) : DsmTool {
    override val name = "read_text_file"
    override val displayTitle = "读取 NAS 文本文件"
    override val description = "Read a text/config file (e.g. docker-compose.yml, nginx.conf, .env, logs) from Synology File Station."
    override val inputSchema = jsonSchema(
        required = listOf("path"),
        properties = mapOf("path" to stringProp("Absolute NAS file path, e.g. /docker/app/docker-compose.yml")),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "读取文件 ${args.str("path")}"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val path = args.str("path")
        if (path.isEmpty()) return DsmToolResult.error("Missing required parameter: path")
        validateNasAbsolutePath(path, minSegments = 2)?.let {
            return DsmToolResult.error("Invalid 'path': $it")
        }
        return when (val res = fileStationRepository.readTextPreview(path)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok(truncateOutput(res.data))
        }
    }
}

private class GetComposeProjectTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "get_compose_project"
    override val displayTitle = "读取 Compose 项目配置"
    override val description = "Fetch a Docker Compose project's metadata and full docker-compose.yml content by project ID."
    override val inputSchema = jsonSchema(
        required = listOf("project_id"),
        properties = mapOf(
            "project_id" to stringProp("Project ID from list_compose_projects"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "读取 Compose 项目 ${args.str("project_id")} 的 YAML 配置"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val projectId = args.str("project_id")
        if (projectId.isBlank()) return DsmToolResult.error("Parameter 'project_id' is required.")
        return when (val res = containerRepository.getProject(projectId)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                val p = res.data
                val text = buildString {
                    appendLine("Project: ${p.name} (id=${p.id})")
                    appendLine("Status: ${p.status} | running=${p.isRunning}")
                    appendLine("Path: ${p.path}")
                    appendLine("docker-compose.yml:")
                    appendLine(p.content)
                }
                DsmToolResult.ok(truncateOutput(text.trim()))
            }
        }
    }
}

private class UpdateComposeProjectTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "update_compose_project"
    override val displayTitle = "更新 Compose 项目配置"
    override val description = "Update the docker-compose.yml content of an existing Synology Container Manager Compose project."
    override val inputSchema = jsonSchema(
        required = listOf("project_id", "yaml_content"),
        properties = mapOf(
            "project_id" to stringProp("Project ID from list_compose_projects"),
            "yaml_content" to stringProp("Full updated docker-compose.yml content"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.DANGEROUS
    override fun summaryFor(args: JsonObject) = "更新 Compose 项目 ${args.str("project_id")} 的 YAML 配置"
    override fun previewFor(args: JsonObject): String {
        val id = args.str("project_id")
        val yaml = args.str("yaml_content").ifBlank { args.str("compose_yaml") }
        return "project_id: $id\n---\n${yaml.take(800)}"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val projectId = args.str("project_id")
        val yaml = args.str("yaml_content").ifBlank { args.str("compose_yaml") }
        if (projectId.isBlank() || yaml.isBlank()) {
            return DsmToolResult.error("Parameters 'project_id' and 'yaml_content' are required.")
        }
        return when (val res = containerRepository.updateProject(projectId, yaml)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("Compose project '$projectId' YAML updated. Use control_compose_project(action='build' or 'restart') to apply.")
        }
    }
}

private class ListDockerImagesTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "list_docker_images"
    override val displayTitle = "列出 Docker 镜像"
    override val description = "List local Docker images stored on Synology Container Manager with repository, tags, and size."
    override val inputSchema = jsonSchema()

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "查询本地 Docker 镜像列表"

    override suspend fun execute(args: JsonObject): DsmToolResult =
        when (val res = containerRepository.listImages()) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("No Docker images found.")
                } else {
                    val text = buildString {
                        appendLine("Docker images (${res.data.size}):")
                        res.data.forEach { img ->
                            val tags = img.tags.ifEmpty { listOf("<none>") }.joinToString(", ")
                            appendLine("- ${img.repository} [$tags] | ${formatByteSize(img.sizeBytes)} | id=${img.id.take(16)}")
                        }
                    }
                    DsmToolResult.ok(truncateOutput(text.trim()))
                }
            }
        }
}

private class ManageDockerImageTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "manage_docker_image"
    override val displayTitle = "拉取/删除 Docker 镜像"
    override val description = "Pull a Docker image from registry or delete a local Docker image by repository and tag."
    override val inputSchema = jsonSchema(
        required = listOf("action", "repository"),
        properties = mapOf(
            "action" to stringProp("Action to perform", enumValues = listOf("pull", "delete")),
            "repository" to stringProp("Image repository name, e.g. nginx, postgres, linuxserver/plex"),
            "tag" to stringProp("Image tag (default: latest)"),
        ),
    )

    override fun riskFor(args: JsonObject): AgentToolRisk =
        if (args.str("action").lowercase() == "delete") AgentToolRisk.DANGEROUS else AgentToolRisk.MUTATION

    override fun summaryFor(args: JsonObject): String {
        val verb = if (args.str("action").lowercase() == "delete") "删除镜像" else "拉取镜像"
        val tag = args.str("tag").ifBlank { "latest" }
        return "$verb ${args.str("repository")}:$tag"
    }

    override fun previewFor(args: JsonObject): String {
        val tag = args.str("tag").ifBlank { "latest" }
        return "action: ${args.str("action").lowercase()}\nimage: ${args.str("repository")}:$tag"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val action = args.str("action").lowercase()
        val repository = args.str("repository")
        val tag = args.str("tag").ifBlank { "latest" }
        if (repository.isBlank()) return DsmToolResult.error("Parameter 'repository' is required.")
        val res = when (action) {
            "pull" -> containerRepository.pullImage(repository, tag)
            "delete" -> containerRepository.deleteImage(repository, tag)
            else -> return DsmToolResult.error("Unsupported action '$action'. Use 'pull' or 'delete'.")
        }
        return when (res) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("Docker image '$repository:$tag' action '$action' succeeded.")
        }
    }
}
