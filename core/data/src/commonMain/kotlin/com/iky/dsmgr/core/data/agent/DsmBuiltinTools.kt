package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.api.TerminalConnectionState
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.ContainerRepository
import com.iky.dsmgr.core.data.DashboardRepository
import com.iky.dsmgr.core.data.FileStationRepository
import com.iky.dsmgr.core.data.currentEpochMillis
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.toLocalizedMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

fun createBuiltinDsmTools(
    authRepository: AuthRepository,
    dashboardRepository: DashboardRepository,
    containerRepository: ContainerRepository,
    fileStationRepository: FileStationRepository,
): List<DsmTool> = listOf(
    GetNasOverviewTool(authRepository, dashboardRepository),
    ListContainersTool(containerRepository),
    GetContainerLogsTool(containerRepository),
    GetContainerDetailTool(containerRepository),
    ControlContainerTool(containerRepository),
    ListComposeProjectsTool(containerRepository),
    CreateComposeProjectTool(containerRepository),
    ControlComposeProjectTool(containerRepository),
    ExecContainerShellTool(containerRepository),
    ListFilesTool(fileStationRepository),
    ReadTextFileTool(fileStationRepository),
)

private fun JsonObject.str(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

private fun JsonObject.intOr(key: String, default: Int): Int =
    (this[key] as? JsonPrimitive)?.intOrNull ?: default

private fun truncateOutput(text: String, maxChars: Int = 12_000): String {
    if (text.length <= maxChars) return text
    return text.take(maxChars) + "\n... [output truncated, total ${text.length} chars]"
}

private val AnsiEscapeRegex = Regex("\u001B\\[[0-?]*[ -/]*[@-~]|\u001B\\][^\u0007]*\u0007")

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

        val prefix = "__DSMGR_DONE_"
        val suffix = "${currentEpochMillis()}__"
        val sentinel = "$prefix$suffix"
        val sentinelRegex = Regex("(^|\\n)${Regex.escape(sentinel)}:(-?\\d+)\\n")

        return coroutineScope {
            val session = containerRepository.openTerminal(
                containerName = containerName,
                command = shell,
                scope = this,
            ) ?: return@coroutineScope DsmToolResult.error("Not connected to Synology NAS.")

            val outputMutex = Mutex()
            val outputBuilder = StringBuilder()
            val completionDeferred = CompletableDeferred<Int?>()

            val collector = launch {
                try {
                    session.outputChunks.collect { chunk ->
                        val cleaned = AnsiEscapeRegex.replace(chunk, "").replace("\r", "")
                        val matchCode = outputMutex.withLock {
                            outputBuilder.append(cleaned)
                            val match = sentinelRegex.find(outputBuilder)
                            match?.groupValues?.getOrNull(2)?.toIntOrNull()
                        }
                        if (matchCode != null && !completionDeferred.isCompleted) {
                            completionDeferred.complete(matchCode)
                        }
                    }
                } finally {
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

                // Allow initial shell prompt to settle, then clear pre-command noise safely.
                delay(300L)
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
                val statusLine = when {
                    exitCode != null -> "Exit code: $exitCode"
                    !timedOut -> "Completed"
                    else -> "Timed out after 15s (partial output returned)"
                }
                DsmToolResult.ok("$statusLine\n$cleanStdout".trim())
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                DsmToolResult.error("Shell execution failed: ${t.message}")
            } finally {
                collector.cancel()
                session.close()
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
        val path = args.str("path").ifEmpty { "/" }.takeUnless { it == "/" }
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
        return when (val res = fileStationRepository.readTextPreview(path)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok(truncateOutput(res.data))
        }
    }
}
