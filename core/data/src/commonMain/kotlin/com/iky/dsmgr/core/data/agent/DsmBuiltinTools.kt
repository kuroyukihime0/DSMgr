package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.api.ContainerManagerApi
import com.iky.dsmgr.core.api.DockerImageRefUtils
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
import com.iky.dsmgr.core.data.TextFileEditEngine
import com.iky.dsmgr.core.data.TransferRepository
import com.iky.dsmgr.core.data.VmmRepository
import com.iky.dsmgr.core.data.currentEpochMillis
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.CreateContainerRequest
import com.iky.dsmgr.core.model.DockerEnvVariable
import com.iky.dsmgr.core.model.DockerPortBinding
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DockerVolumeBinding
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.ImageUpdateState
import com.iky.dsmgr.core.model.TextFileDocument
import com.iky.dsmgr.core.model.toLocalizedMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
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
    add(CreateContainerTool(containerRepository))
    add(ControlContainerTool(containerRepository))
    add(ListComposeProjectsTool(containerRepository))
    add(GetComposeProjectTool(containerRepository))
    add(CreateComposeProjectTool(containerRepository, fileStationRepository))
    add(UpdateComposeProjectTool(containerRepository))
    add(ControlComposeProjectTool(containerRepository))
    add(ListDockerImagesTool(containerRepository))
    add(CheckDockerImageUpdatesTool(containerRepository))
    add(UpdateDockerImageTool(containerRepository))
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

private val DOCKER_ENTITY_NAME_REGEX = Regex("""^[a-zA-Z0-9][a-zA-Z0-9_.-]{0,127}$""")
private val SENSITIVE_CONTAINER_ENV_REGEX = Regex(
    "(?i)(PASS|PWD|SECRET|TOKEN|KEY|AUTH|CREDENTIAL|PRIVATE|COOKIE|DSN|CERT|SIGNATURE)",
)
private val PREVIEW_URL_CREDENTIALS_REGEX = Regex(
    "(?i)([a-z][a-z0-9+.-]*://[^/\\s:@]+:)([^/\\s@]+)(@)",
)

private fun redactPreviewUrls(text: String): String =
    PREVIEW_URL_CREDENTIALS_REGEX.replace(text) { m -> "${m.groupValues[1]}***${m.groupValues[3]}" }

private fun isReservedHostShellName(name: String): Boolean {
    val trimmed = name.trim()
    return trimmed.equals(HostShellSpec.CONTAINER_NAME, ignoreCase = true) ||
        trimmed.startsWith("${HostShellSpec.CONTAINER_NAME}-", ignoreCase = true) ||
        trimmed.equals(HostShellSpec.PROJECT_NAME, ignoreCase = true) ||
        trimmed.startsWith("${HostShellSpec.PROJECT_NAME}-", ignoreCase = true)
}

private fun parsePortBindingSpec(raw: String): Result<DockerPortBinding> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Empty port binding"))
    val protoSplit = trimmed.split('/', limit = 2)
    val portPart = protoSplit[0].trim()
    val protocol = if (protoSplit.size == 2) protoSplit[1].trim().lowercase() else "tcp"
    if (protocol != "tcp" && protocol != "udp") {
        return Result.failure(IllegalArgumentException("Unsupported protocol '$protocol' in port '$raw' (use tcp or udp)."))
    }
    val parts = portPart.split(':')
    return when (parts.size) {
        1 -> {
            val containerPort = parts[0].trim().toIntOrNull()
                ?: return Result.failure(IllegalArgumentException("Invalid container port in '$raw'."))
            if (containerPort !in 1..65535) {
                return Result.failure(IllegalArgumentException("Container port out of range (1-65535) in '$raw'."))
            }
            Result.success(DockerPortBinding(hostPort = 0, containerPort = containerPort, protocol = protocol))
        }
        2 -> {
            val hostPort = parts[0].trim().toIntOrNull()
                ?: return Result.failure(IllegalArgumentException("Invalid host port in '$raw'."))
            val containerPort = parts[1].trim().toIntOrNull()
                ?: return Result.failure(IllegalArgumentException("Invalid container port in '$raw'."))
            if (hostPort !in 0..65535) {
                return Result.failure(IllegalArgumentException("Host port out of range (0-65535) in '$raw'."))
            }
            if (containerPort !in 1..65535) {
                return Result.failure(IllegalArgumentException("Container port out of range (1-65535) in '$raw'."))
            }
            Result.success(DockerPortBinding(hostPort = hostPort, containerPort = containerPort, protocol = protocol))
        }
        else -> Result.failure(
            IllegalArgumentException("Invalid port format '$raw'. Expected 'hostPort:containerPort[/tcp|udp]' or 'containerPort[/tcp|udp]'."),
        )
    }
}

private fun parseVolumeBindingSpec(raw: String): Result<DockerVolumeBinding> {
    val trimmed = raw.trim()
    val parts = trimmed.split(':')
    if (parts.size !in 2..3) {
        return Result.failure(
            IllegalArgumentException("Invalid volume format '$raw'. Expected '/nas/path:/container/path[:rw|ro]'."),
        )
    }
    val hostPath = parts[0].trim()
    val mountPoint = parts[1].trim()
    val mode = if (parts.size == 3) parts[2].trim().lowercase() else "rw"
    validateNasAbsolutePath(hostPath, minSegments = 1)?.let { err ->
        return Result.failure(IllegalArgumentException("Invalid host volume path '$hostPath': $err"))
    }
    ContainerManagerApi.validateContainerMountPoint(mountPoint)?.let { err ->
        return Result.failure(IllegalArgumentException(err))
    }
    if (mode != "rw" && mode != "ro") {
        return Result.failure(IllegalArgumentException("Invalid volume mode '$mode' in '$raw' (use rw or ro)."))
    }
    return Result.success(
        DockerVolumeBinding(
            hostPath = hostPath.trimEnd('/'),
            mountPoint = mountPoint,
            mode = mode,
        ),
    )
}

private fun parseEnvVarSpec(raw: String): Result<DockerEnvVariable> {
    val eqIdx = raw.indexOf('=')
    if (eqIdx <= 0) {
        return Result.failure(IllegalArgumentException("Invalid env format '$raw'. Expected 'KEY=VALUE'."))
    }
    val key = raw.substring(0, eqIdx).trim()
    val value = raw.substring(eqIdx + 1)
    if (key.isEmpty() || key.any { it.isWhitespace() || it.code < 0x20 || it == '\u007F' }) {
        return Result.failure(IllegalArgumentException("Invalid env key '$key' in '$raw'."))
    }
    return Result.success(DockerEnvVariable(key = key, value = value))
}

private class CreateContainerTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "create_container"
    override val displayTitle = "创建 Docker 容器"
    override val description = "Create a standalone Docker container in Synology Container Manager (automatically pulls the image if missing locally by default). Prefer create_compose_project for multi-service stacks."
    override val inputSchema = jsonSchema(
        required = listOf("name", "image"),
        properties = mapOf(
            "name" to stringProp("Unique container name (alphanumeric/dash/underscore/dot, e.g. my-redis)"),
            "image" to stringProp("Docker image reference, e.g. redis:7-alpine, nginx:latest, or ghcr.io/org/app:latest"),
            "ports" to stringArrayProp("Optional port mappings as strings: 'hostPort:containerPort[/tcp|udp]' or 'containerPort[/tcp|udp]' (hostPort=0 for auto-assign), e.g. ['8080:80', '5353:5353/udp']"),
            "volumes" to stringArrayProp("Optional NAS volume mounts as strings using shared-folder paths (without /volume1 prefix): '/nas/share/path:/container/path[:rw|ro]', e.g. ['/docker/redis/data:/data']"),
            "env" to stringArrayProp("Optional environment variables as 'KEY=VALUE' strings, e.g. ['TZ=Asia/Shanghai']"),
            "network_mode" to stringProp("Network mode: 'bridge' (default), 'host', 'none', or custom network name"),
            "restart_policy" to boolProp("Enable automatic restart on crash/reboot (default: true)"),
            "privileged" to boolProp("Run container in privileged mode (default: false)"),
            "memory_limit_mb" to intProp("Memory limit in MB (0 = unlimited, default: 0)"),
            "cmd" to stringProp("Optional command override string"),
            "start_immediately" to boolProp("Start the container immediately after creation (default: true)"),
            "auto_pull_image" to boolProp("Pull the image first if not already present locally (default: true)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.DANGEROUS

    override fun summaryFor(args: JsonObject) = "创建容器 ${args.str("name")} (${args.str("image")})"

    override fun previewFor(args: JsonObject) = buildString {
        appendLine("容器名: ${args.str("name")}")
        appendLine("镜像: ${args.str("image")}")
        val net = args.str("network_mode").ifBlank { "bridge" }
        appendLine("网络: $net")
        val ports = args.strList("ports")
        if (ports.isNotEmpty()) {
            val hostNote = if (net.equals("host", ignoreCase = true)) " (host 模式下将忽略)" else ""
            appendLine("端口: ${ports.joinToString(", ")}$hostNote")
        }
        val volumes = args.strList("volumes")
        if (volumes.isNotEmpty()) appendLine("挂载卷: ${volumes.joinToString(", ")}")
        val envs = args.strList("env")
        if (envs.isNotEmpty()) {
            val safeEnvs = envs.map { entry ->
                val idx = entry.indexOf('=')
                if (idx > 0) {
                    val k = entry.substring(0, idx).trim()
                    val v = entry.substring(idx + 1)
                    if (SENSITIVE_CONTAINER_ENV_REGEX.containsMatchIn(k) && v.isNotBlank()) {
                        "$k=***"
                    } else {
                        "$k=${redactPreviewUrls(v)}"
                    }
                } else {
                    redactPreviewUrls(entry)
                }
            }
            appendLine("环境变量: ${safeEnvs.joinToString(", ")}")
        }
        val memMb = args.intOrNull("memory_limit_mb") ?: 0
        if (memMb > 0) appendLine("内存限制: $memMb MB")
        if (args.boolOrNull("privileged") == true) appendLine("高权限模式: true")
        val cmd = args.str("cmd")
        if (cmd.isNotBlank()) appendLine("启动命令: ${redactPreviewUrls(cmd)}")
        appendLine("自动重启: ${args.boolOrNull("restart_policy") ?: true} | 立即启动: ${args.boolOrNull("start_immediately") ?: true} | 缺失自动拉取镜像: ${args.boolOrNull("auto_pull_image") ?: true}")
    }.trim()

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val name = args.str("name")
        val rawImage = args.str("image")
        if (name.isEmpty() || rawImage.isEmpty()) {
            return DsmToolResult.error("Missing required parameters: name, image")
        }
        if (!DOCKER_ENTITY_NAME_REGEX.matches(name)) {
            return DsmToolResult.error("Invalid container name '$name': must start with alphanumeric and contain only [a-zA-Z0-9_.-].")
        }
        if (isReservedHostShellName(name)) {
            return DsmToolResult.error("Refused: '$name' is reserved for DSMgr Host Shell.")
        }

        ContainerManagerApi.validateDockerImageRef(rawImage)?.let {
            return DsmToolResult.error(it)
        }
        val parsedImage = DockerImageRefUtils.parse(rawImage)
            ?: return DsmToolResult.error("Invalid Docker image reference: '$rawImage'.")
        val hasExplicitTagOrDigest = rawImage.contains('@') ||
            rawImage.lastIndexOf(':') > rawImage.lastIndexOf('/')
        val effectiveImage = if (hasExplicitTagOrDigest) rawImage else "$rawImage:latest"

        val networkMode = args.str("network_mode").ifBlank { "bridge" }
        val rawPorts = args.strictStrList("ports").getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'ports'") }
        val ports = mutableListOf<DockerPortBinding>()
        for (rawPort in rawPorts) {
            val parsed = parsePortBindingSpec(rawPort)
            if (parsed.isFailure) return DsmToolResult.error(parsed.exceptionOrNull()?.message ?: "Invalid port: $rawPort")
            ports += parsed.getOrThrow()
        }
        val rawVolumes = args.strictStrList("volumes").getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'volumes'") }
        val volumes = mutableListOf<DockerVolumeBinding>()
        for (rawVol in rawVolumes) {
            val parsed = parseVolumeBindingSpec(rawVol)
            if (parsed.isFailure) return DsmToolResult.error(parsed.exceptionOrNull()?.message ?: "Invalid volume: $rawVol")
            volumes += parsed.getOrThrow()
        }
        val rawEnvs = args.strictStrList("env").getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'env'") }
        val envVars = mutableListOf<DockerEnvVariable>()
        for (rawEnv in rawEnvs) {
            val parsed = parseEnvVarSpec(rawEnv)
            if (parsed.isFailure) return DsmToolResult.error(parsed.exceptionOrNull()?.message ?: "Invalid env: $rawEnv")
            envVars += parsed.getOrThrow()
        }

        val memoryLimitMb = args.strictInt("memory_limit_mb", 0)
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'memory_limit_mb'") }
        if (memoryLimitMb < 0) {
            return DsmToolResult.error("Parameter 'memory_limit_mb' cannot be negative.")
        }
        val restartPolicy = args.strictBool("restart_policy", true)
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'restart_policy'") }
        val privileged = args.strictBool("privileged", false)
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'privileged'") }
        val cmd = args.str("cmd")
        val startImmediately = args.strictBool("start_immediately", true)
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'start_immediately'") }
        val autoPullImage = args.strictBool("auto_pull_image", true)
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'auto_pull_image'") }

        var pulledImage = false
        if (autoPullImage && !parsedImage.isDigestPinned) {
            val localImagesRes = containerRepository.listImages()
            val alreadyPresent = (localImagesRes as? DsmResult.Success)?.data?.any { img ->
                img.tags.any { t ->
                    DockerImageRefUtils.parse(img.repository, t)?.canonicalKey == parsedImage.canonicalKey
                }
            } == true
            if (!alreadyPresent) {
                val pullRepo = parsedImage.rawRepositoryWithoutTag.ifBlank { parsedImage.repositoryPath }
                when (val pullRes = containerRepository.pullImageAndWait(pullRepo, parsedImage.tag)) {
                    is DsmResult.Failure -> {
                        return DsmToolResult.error("Failed to pull image '$effectiveImage' before creating container: ${pullRes.error.toLocalizedMessage()}")
                    }
                    is DsmResult.Success -> pulledImage = true
                }
            }
        }

        val request = CreateContainerRequest(
            name = name,
            image = effectiveImage,
            networkMode = networkMode,
            ports = ports,
            volumes = volumes,
            envVars = envVars,
            enableRestartPolicy = restartPolicy,
            isPrivileged = privileged,
            memoryLimitBytes = memoryLimitMb.toLong() * 1024L * 1024L,
            command = cmd,
            startImmediately = startImmediately,
        )
        return when (val res = containerRepository.createContainer(request)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                val extras = buildList {
                    if (pulledImage) add("image pulled")
                    if (startImmediately) add("started") else add("created stopped")
                    if (networkMode.equals("host", ignoreCase = true) && ports.isNotEmpty()) {
                        add("ports ignored in host network mode")
                    }
                }.joinToString(", ")
                DsmToolResult.ok("Container '$name' (image=$effectiveImage) created successfully ($extras).")
            }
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
    private val fileStationRepository: FileStationRepository,
) : DsmTool {
    override val name = "create_compose_project"
    override val displayTitle = "创建 Compose 项目"
    override val description = "Create a new Docker Compose project in Synology Container Manager with a docker-compose.yml definition. Automatically ensures target subfolders exist and builds/starts the project by default."
    override val inputSchema = jsonSchema(
        required = listOf("name", "share_path", "yaml_content"),
        properties = mapOf(
            "name" to stringProp("Project name (alphanumeric/dash/underscore/dot)"),
            "share_path" to stringProp("Target shared folder path on NAS, e.g. /docker/my-app"),
            "yaml_content" to stringProp("Complete docker-compose.yml YAML content"),
            "auto_create_folder" to boolProp("Automatically create missing subfolders under the shared folder before creating the project (default: true)"),
            "auto_build" to boolProp("Automatically build and start the project immediately after creation (default: true)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.DANGEROUS
    override fun summaryFor(args: JsonObject) = "创建 Compose 项目 ${args.str("name")} (${args.str("share_path")})"
    override fun previewFor(args: JsonObject) = buildString {
        appendLine("项目名: ${args.str("name")}")
        appendLine("路径: ${args.str("share_path")}")
        appendLine("自动创建目录: ${args.boolOrNull("auto_create_folder") ?: true} | 创建后自动构建启动: ${args.boolOrNull("auto_build") ?: true}")
        appendLine("--- docker-compose.yml ---")
        append(args.str("yaml_content").take(1200))
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val name = args.str("name")
        val sharePath = args.str("share_path")
        val yaml = args.str("yaml_content")
        val autoCreateFolder = args.strictBool("auto_create_folder", true)
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'auto_create_folder'") }
        val autoBuild = args.strictBool("auto_build", true)
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'auto_build'") }
        if (name.isEmpty() || sharePath.isEmpty() || yaml.isEmpty()) {
            return DsmToolResult.error("Missing required parameters: name, share_path, yaml_content")
        }
        if (!DOCKER_ENTITY_NAME_REGEX.matches(name)) {
            return DsmToolResult.error("Invalid project name '$name': must start with alphanumeric and contain only [a-zA-Z0-9_.-].")
        }
        if (isReservedHostShellName(name)) {
            return DsmToolResult.error("Refused: '$name' is reserved for DSMgr Host Shell.")
        }
        if (DockerImageRefUtils.extractComposeContainerNames(yaml).any { isReservedHostShellName(it) }) {
            return DsmToolResult.error("Refused: docker-compose.yml cannot declare reserved container_name '${HostShellSpec.CONTAINER_NAME}'.")
        }
        validateNasAbsolutePath(sharePath, minSegments = 1)?.let {
            return DsmToolResult.error("Invalid 'share_path': $it")
        }
        val normalizedPath = sharePath.trim().trimEnd('/')

        if (autoCreateFolder) {
            ensureNasSubfoldersExist(normalizedPath)?.let { folderErr ->
                return DsmToolResult.error(folderErr)
            }
        }

        when (val createRes = containerRepository.createProject(name, normalizedPath, yaml)) {
            is DsmResult.Failure -> return DsmToolResult.error(createRes.error.toLocalizedMessage())
            is DsmResult.Success -> Unit
        }

        if (!autoBuild) {
            return DsmToolResult.ok("Compose project '$name' created at '$normalizedPath' (not built yet; call control_compose_project(action='build') to start).")
        }

        val createdId = findCreatedProjectId(name, normalizedPath)
            ?: return DsmToolResult.error(
                "Compose project '$name' was created at '$normalizedPath', but its project ID was not found yet for auto_build. Call list_compose_projects and control_compose_project(action='build').",
            )

        return when (val buildRes = containerRepository.buildProject(createdId)) {
            is DsmResult.Success -> DsmToolResult.ok(
                "Compose project '$name' (id=$createdId) created at '$normalizedPath' and built/started successfully.",
            )
            is DsmResult.Failure -> DsmToolResult.error(
                "Compose project '$name' (id=$createdId) was created at '$normalizedPath', but auto_build failed: ${buildRes.error.toLocalizedMessage()}. You can fix or retry via control_compose_project(action='build').",
            )
        }
    }

    private suspend fun ensureNasSubfoldersExist(fullPath: String): String? {
        val segments = fullPath.trim('/').split('/').filter { it.isNotBlank() }
        if (segments.size < 2) return null
        var parent = "/${segments.first()}"
        for (i in 1 until segments.size) {
            val folderName = segments[i]
            val targetPath = "$parent/$folderName"
            when (val res = fileStationRepository.createFolder(parent, folderName)) {
                is DsmResult.Success -> Unit
                is DsmResult.Failure -> {
                    when (res.error) {
                        is DsmError.PermissionDenied,
                        is DsmError.SessionExpired,
                        is DsmError.Network,
                        is DsmError.ApiUnsupported,
                        -> return "Failed to create folder '$targetPath': ${res.error.toLocalizedMessage()}"
                        else -> {
                            // May have failed because folder already exists; verify via listDirectory
                            val verify = fileStationRepository.listDirectory(targetPath)
                            if (verify is DsmResult.Failure) {
                                return "Failed to ensure folder '$targetPath' (parent shared folder may not exist or lacks permissions): ${res.error.toLocalizedMessage()}"
                            }
                        }
                    }
                }
            }
            parent = targetPath
        }
        return null
    }

    private suspend fun findCreatedProjectId(projectName: String, normalizedPath: String): String? {
        repeat(4) { attempt ->
            val res = containerRepository.listProjects()
            if (res is DsmResult.Success) {
                val exactMatch = res.data.firstOrNull {
                    it.name.equals(projectName, ignoreCase = true) &&
                        it.path.trimEnd('/').equals(normalizedPath, ignoreCase = true)
                }
                val nameMatch = exactMatch ?: res.data.firstOrNull {
                    it.name.equals(projectName, ignoreCase = true)
                }
                if (nameMatch != null) return nameMatch.id
            }
            if (attempt < 3) delay(500L)
        }
        return null
    }
}

private class ControlComposeProjectTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "control_compose_project"
    override val displayTitle = "操作 Compose 项目"
    override val description = "Start, stop, restart, build, rebuild (clean containers/networks then build cleanly, keeping YAML & volumes), clean, or delete an existing Docker Compose project by project ID."
    override val inputSchema = jsonSchema(
        required = listOf("project_id", "action"),
        properties = mapOf(
            "project_id" to stringProp("Project ID from list_compose_projects"),
            "action" to stringProp("Action to execute", listOf("start", "stop", "restart", "build", "rebuild", "clean", "delete")),
        ),
    )

    override fun riskFor(args: JsonObject): AgentToolRisk =
        when (args.str("action").lowercase()) {
            "rebuild", "clean", "delete" -> AgentToolRisk.DANGEROUS
            else -> AgentToolRisk.MUTATION
        }

    override fun summaryFor(args: JsonObject) = "对 Compose 项目 ${args.str("project_id")} 执行 ${args.str("action")}"
    override fun previewFor(args: JsonObject) = "项目 ID: ${args.str("project_id")}\n操作: ${args.str("action")}"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val id = args.str("project_id")
        val action = args.str("action").lowercase()
        if (id.isEmpty()) return DsmToolResult.error("Missing required parameter: project_id")
        var resolvedName = id
        if (action == "rebuild" || action == "clean" || action == "delete") {
            if (isReservedHostShellName(id)) {
                return DsmToolResult.error("Refused: managed Host Shell Compose project must be managed from Host Shell settings.")
            }
            val resolvedProject = when (val getRes = containerRepository.getProject(id)) {
                is DsmResult.Success -> getRes.data
                is DsmResult.Failure -> when (val listRes = containerRepository.listProjects()) {
                    is DsmResult.Success -> listRes.data.firstOrNull { it.id == id }
                    is DsmResult.Failure -> null
                }
            } ?: return DsmToolResult.error(
                "Refused: unable to verify target Compose project '$id' before '$action' (fail-closed safety check). Call list_compose_projects to confirm the project ID.",
            )
            if (isReservedHostShellName(resolvedProject.name)) {
                return DsmToolResult.error("Refused: managed Host Shell Compose project must be managed from Host Shell settings.")
            }
            resolvedName = resolvedProject.name.ifBlank { id }
        }
        val res = when (action) {
            "start" -> containerRepository.startProject(id)
            "stop" -> containerRepository.stopProject(id)
            "restart" -> containerRepository.restartProject(id)
            "build" -> containerRepository.buildProject(id)
            "rebuild" -> containerRepository.rebuildProjectCleanly(id, resolvedName)
            "clean" -> containerRepository.cleanProject(id)
            "delete" -> containerRepository.deleteProject(id)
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
    override val description = "Read a UTF-8 text/config file (up to 2 MB, e.g. docker-compose.yml, nginx.conf, .env, logs) from Synology File Station. Supports optional 1-based start_line / end_line slicing and line numbers for targeted inspection before calling edit_text_file."
    override val inputSchema = jsonSchema(
        required = listOf("path"),
        properties = mapOf(
            "path" to stringProp("Absolute NAS file path, e.g. /docker/app/docker-compose.yml"),
            "start_line" to intProp("Optional 1-based starting line number (default 1)"),
            "end_line" to intProp("Optional 1-based inclusive ending line number (default up to 400 lines from start_line)"),
            "show_line_numbers" to boolProp("Prefix each line with its 1-based line number (default true)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY

    override fun summaryFor(args: JsonObject): String {
        val path = args.str("path")
        val start = args.intOrNull("start_line")
        val end = args.intOrNull("end_line")
        val range = when {
            start != null && end != null -> " (L$start-$end)"
            start != null -> " (L$start+)"
            end != null -> " (L1-$end)"
            else -> ""
        }
        return "读取文件 $path$range"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val path = args.str("path")
        if (path.isEmpty()) return DsmToolResult.error("Missing required parameter: path")
        validateNasAbsolutePath(path, minSegments = 2)?.let {
            return DsmToolResult.error("Invalid 'path': $it")
        }
        val normalizedPath = path.trim().trimEnd('/')

        val startLine = if (args.containsKey("start_line") && args["start_line"] !is kotlinx.serialization.json.JsonNull) {
            args.strictInt("start_line", 1).getOrElse {
                return DsmToolResult.error(it.message ?: "Invalid 'start_line'")
            }.also {
                if (it < 1) return DsmToolResult.error("Parameter 'start_line' must be >= 1.")
            }
        } else {
            null
        }
        val endLine = if (args.containsKey("end_line") && args["end_line"] !is kotlinx.serialization.json.JsonNull) {
            args.strictInt("end_line", 1).getOrElse {
                return DsmToolResult.error(it.message ?: "Invalid 'end_line'")
            }.also {
                if (it < 1) return DsmToolResult.error("Parameter 'end_line' must be >= 1.")
            }
        } else {
            null
        }
        if (startLine != null && endLine != null && endLine < startLine) {
            return DsmToolResult.error("Parameter 'end_line' ($endLine) must be >= 'start_line' ($startLine).")
        }
        val showLineNumbers = args.strictBool("show_line_numbers", true).getOrElse {
            return DsmToolResult.error(it.message ?: "Invalid 'show_line_numbers'")
        }

        return when (val res = fileStationRepository.readTextFile(normalizedPath)) {
            is DsmResult.Success -> {
                val doc = res.data
                val encoding = if (doc.hasUtf8Bom) "UTF-8 BOM" else "UTF-8"
                if (doc.content.isEmpty()) {
                    if (startLine != null && startLine > 1) {
                        return DsmToolResult.error("Parameter 'start_line' ($startLine) exceeds total lines (0; file is empty).")
                    }
                    return DsmToolResult.ok(
                        "File: $normalizedPath | Empty file (0 lines) | ${doc.lineEnding.label} | $encoding",
                    )
                }
                val totalLines = doc.content.replace("\r\n", "\n").replace("\r", "\n").count { it == '\n' } + 1
                if (startLine != null && startLine > totalLines) {
                    return DsmToolResult.error(
                        "Parameter 'start_line' ($startLine) exceeds total lines ($totalLines) in '$normalizedPath'.",
                    )
                }
                val slice = TextFileEditEngine.sliceLines(
                    content = doc.content,
                    startLine = startLine,
                    endLine = endLine,
                    showLineNumbers = showLineNumbers,
                    maxDefaultLines = 400,
                    maxChars = 11_000,
                )
                val out = buildString {
                    appendLine("File: $normalizedPath | Lines ${slice.startLine}-${slice.endLine} of ${slice.totalLines} | ${doc.lineEnding.label} | $encoding")
                    append(slice.text)
                    if (slice.singleLineTruncated) {
                        appendLine()
                        if (slice.endLine < slice.totalLines) {
                            append("... [line ${slice.endLine} exceeded character limit and was truncated; call read_text_file with start_line=${slice.endLine + 1} for subsequent lines]")
                        } else {
                            append("... [line ${slice.endLine} exceeded character limit and was truncated; end of file reached]")
                        }
                    } else if (slice.hasMoreLines) {
                        val nextStart = slice.endLine + 1
                        appendLine()
                        if (slice.truncatedByChars) {
                            append("... [output truncated by size limit; call read_text_file with start_line=$nextStart to continue]")
                        } else {
                            append("... [more lines available (${slice.totalLines - slice.endLine} remaining); call read_text_file with start_line=$nextStart to continue]")
                        }
                    }
                }
                DsmToolResult.ok(out)
            }
            is DsmResult.Failure -> {
                val err = res.error
                when {
                    err is DsmError.ServerError && err.rawMessage == TextFileDocument.ERROR_BINARY_FILE ->
                        DsmToolResult.error("File '$normalizedPath' appears to be a binary file and cannot be read as UTF-8 text.")
                    err is DsmError.ServerError && err.rawMessage == TextFileDocument.ERROR_UNSUPPORTED_ENCODING ->
                        DsmToolResult.error("File '$normalizedPath' is not valid UTF-8 text.")
                    err is DsmError.ServerError && err.rawMessage == TextFileDocument.ERROR_FILE_TOO_LARGE -> {
                        if (startLine != null && startLine > 1) {
                            DsmToolResult.error(
                                "File '$normalizedPath' exceeds the 2 MB File Station text limit, so line slicing from line $startLine is unavailable. Use exec_host_shell (e.g. sed/head/tail) if host shell is enabled.",
                            )
                        } else {
                            when (val fallback = fileStationRepository.readTextPreview(normalizedPath)) {
                                is DsmResult.Success -> DsmToolResult.ok(
                                    "File: $normalizedPath | Exceeds 2 MB editable limit (showing head preview only; edit_text_file is unavailable)\n" +
                                        truncateOutput(fallback.data),
                                )
                                is DsmResult.Failure -> DsmToolResult.error(
                                    "File '$normalizedPath' exceeds the 2 MB editable text limit (${fallback.error.toLocalizedMessage()}).",
                                )
                            }
                        }
                    }
                    else -> DsmToolResult.error(err.toLocalizedMessage())
                }
            }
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

private class CheckDockerImageUpdatesTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "check_docker_image_updates"
    override val displayTitle = "检测 Docker 镜像更新"
    override val description = "Check local Docker images for upstream updates across Docker Hub, ghcr.io, lscr.io, quay.io, and custom OCI registries (floating tags by default)."
    override val inputSchema = jsonSchema(
        properties = mapOf(
            "force_refresh" to boolProp("Bypass update check cache and query registries directly (default: true)"),
            "include_pinned" to boolProp("Also check pinned semantic version tags instead of only floating tags like latest/stable (default: false)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "检测所有本地 Docker 镜像是否有远端更新"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val forceRefresh = args.strictBool("force_refresh", true)
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'force_refresh'") }
        val includePinned = args.strictBool("include_pinned", false)
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'include_pinned'") }

        val images = when (val res = containerRepository.listImages()) {
            is DsmResult.Failure -> return DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> res.data
        }
        if (images.isEmpty()) {
            return DsmToolResult.ok("No local Docker images found.")
        }
        val updates = containerRepository.checkImagesForUpdates(
            images = images,
            forceRefresh = forceRefresh,
            includePinned = includePinned,
        )
        val available = updates.values.filter { it.state == ImageUpdateState.UPDATE_AVAILABLE }
        val upToDate = updates.values.count { it.state == ImageUpdateState.UP_TO_DATE }
        val skipped = updates.values.count { it.state == ImageUpdateState.SKIPPED_PINNED }
        val failed = updates.values.filter { it.state == ImageUpdateState.CHECK_FAILED }

        val text = buildString {
            appendLine("Checked ${updates.size} image tag(s): ${available.size} update(s) available, $upToDate up-to-date, $skipped pinned skipped, ${failed.size} failed.")
            if (available.isNotEmpty()) {
                appendLine("\nUpdates available:")
                available.forEach { info ->
                    val src = info.source.ifBlank { "registry" }
                    appendLine("- ${info.repository}:${info.tag} (source=$src)")
                }
            }
            if (failed.isNotEmpty()) {
                appendLine("\nCheck failures:")
                failed.take(20).forEach { info ->
                    appendLine("- ${info.repository}:${info.tag}: ${info.errorMessage.ifBlank { "unknown error" }}")
                }
            }
        }
        return DsmToolResult.ok(truncateOutput(text.trim()))
    }
}

internal fun resolveImageRepoAndTag(rawRepo: String, rawTag: String): Result<Pair<String, String>> {
    val repoInput = rawRepo.trim()
    val tagInput = rawTag.trim()
    if (repoInput.isEmpty()) {
        return Result.failure(IllegalArgumentException("Parameter 'repository' is required."))
    }
    if (repoInput.contains('@') || tagInput.contains('@')) {
        return Result.failure(IllegalArgumentException("Digest-pinned references ('@sha256:...') are not supported for repository/tag operations."))
    }
    val lastColon = repoInput.lastIndexOf(':')
    val lastSlash = repoInput.lastIndexOf('/')
    val (cleanRepo, embeddedTag) = if (lastColon > lastSlash) {
        repoInput.substring(0, lastColon) to repoInput.substring(lastColon + 1)
    } else {
        repoInput to ""
    }
    if (lastColon > lastSlash && embeddedTag.isEmpty()) {
        return Result.failure(IllegalArgumentException("Invalid Docker image repository '$rawRepo': empty tag after ':'."))
    }
    if (embeddedTag.isNotEmpty() && tagInput.isNotEmpty() && embeddedTag != tagInput) {
        return Result.failure(
            IllegalArgumentException("Conflicting tags: repository '$rawRepo' includes tag '$embeddedTag' while parameter 'tag' is '$tagInput'."),
        )
    }
    val effectiveTag = tagInput.ifBlank { embeddedTag.ifBlank { "latest" } }
    if (effectiveTag.contains(':') || effectiveTag.contains('/') || effectiveTag.any { it.isWhitespace() || it.code < 0x20 || it == '\u007F' }) {
        return Result.failure(IllegalArgumentException("Invalid Docker image tag '$effectiveTag'."))
    }
    val combined = "$cleanRepo:$effectiveTag"
    ContainerManagerApi.validateDockerImageRef(combined)?.let { err ->
        return Result.failure(IllegalArgumentException(err))
    }
    return Result.success(cleanRepo to effectiveTag)
}

internal fun formatImageDisplayRef(rawRepo: String, rawTag: String): String =
    resolveImageRepoAndTag(rawRepo, rawTag)
        .map { (r, t) -> "$r:$t" }
        .getOrElse {
            val repo = rawRepo.trim()
            val tag = rawTag.trim()
            if (tag.isNotBlank()) "$repo:$tag" else repo
        }

private class UpdateDockerImageTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "update_docker_image"
    override val displayTitle = "一键更新 Docker 镜像并重建"
    override val description = "Pull the latest digest for a local Docker image and seamlessly recreate affected running Compose projects and standalone containers (preserving volumes, ports, env, and networks; skips managed Host Shell)."
    override val inputSchema = jsonSchema(
        required = listOf("repository"),
        properties = mapOf(
            "repository" to stringProp("Image repository name (with optional :tag), e.g. ghcr.io/iky002/ambra or nginx"),
            "tag" to stringProp("Image tag (default: latest; optional if embedded in repository)"),
            "prune_old_images" to boolProp("Prune unused dangling <none> images after updating (default: false)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.DANGEROUS

    override fun summaryFor(args: JsonObject): String =
        "更新镜像 ${formatImageDisplayRef(args.str("repository"), args.str("tag"))} 并重建受影响容器/项目"

    override fun previewFor(args: JsonObject): String {
        val ref = formatImageDisplayRef(args.str("repository"), args.str("tag"))
        val prune = args.boolOrNull("prune_old_images") == true
        return "image: $ref\nprune_old_images: $prune\n(将拉取新镜像并重建受影响的运行中 Compose 项目与普通单容器，自动跳过托管 Host Shell)"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val (repository, tag) = resolveImageRepoAndTag(args.str("repository"), args.str("tag"))
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid image reference") }
        val pruneOld = args.strictBool("prune_old_images", false)
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'prune_old_images'") }
        val targetRef = "$repository:$tag"

        val images = when (val res = containerRepository.listImages()) {
            is DsmResult.Failure -> return DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> res.data
        }
        val matchedPair = images.firstNotNullOfOrNull { img ->
            val matchedTag = img.tags.firstOrNull { t ->
                DockerImageRefUtils.sameImageRef("${img.repository}:$t", targetRef)
            }
            if (matchedTag != null) img to matchedTag else null
        } ?: return DsmToolResult.error("Local Docker image '$targetRef' not found. Call list_docker_images to verify.")
        val (targetImage, matchedTag) = matchedPair

        val allContainers = when (val res = containerRepository.listContainers()) {
            is DsmResult.Failure -> return DsmToolResult.error("Failed to list containers before update: ${res.error.toLocalizedMessage()}")
            is DsmResult.Success -> res.data
        }
        val allProjects = when (val res = containerRepository.listProjects()) {
            is DsmResult.Failure -> return DsmToolResult.error("Failed to list Compose projects before update: ${res.error.toLocalizedMessage()}")
            is DsmResult.Success -> res.data
        }

        class ProjectYamlAbortException(val projectName: String, val error: DsmError) : Exception()
        val yamlSemaphore = Semaphore(6)
        val projectYamls = try {
            coroutineScope {
                allProjects.map { project ->
                    async {
                        if (project.content.isNotBlank()) {
                            project to project.content
                        } else {
                            yamlSemaphore.withPermit {
                                when (val detail = containerRepository.getProject(project.id)) {
                                    is DsmResult.Success -> project to detail.data.content
                                    is DsmResult.Failure -> throw ProjectYamlAbortException(project.name, detail.error)
                                }
                            }
                        }
                    }
                }.awaitAll()
            }
        } catch (e: ProjectYamlAbortException) {
            return DsmToolResult.error(
                "Aborted update safely: unable to inspect Compose project '${e.projectName}' YAML (${e.error.toLocalizedMessage()}).",
            )
        }

        val effectiveRef = "${targetImage.repository}:$matchedTag"
        val matchingContainers = allContainers.filter { DockerImageRefUtils.sameImageRef(it.image, effectiveRef) }
        val affectedProjects = mutableListOf<DockerProject>()
        val allComposeContainerNames = mutableSetOf<String>()
        val allComposeProjectServices = mutableListOf<Pair<String, String>>()
        var skippedHostShell = matchingContainers.any { isReservedHostShellName(it.name) }

        for ((project, yaml) in projectYamls) {
            val explicitNames = DockerImageRefUtils.extractComposeContainerNames(yaml)
            val serviceNames = DockerImageRefUtils.extractComposeServiceNames(yaml)
            allComposeContainerNames.addAll(explicitNames)
            serviceNames.forEach { svc -> allComposeProjectServices.add(project.name to svc) }

            val matchedByContainer = matchingContainers.any { c ->
                val cLower = c.name.lowercase()
                (c.projectId.isNotBlank() && c.projectId == project.id) ||
                    (c.projectName.isNotBlank() && c.projectName.equals(project.name, ignoreCase = true)) ||
                    cLower in explicitNames ||
                    serviceNames.any { svc ->
                        DockerImageRefUtils.matchesComposeDefaultName(c.name, project.name, svc)
                    }
            }
            val matchedByYaml = DockerImageRefUtils.extractComposeImages(yaml)
                .any { DockerImageRefUtils.sameImageRef(it, effectiveRef) }
            if (matchedByContainer || matchedByYaml) {
                if (isReservedHostShellName(project.name) || explicitNames.any(::isReservedHostShellName)) {
                    skippedHostShell = true
                } else {
                    affectedProjects += project
                }
            }
        }

        val runningAffectedProjects = affectedProjects.filter { it.isRunning }
        val standaloneContainers = matchingContainers.filterNot { c ->
            val cLower = c.name.lowercase()
            isReservedHostShellName(c.name) ||
                c.projectId.isNotBlank() ||
                c.projectName.isNotBlank() ||
                cLower in allComposeContainerNames ||
                allComposeProjectServices.any { (projName, svc) ->
                    DockerImageRefUtils.matchesComposeDefaultName(c.name, projName, svc)
                }
        }

        // If the target image is also used by managed Host Shell, disable DSM native upgrade_start
        // so DSM server-side upgrade cannot implicitly recreate the Host Shell container/project.
        val effectiveImage = if (skippedHostShell) targetImage.copy(dsmUpgradable = false) else targetImage

        return when (
            val res = containerRepository.updateImageAndRestart(
                image = effectiveImage,
                tag = matchedTag,
                affectedProjects = runningAffectedProjects,
                affectedContainers = standaloneContainers,
                pruneOldImages = pruneOld,
            )
        ) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                val projNames = runningAffectedProjects.joinToString(", ") { it.name }.ifBlank { "none" }
                val containerNames = standaloneContainers.joinToString(", ") { it.name }.ifBlank { "none" }
                val hostShellNote = if (skippedHostShell) " Managed Host Shell was skipped safely." else ""
                DsmToolResult.ok(
                    "Updated Docker image '$effectiveRef' successfully. Rebuilt Compose projects: [$projNames]; recreated standalone containers: [$containerNames]; pruned old images: $pruneOld.$hostShellNote",
                )
            }
        }
    }
}

private class ManageDockerImageTool(
    private val containerRepository: ContainerRepository,
) : DsmTool {
    override val name = "manage_docker_image"
    override val displayTitle = "管理 Docker 镜像"
    override val description = "Pull a Docker image (waits until pull completes), delete a local Docker image by repository/tag, or prune unused dangling (<none>) images."
    override val inputSchema = jsonSchema(
        required = listOf("action"),
        properties = mapOf(
            "action" to stringProp("Action to perform", enumValues = listOf("pull", "delete", "prune")),
            "repository" to stringProp("Image repository name (with optional :tag; required for pull/delete), e.g. nginx, postgres, linuxserver/plex"),
            "tag" to stringProp("Image tag (default: latest, used for pull/delete; optional if embedded in repository)"),
        ),
    )

    override fun riskFor(args: JsonObject): AgentToolRisk =
        when (args.str("action").lowercase()) {
            "delete", "prune" -> AgentToolRisk.DANGEROUS
            else -> AgentToolRisk.MUTATION
        }

    override fun summaryFor(args: JsonObject): String = when (args.str("action").lowercase()) {
        "prune" -> "清理未使用的悬空 Docker 镜像"
        "delete" -> "删除镜像 ${formatImageDisplayRef(args.str("repository"), args.str("tag"))}"
        else -> "拉取镜像 ${formatImageDisplayRef(args.str("repository"), args.str("tag"))}"
    }

    override fun previewFor(args: JsonObject): String {
        val action = args.str("action").lowercase()
        if (action == "prune") return "action: prune\n(清理未使用的 <none> 悬空镜像)"
        return "action: $action\nimage: ${formatImageDisplayRef(args.str("repository"), args.str("tag"))}"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val action = args.str("action").lowercase()
        if (action == "prune") {
            return when (val res = containerRepository.pruneImages()) {
                is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
                is DsmResult.Success -> DsmToolResult.ok("Pruned unused dangling Docker images successfully.")
            }
        }
        if (action != "pull" && action != "delete") {
            return DsmToolResult.error("Unsupported action '$action'. Use 'pull', 'delete', or 'prune'.")
        }
        val (repository, tag) = resolveImageRepoAndTag(args.str("repository"), args.str("tag"))
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid image reference") }
        val res = when (action) {
            "pull" -> containerRepository.pullImageAndWait(repository, tag)
            "delete" -> containerRepository.deleteImage(repository, tag)
            else -> return DsmToolResult.error("Unsupported action '$action'.")
        }
        return when (res) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("Docker image '$repository:$tag' action '$action' succeeded.")
        }
    }
}
