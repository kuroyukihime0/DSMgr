package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.CreateContainerRequest
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DockerTaskProgress
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

private data class ContainerStatsSample(
    val cpuPercent: Double = 0.0,
    val memoryBytes: Long = 0L,
    val memoryPercent: Double = 0.0,
) {
    val hasAnyMetric: Boolean
        get() = cpuPercent > 0.0 || memoryBytes > 0L || memoryPercent > 0.0
}

@Serializable
private data class DockerLogItemDto(
    val created: String = "",
    val stream: String = "stdout",
    val text: String = "",
)

@Serializable
private data class DockerLogDataDto(
    val logs: List<DockerLogItemDto> = emptyList(),
)

class ContainerManagerApi(
    private val client: SynologyApiClient,
) {
    suspend fun listContainers(): DsmResult<List<DockerContainer>> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerContainer)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerContainer.apiName))

        return safeCall(CoreApiSpecs.DockerContainer.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list",
                extraParams = mapOf(
                    "limit" to "200",
                    "offset" to "0",
                    "type" to "all",
                ),
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(JsonElement.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                val containersArray = when (val data = envelope.data) {
                    is JsonObject -> (data["containers"] as? JsonArray) ?: JsonArray(emptyList())
                    is JsonArray -> data
                    else -> JsonArray(emptyList())
                }
                val parsedEntries = containersArray.mapNotNull { item ->
                    val obj = item as? JsonObject ?: return@mapNotNull null
                    val rawName = obj.str("name").removePrefix("/")
                    val id = obj.str("id")
                    val statusText = obj.str("status").ifBlank { obj.str("state").ifBlank { "unknown" } }
                    val stateText = obj.str("state")
                    val running = statusText.equals("running", ignoreCase = true) ||
                        statusText.equals("up", ignoreCase = true) ||
                        statusText.startsWith("up ", ignoreCase = true) ||
                        stateText.equals("running", ignoreCase = true) ||
                        stateText.equals("up", ignoreCase = true) ||
                        stateText.startsWith("up ", ignoreCase = true)
                    val stats = extractContainerStats(obj)
                    val labelsObj = (obj["labels"] as? JsonObject)
                        ?: ((obj["config"] as? JsonObject)?.get("Labels") as? JsonObject)
                    val projectId = obj.str("project_id").ifBlank { obj.str("projectId") }
                    val projectName = obj.str("project_name")
                        .ifBlank { obj.str("project") }
                        .ifBlank { labelsObj?.str("com.docker.compose.project").orEmpty() }
                    Triple(
                        id,
                        DockerContainer(
                            name = rawName,
                            image = obj.str("image"),
                            status = statusText,
                            isRunning = running,
                            cpuPercent = stats.cpuPercent,
                            memoryBytes = stats.memoryBytes,
                            memoryPercent = stats.memoryPercent,
                            projectId = projectId,
                            projectName = projectName,
                        ),
                        stats.hasAnyMetric,
                    )
                }

                val needsResourceFetch = parsedEntries.any { (_, c, hasStats) -> c.isRunning && !hasStats }
                val resourceStatsByKey = if (needsResourceFetch) {
                    fetchContainerResourcesBestEffort()
                } else {
                    emptyMap()
                }

                val mapped = parsedEntries.map { (id, container, hasStats) ->
                    if (!container.isRunning || hasStats || resourceStatsByKey.isEmpty()) {
                        container
                    } else {
                        val extra = resourceStatsByKey[container.name]
                            ?: id.takeIf { it.isNotBlank() }?.let { resourceStatsByKey[it] }
                        if (extra != null && extra.hasAnyMetric) {
                            container.copy(
                                cpuPercent = extra.cpuPercent,
                                memoryBytes = extra.memoryBytes,
                                memoryPercent = extra.memoryPercent,
                            )
                        } else {
                            container
                        }
                    }
                }.sortedWith(compareByDescending<DockerContainer> { it.isRunning }.thenBy { it.name.lowercase() })
                DsmResult.Success(mapped)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.DockerContainer.apiName, envelope.error))
            }
        }
    }

    private suspend fun fetchContainerResourcesBestEffort(): Map<String, ContainerStatsSample> {
        val resourceEndpoint = client.registry.resolve(CoreApiSpecs.DockerContainerResource)
            ?: return emptyMap()
        return try {
            val raw = client.postAuthenticatedForm(
                endpoint = resourceEndpoint,
                method = "get",
            )
            val envelope = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
            if (!envelope.success || envelope.data == null) return emptyMap()
            parseResourceStatsMap(envelope.data)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            emptyMap()
        }
    }

    private fun parseResourceStatsMap(data: JsonElement): Map<String, ContainerStatsSample> {
        val result = LinkedHashMap<String, ContainerStatsSample>()

        fun putEntry(obj: JsonObject, fallbackKey: String = "") {
            val stats = extractContainerStats(obj)
            if (!stats.hasAnyMetric) return
            val nameKey = obj.str("name").removePrefix("/")
            val idKey = obj.str("id")
            if (nameKey.isNotBlank()) result[nameKey] = stats
            if (idKey.isNotBlank()) result[idKey] = stats
            val normalizedFallback = fallbackKey.removePrefix("/")
            if (normalizedFallback.isNotBlank() && normalizedFallback !in result) {
                result[normalizedFallback] = stats
            }
        }

        when (data) {
            is JsonArray -> data.forEach { el ->
                (el as? JsonObject)?.let { putEntry(it) }
            }
            is JsonObject -> {
                val listNode = (data["containers"] as? JsonArray)
                    ?: (data["resources"] as? JsonArray)
                    ?: (data["stats"] as? JsonArray)
                if (listNode != null) {
                    listNode.forEach { el -> (el as? JsonObject)?.let { putEntry(it) } }
                } else {
                    val mapNode = (data["containers"] as? JsonObject)
                        ?: (data["resources"] as? JsonObject)
                        ?: (data["stats"] as? JsonObject)
                        ?: data
                    mapNode.forEach { (k, v) ->
                        (v as? JsonObject)?.let { putEntry(it, fallbackKey = k) }
                    }
                }
            }
            else -> Unit
        }
        return result
    }

    private fun extractContainerStats(obj: JsonObject): ContainerStatsSample {
        val statObj = (obj["stat"] as? JsonObject)
            ?: (obj["stats"] as? JsonObject)
            ?: (obj["resource"] as? JsonObject)
        val cpuObj = (obj["cpu"] as? JsonObject) ?: (statObj?.get("cpu") as? JsonObject)
        val memObj = (obj["memory"] as? JsonObject) ?: (statObj?.get("memory") as? JsonObject)

        val cpu = firstPositiveDouble(
            obj.dbl("cpu_usage"),
            obj.dbl("cpu"),
            obj.dbl("cpu_percent"),
            obj.dbl("cpuPercent"),
            cpuObj?.dbl("usage"),
            cpuObj?.dbl("percent"),
            cpuObj?.dbl("cpu_usage"),
            statObj?.dbl("cpu_usage"),
            statObj?.dbl("cpu"),
            statObj?.dbl("cpu_percent"),
        )
        val memory = firstPositiveLong(
            obj.lng("memory_usage"),
            obj.lng("memory"),
            obj.lng("memory_bytes"),
            obj.lng("mem_usage"),
            memObj?.lng("usage"),
            memObj?.lng("rss"),
            memObj?.lng("bytes"),
            statObj?.lng("memory_usage"),
            statObj?.lng("memory"),
        )
        val memPct = firstPositiveDouble(
            obj.dbl("memory_percent"),
            obj.dbl("memoryPercent"),
            obj.dbl("mem_percent"),
            memObj?.dbl("percentage"),
            memObj?.dbl("percent"),
            statObj?.dbl("memory_percent"),
            statObj?.dbl("memoryPercent"),
        )
        return ContainerStatsSample(
            cpuPercent = cpu,
            memoryBytes = memory,
            memoryPercent = memPct,
        )
    }

    private fun JsonObject.dbl(key: String): Double? =
        (this[key] as? JsonPrimitive)?.doubleOrNull

    private fun JsonObject.lng(key: String): Long? =
        (this[key] as? JsonPrimitive)?.let { p -> p.longOrNull ?: p.doubleOrNull?.takeIf { it.isFinite() }?.toLong() }

    private fun firstPositiveDouble(vararg values: Double?): Double =
        values.firstOrNull { it != null && it.isFinite() && it > 0.0 } ?: 0.0

    private fun firstPositiveLong(vararg values: Long?): Long =
        values.firstOrNull { it != null && it > 0L } ?: 0L

    suspend fun startContainer(name: String): DsmResult<Unit> = executeContainerAction("start", name)

    suspend fun stopContainer(name: String): DsmResult<Unit> = executeContainerAction("stop", name)

    suspend fun restartContainer(name: String): DsmResult<Unit> = executeContainerAction("restart", name)

    suspend fun forceStopContainer(name: String): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerContainer)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerContainer.apiName))

        return safeCall(CoreApiSpecs.DockerContainer.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "signal",
                extraParams = mapOf("name" to name, "signal" to "SIGKILL"),
            )
            val envelope = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
            if (envelope.success) {
                DsmResult.Success(Unit)
            } else {
                // Fallback to stop with force flag if signal isn't supported on this version
                val fallback = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "stop",
                    extraParams = mapOf("name" to name, "force" to "true"),
                )
                decodeUnit(CoreApiSpecs.DockerContainer.apiName, fallback)
            }
        }
    }

    suspend fun deleteContainer(name: String): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerContainer)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerContainer.apiName))

        return safeCall(CoreApiSpecs.DockerContainer.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "delete",
                extraParams = mapOf(
                    "name" to name,
                    "force" to "true",
                    "preserve_profile" to "false",
                ),
            )
            decodeUnit(CoreApiSpecs.DockerContainer.apiName, raw)
        }
    }

    suspend fun createContainer(request: CreateContainerRequest): DsmResult<Unit> {
        val validationError = validateCreateContainerRequest(request)
        if (validationError != null) {
            return DsmResult.Failure(DsmError.ServerError(-1, validationError))
        }
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerContainer)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerContainer.apiName))

        val profileJson = buildCreateContainerProfileJson(request)
        return safeCall(CoreApiSpecs.DockerContainer.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "create",
                extraParams = mapOf(
                    "profile" to profileJson,
                    "is_run_instantly" to request.startImmediately.toString(),
                ),
                requestTimeoutMillis = 120_000L,
            )
            decodeUnit(CoreApiSpecs.DockerContainer.apiName, raw)
        }
    }

    internal fun validateCreateContainerRequest(request: CreateContainerRequest): String? {
        val name = request.name.trim()
        if (!CONTAINER_NAME_REGEX.matches(name)) {
            return "Invalid container name '$name': must start with alphanumeric and contain only [a-zA-Z0-9_.-] (max 128 chars)."
        }
        if (name.equals("dsmgr-host-shell", ignoreCase = true) ||
            name.startsWith("dsmgr-host-shell-", ignoreCase = true)
        ) {
            return "Reserved managed container name '$name' cannot be created directly."
        }
        val image = request.image.trim()
        validateDockerImageRef(image)?.let { return it }
        val networkMode = request.networkMode.trim().ifBlank { "bridge" }
        if (networkMode.any { it.isWhitespace() || it.code < 0x20 || it == '\u007F' }) {
            return "Invalid network mode: '$networkMode'."
        }
        if (request.memoryLimitBytes < 0L) {
            return "memoryLimitBytes cannot be negative."
        }
        for (port in request.ports) {
            if (port.hostPort !in 0..65535) {
                return "Invalid host port ${port.hostPort}: must be in 0..65535 (0 for auto)."
            }
            if (port.containerPort !in 1..65535) {
                return "Invalid container port ${port.containerPort}: must be in 1..65535."
            }
            val proto = port.protocol.trim().lowercase()
            if (proto != "tcp" && proto != "udp") {
                return "Invalid port protocol '${port.protocol}': must be 'tcp' or 'udp'."
            }
        }
        for (vol in request.volumes) {
            val hostPath = vol.hostPath.trim()
            if (
                !hostPath.startsWith("/") ||
                hostPath.contains('\\') ||
                hostPath.any { it.code < 0x20 || it == '\u007F' } ||
                normalizeDsmFolderPath(hostPath) == null
            ) {
                return "Invalid host volume path '${vol.hostPath}': must be a valid absolute NAS path inside a shared folder."
            }
            validateContainerMountPoint(vol.mountPoint)?.let { return it }
            val mode = vol.mode.trim().lowercase()
            if (mode != "rw" && mode != "ro") {
                return "Invalid volume mode '${vol.mode}': must be 'rw' or 'ro'."
            }
        }
        for (env in request.envVars) {
            val key = env.key.trim()
            if (key.isEmpty() || key.contains('=') || key.any { it.code < 0x20 || it == '\u007F' }) {
                return "Invalid environment variable key '${env.key}'."
            }
        }
        return null
    }

    internal fun buildCreateContainerProfileJson(request: CreateContainerRequest): String {
        val name = request.name.trim()
        val rawImage = request.image.trim()
        val hasExplicitTagOrDigest = rawImage.contains('@') ||
            rawImage.lastIndexOf(':') > rawImage.lastIndexOf('/')
        val effectiveImage = if (hasExplicitTagOrDigest) rawImage else "$rawImage:latest"
        val effectiveNetwork = request.networkMode.trim().ifBlank { "bridge" }
        val useHostNetwork = effectiveNetwork.equals("host", ignoreCase = true)
        val networkDriver = when (effectiveNetwork.lowercase()) {
            "host" -> "host"
            "none" -> "null"
            else -> "bridge"
        }
        val effectiveNetworkName = when (effectiveNetwork.lowercase()) {
            "host" -> "host"
            "none" -> "none"
            "bridge" -> "bridge"
            else -> effectiveNetwork
        }
        val profile = buildJsonObject {
            put("name", name)
            put("image", effectiveImage)
            put("enable_restart_policy", request.enableRestartPolicy)
            put("use_host_network", useHostNetwork)
            put("network_mode", effectiveNetworkName)
            put("enable_publish_all_ports", false)
            put("is_privileged", request.isPrivileged)
            put("cpu_priority", request.cpuPriority.coerceIn(1, 99))
            put("memory_limit", request.memoryLimitBytes.coerceAtLeast(0L))
            put("cmd", request.command.trim())
            put(
                "port_bindings",
                buildJsonArray {
                    if (!useHostNetwork) {
                        request.ports.forEach { port ->
                            add(
                                buildJsonObject {
                                    put("host_port", port.hostPort)
                                    put("container_port", port.containerPort)
                                    put("type", port.protocol.trim().lowercase().ifBlank { "tcp" })
                                },
                            )
                        }
                    }
                },
            )
            put(
                "volume_bindings",
                buildJsonArray {
                    request.volumes.forEach { vol ->
                        val normalizedHost = normalizeDsmFolderPath(vol.hostPath) ?: vol.hostPath.trim()
                        add(
                            buildJsonObject {
                                put("host_volume_file", normalizedHost)
                                put("mount_point", vol.mountPoint.trim())
                                put("type", vol.mode.trim().lowercase().ifBlank { "rw" })
                            },
                        )
                    }
                },
            )
            put(
                "env_variables",
                buildJsonArray {
                    request.envVars.forEach { env ->
                        add(
                            buildJsonObject {
                                put("key", env.key.trim())
                                put("value", env.value)
                            },
                        )
                    }
                },
            )
            put(
                "network",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("driver", networkDriver)
                            put("name", effectiveNetworkName)
                        },
                    )
                },
            )
        }
        return DsmJson.encodeToString(JsonObject.serializer(), profile)
    }

    suspend fun fetchContainerDetail(name: String): DsmResult<String> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerContainer)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerContainer.apiName))

        return safeCall(CoreApiSpecs.DockerContainer.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "get",
                extraParams = mapOf("name" to name),
            )
            val envelope = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
            if (envelope.success && envelope.data != null) {
                DsmResult.Success(formatContainerDetail(envelope.data))
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.DockerContainer.apiName, envelope.error))
            }
        }
    }

    suspend fun fetchLogs(name: String, limit: Int = 100): DsmResult<List<DockerLogEntry>> {
        val logEndpoint = client.registry.resolve(CoreApiSpecs.DockerLog)
            ?: ResolvedEndpoint(CoreApiSpecs.DockerLog.apiName, "entry.cgi", 1)
        val containerEndpoint = client.registry.resolve(CoreApiSpecs.DockerContainer)
            ?: ResolvedEndpoint(CoreApiSpecs.DockerContainer.apiName, "entry.cgi", 1)

        val candidates = listOf(
            logEndpoint to "get",
            containerEndpoint to "get_log",
            logEndpoint to "list",
        )

        return safeCall(CoreApiSpecs.DockerLog.apiName) {
            var lastError: DsmError? = null
            for ((endpoint, method) in candidates) {
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = method,
                    extraParams = mapOf(
                        "name" to name,
                        "offset" to "0",
                        "limit" to limit.toString(),
                        "sort_dir" to "DESC",
                    ),
                )
                val envelope = DsmJson.decodeFromString(
                    SynoEnvelope.serializer(JsonElement.serializer()),
                    raw,
                )
                if (envelope.success && envelope.data != null) {
                    return@safeCall DsmResult.Success(parseDockerLogs(envelope.data))
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                val code = envelope.error?.code
                if (code != 102 && code != 103 && code != 104) {
                    break
                }
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(CoreApiSpecs.DockerLog.apiName))
        }
    }

    private fun parseDockerLogs(data: JsonElement): List<DockerLogEntry> {
        if (data is JsonPrimitive && data.isString) {
            return data.content.lines()
                .filter { it.isNotBlank() }
                .map { DockerLogEntry(timestamp = "", stream = "stdout", message = it) }
        }
        val array = when (data) {
            is JsonArray -> data
            is JsonObject -> {
                (data["logs"] as? JsonArray)
                    ?: (data["rows"] as? JsonArray)
                    ?: (data["log"] as? JsonPrimitive)?.contentOrNull?.let { rawText ->
                        return rawText.lines()
                            .filter { it.isNotBlank() }
                            .map { DockerLogEntry(timestamp = "", stream = "stdout", message = it) }
                    }
                    ?: JsonArray(emptyList())
            }
            else -> JsonArray(emptyList())
        }
        return array.mapNotNull { item ->
            when (item) {
                is JsonPrimitive -> DockerLogEntry(timestamp = "", stream = "stdout", message = item.content)
                is JsonObject -> {
                    val ts = item.str("created").ifBlank { item.str("date") }
                    val stream = item.str("stream").ifBlank { "stdout" }
                    val msg = item.str("text").ifBlank { item.str("log") }.ifBlank { item.str("msg") }
                    DockerLogEntry(timestamp = ts, stream = stream, message = msg)
                }
                else -> null
            }
        }
    }

    // ---- Compose Projects (SYNO.Docker.Project) ----

    suspend fun listProjects(): DsmResult<List<DockerProject>> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerProject)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerProject.apiName))

        return safeCall(CoreApiSpecs.DockerProject.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list",
            )
            val envelope = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
            if (envelope.success && envelope.data != null) {
                val items: List<Pair<String, JsonObject>> = when (val data = envelope.data) {
                    is JsonArray -> data.mapNotNull { el ->
                        val obj = el as? JsonObject ?: return@mapNotNull null
                        obj.str("id") to obj
                    }
                    is JsonObject -> {
                        val projectsArr = data["projects"] as? JsonArray
                        val projectsMap = data["projects"] as? JsonObject
                        when {
                            projectsArr != null -> projectsArr.mapNotNull { el ->
                                val obj = el as? JsonObject ?: return@mapNotNull null
                                if (!looksLikeProjectObject(obj)) return@mapNotNull null
                                obj.str("id") to obj
                            }
                            projectsMap != null -> projectsMap.entries.mapNotNull { (key, value) ->
                                val obj = value as? JsonObject ?: return@mapNotNull null
                                if (!looksLikeProjectObject(obj)) return@mapNotNull null
                                key to obj
                            }
                            else -> {
                                // DSM 7.2+ Container Manager returns a UUID-keyed map: { "<uuid>": { "id": ..., "name": ... } }
                                data.entries.mapNotNull { (key, value) ->
                                    val obj = value as? JsonObject ?: return@mapNotNull null
                                    if (!looksLikeProjectObject(obj)) return@mapNotNull null
                                    key to obj
                                }
                            }
                        }
                    }
                    else -> emptyList()
                }
                val projects = items.mapNotNull { (mapKey, obj) ->
                    val id = obj.str("id").ifBlank { mapKey.ifBlank { obj.str("name") } }.trim()
                    if (id.isEmpty()) return@mapNotNull null
                    val name = obj.str("name").ifBlank { id }
                    val status = obj.str("status").ifBlank { obj.str("state").ifBlank { "unknown" } }
                    val path = obj.str("path").ifBlank { obj.str("share_path") }
                    val running = isProjectRunningStatus(status)
                    DockerProject(
                        id = id,
                        name = name,
                        status = status,
                        path = path,
                        isRunning = running,
                        content = obj.str("content").ifBlank { obj.str("yml") },
                    )
                }.sortedWith(compareByDescending<DockerProject> { it.isRunning }.thenBy { it.name.lowercase() })
                DsmResult.Success(projects)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.DockerProject.apiName, envelope.error))
            }
        }
    }

    suspend fun getProject(id: String): DsmResult<DockerProject> {
        val trimmedId = id.trim()
        if (trimmedId.isEmpty()) {
            return DsmResult.Failure(DsmError.ServerError(-1, "Project ID cannot be blank"))
        }
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerProject)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerProject.apiName))

        return safeCall(CoreApiSpecs.DockerProject.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "get",
                extraParams = mapOf("id" to encodeProjectIdParam(trimmedId)),
            )
            val envelope = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
            if (envelope.success && envelope.data != null) {
                val rootObj = envelope.data as? JsonObject
                    ?: return@safeCall DsmResult.Failure(DsmError.ServerError(-1, "Unexpected project payload"))
                val obj = (rootObj[trimmedId] as? JsonObject) ?: rootObj
                val status = obj.str("status").ifBlank { "unknown" }
                val yaml = obj.str("content")
                    .ifBlank { obj.str("yml") }
                    .ifBlank { obj.str("docker_compose") }
                DsmResult.Success(
                    DockerProject(
                        id = obj.str("id").ifBlank { trimmedId },
                        name = obj.str("name").ifBlank { trimmedId },
                        status = status,
                        path = obj.str("path").ifBlank { obj.str("share_path") },
                        isRunning = isProjectRunningStatus(status),
                        content = yaml,
                    ),
                )
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.DockerProject.apiName, envelope.error))
            }
        }
    }

    suspend fun createProject(name: String, sharePath: String, content: String): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerProject)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerProject.apiName))

        return safeCall(CoreApiSpecs.DockerProject.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "create",
                extraParams = mapOf(
                    "name" to name.trim(),
                    "share_path" to sharePath.trim(),
                    "content" to content,
                    "enable_service_portal" to "false",
                ),
            )
            decodeUnit(CoreApiSpecs.DockerProject.apiName, raw)
        }
    }

    suspend fun updateProject(id: String, content: String): DsmResult<Unit> {
        val trimmedId = id.trim()
        if (trimmedId.isEmpty()) {
            return DsmResult.Failure(DsmError.ServerError(-1, "Project ID cannot be blank"))
        }
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerProject)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerProject.apiName))

        return safeCall(CoreApiSpecs.DockerProject.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "update",
                extraParams = mapOf(
                    "id" to encodeProjectIdParam(trimmedId),
                    "content" to content,
                ),
            )
            decodeUnit(CoreApiSpecs.DockerProject.apiName, raw)
        }
    }

    suspend fun startProject(id: String): DsmResult<Unit> = executeProjectAction("start", id)
    suspend fun stopProject(id: String): DsmResult<Unit> = executeProjectAction("stop", id)
    suspend fun restartProject(id: String): DsmResult<Unit> = executeProjectAction("restart", id)
    suspend fun buildProject(id: String): DsmResult<Unit> = executeProjectAction("build", id)
    suspend fun cleanProject(id: String): DsmResult<Unit> = executeProjectAction("clean", id)
    suspend fun deleteProject(id: String): DsmResult<Unit> = executeProjectAction("delete", id)

    // ---- Images (SYNO.Docker.Image) ----

    suspend fun listImages(): DsmResult<List<DockerImage>> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerImage)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerImage.apiName))

        return safeCall(CoreApiSpecs.DockerImage.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list",
                extraParams = mapOf(
                    "limit" to "200",
                    "offset" to "0",
                    "show_dsm" to "false",
                ),
            )
            val envelope = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
            if (envelope.success && envelope.data != null) {
                val obj = envelope.data as? JsonObject
                val array = (obj?.get("images") as? JsonArray) ?: JsonArray(emptyList())
                val images = array.mapNotNull { item ->
                    val img = item as? JsonObject ?: return@mapNotNull null
                    val repo = img.str("repository").ifBlank { "<none>" }
                    val tags = (img["tags"] as? JsonArray)
                        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                        ?.filter { it.isNotBlank() }
                        ?: emptyList()
                    val size = (img["size"] as? JsonPrimitive)?.longOrNull
                        ?: (img["virtual_size"] as? JsonPrimitive)?.longOrNull
                        ?: 0L
                    val created = (img["created"] as? JsonPrimitive)?.longOrNull ?: 0L
                    val digest = img.str("digest")
                    val remoteDigest = img.str("remote_digest")
                    val upgradable = (img["upgradable"] as? JsonPrimitive)?.booleanOrNull ?: false
                    DockerImage(
                        id = img.str("id").ifBlank { "$repo:${tags.firstOrNull().orEmpty()}" },
                        repository = repo,
                        tags = tags,
                        sizeBytes = size,
                        createdEpochSec = created,
                        digest = digest,
                        remoteDigest = remoteDigest,
                        dsmUpgradable = upgradable,
                    )
                }.sortedBy { it.repository.lowercase() }
                DsmResult.Success(images)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.DockerImage.apiName, envelope.error))
            }
        }
    }

    suspend fun deleteImage(repository: String, tag: String): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerImage)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerImage.apiName))

        return safeCall(CoreApiSpecs.DockerImage.apiName) {
            val params = buildMap {
                put("repository", repository)
                if (tag.isNotBlank()) {
                    put("tag", tag)
                }
                put("force", "true")
            }
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "delete",
                extraParams = params,
            )
            decodeUnit(CoreApiSpecs.DockerImage.apiName, raw)
        }
    }

    suspend fun pullImage(repository: String, tag: String): DsmResult<Unit> =
        when (val res = pullImageStart(repository, tag)) {
            is DsmResult.Success -> DsmResult.Success(Unit)
            is DsmResult.Failure -> res
        }

    suspend fun pullImageStart(repository: String, tag: String): DsmResult<String> {
        val (registry, repoPath, effectiveTag) = splitPullImageParams(repository, tag)
            ?: return DsmResult.Failure(DsmError.ServerError(-1, "Invalid Docker image repository: '$repository'"))
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerImage)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerImage.apiName))

        return safeCall(CoreApiSpecs.DockerImage.apiName) {
            val params = buildMap {
                put("repository", repoPath)
                put("tag", effectiveTag)
                if (registry != null) {
                    put("registry", registry)
                }
            }
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "pull_start",
                extraParams = params,
            )
            decodeTaskId(CoreApiSpecs.DockerImage.apiName, raw)
        }
    }

    suspend fun getPullImageStatus(taskId: String): DsmResult<DockerTaskProgress> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerImage)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerImage.apiName))

        return safeCall(CoreApiSpecs.DockerImage.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "pull_status",
                extraParams = mapOf("task_id" to taskId),
            )
            decodeTaskProgress(CoreApiSpecs.DockerImage.apiName, taskId, raw)
        }
    }

    suspend fun upgradeImageStart(repository: String): DsmResult<String> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerImage)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerImage.apiName))

        return safeCall(CoreApiSpecs.DockerImage.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "upgrade_start",
                extraParams = mapOf("repository" to repository.trim()),
            )
            decodeTaskId(CoreApiSpecs.DockerImage.apiName, raw)
        }
    }

    suspend fun getUpgradeImageStatus(taskId: String): DsmResult<DockerTaskProgress> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerImage)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerImage.apiName))

        return safeCall(CoreApiSpecs.DockerImage.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "upgrade_status",
                extraParams = mapOf("task_id" to taskId),
            )
            decodeTaskProgress(CoreApiSpecs.DockerImage.apiName, taskId, raw)
        }
    }

    suspend fun pruneImages(): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerImage)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerImage.apiName))

        return safeCall(CoreApiSpecs.DockerImage.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "prune",
            )
            decodeUnit(CoreApiSpecs.DockerImage.apiName, raw)
        }
    }

    /**
     * Recreates a standalone container in-place using its full DSM Container Profile JSON
     * after a newer image with the same `repo:tag` has been pulled:
     * 1. Reads full `profile` via `SYNO.Docker.Container` `get` and strictly validates required
     *    fields (`name`, `image`) and strips runtime-only read-only fields BEFORE touching container;
     * 2. Refuses system package containers (`is_package`) and DSMgr managed Host Shell containers;
     * 3. Stops container gracefully if running;
     * 4. Deletes old container instance;
     * 5. Calls `create` with the sanitized `profile` JSON (`is_run_instantly = wasRunning`),
     *    retrying once on transient failure, preserving all volumes, ports, env vars, networks,
     *    restart policy, and privileges.
     */
    suspend fun recreateContainerFromProfile(name: String, wasRunning: Boolean): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerContainer)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerContainer.apiName))

        if (name.trim().equals("dsmgr-host-shell", ignoreCase = true) ||
            name.trim().startsWith("dsmgr-host-shell-", ignoreCase = true)
        ) {
            return DsmResult.Failure(DsmError.ServerError(-1, "Managed Host Shell container must be upgraded from Host Shell settings"))
        }

        return safeCall(CoreApiSpecs.DockerContainer.apiName) {
            val getRaw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "get",
                extraParams = mapOf("name" to name),
            )
            val getEnv = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), getRaw)
            if (!getEnv.success || getEnv.data == null) {
                return@safeCall DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.DockerContainer.apiName, getEnv.error))
            }
            val rootObj = getEnv.data as? JsonObject
                ?: return@safeCall DsmResult.Failure(DsmError.ServerError(-1, "Missing container profile"))
            val rawProfileObj = rootObj["profile"] as? JsonObject
                ?: return@safeCall DsmResult.Failure(DsmError.ServerError(-1, "Container profile object unavailable; skipped destructive recreate"))
            val isPackage = (rawProfileObj["is_package"] as? JsonPrimitive)?.booleanOrNull ?: false
            if (isPackage) {
                return@safeCall DsmResult.Failure(DsmError.ServerError(-1, "System package container cannot be recreated automatically"))
            }
            // Hard safety net: never delete & recreate a Compose-managed container via Container.create,
            // as doing so can duplicate work or detach the container from SYNO.Docker.Project.
            if (isComposeManagedContainer(rootObj, rawProfileObj)) {
                return@safeCall DsmResult.Failure(
                    DsmError.ServerError(
                        code = -1,
                        rawMessage = "Container '$name' is managed by a Compose project; skipped standalone recreate to prevent orphaned containers",
                    ),
                )
            }
            val profileName = rawProfileObj.str("name")
            val profileImage = rawProfileObj.str("image")
            if (profileName.isBlank() || profileImage.isBlank()) {
                return@safeCall DsmResult.Failure(DsmError.ServerError(-1, "Incomplete container profile (missing name/image); aborted safely"))
            }
            val sanitizedProfile = JsonObject(
                rawProfileObj.filterKeys { key -> key !in READ_ONLY_PROFILE_KEYS },
            )
            val profileJson = DsmJson.encodeToString(JsonObject.serializer(), sanitizedProfile)

            if (wasRunning) {
                val stopRes = stopContainer(name)
                if (stopRes is DsmResult.Failure) {
                    return@safeCall stopRes
                }
            }

            val delRaw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "delete",
                extraParams = mapOf(
                    "name" to name,
                    "force" to "true",
                    "preserve_profile" to "false",
                ),
            )
            val delRes = decodeUnit(CoreApiSpecs.DockerContainer.apiName, delRaw)
            if (delRes is DsmResult.Failure) {
                return@safeCall delRes
            }

            var createRes: DsmResult<Unit> = DsmResult.Failure(DsmError.ServerError(-1, "Container create not attempted"))
            // Once the old container is deleted, protect recreation from UI scope cancellation
            // so switching tabs mid-recreate cannot leave the container deleted.
            withContext(NonCancellable) {
                for (attempt in 1..2) {
                    val createRaw = client.postAuthenticatedForm(
                        endpoint = endpoint,
                        method = "create",
                        extraParams = mapOf(
                            "profile" to profileJson,
                            "is_run_instantly" to wasRunning.toString(),
                        ),
                        requestTimeoutMillis = 120_000L,
                    )
                    createRes = decodeUnit(CoreApiSpecs.DockerContainer.apiName, createRaw)
                    if (createRes is DsmResult.Success) break
                }
            }
            if (createRes is DsmResult.Failure) {
                return@safeCall DsmResult.Failure(
                    DsmError.ServerError(
                        code = -1,
                        rawMessage = "Recreate failed after delete for '$name' (image=$profileImage). Original profile backup: ${profileJson.take(600)}",
                    ),
                )
            }
            DsmResult.Success(Unit)
        }
    }

    /** Best-effort detection of NAS CPU architecture (`amd64` / `arm64`) for OCI multi-arch matching. */
    suspend fun detectNasArchitecture(): String {
        val infoEndpoint = client.registry.resolve(CoreApiSpecs.DsmInfo)
            ?: return "amd64"
        return try {
            val raw = client.postAuthenticatedForm(
                endpoint = infoEndpoint,
                method = "getinfo",
            )
            val env = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
            val obj = env.data as? JsonObject ?: return "amd64"
            val hint = listOf(
                obj.str("model"),
                obj.str("cpu_vendor"),
                obj.str("cpu_family"),
                obj.str("arch"),
            ).joinToString(" ").lowercase()
            when {
                hint.contains("arm64") || hint.contains("aarch64") ||
                    hint.contains("realtek") || hint.contains("rtd1") ||
                    hint.contains("annapurna") || hint.contains("marvell") -> "arm64"
                else -> "amd64"
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            "amd64"
        }
    }

    private fun decodeTaskId(apiName: String, raw: String): DsmResult<String> {
        val envelope = DsmJson.decodeFromString(
            SynoEnvelope.serializer(JsonElement.serializer()),
            raw,
        )
        if (!envelope.success) {
            return DsmResult.Failure(SynoErrorMapper.map(apiName, envelope.error))
        }
        val taskId = (envelope.data as? JsonObject)?.str("task_id").orEmpty()
        return DsmResult.Success(taskId)
    }

    private fun decodeTaskProgress(apiName: String, taskId: String, raw: String): DsmResult<DockerTaskProgress> {
        val envelope = DsmJson.decodeFromString(
            SynoEnvelope.serializer(JsonElement.serializer()),
            raw,
        )
        if (!envelope.success) {
            return DsmResult.Failure(SynoErrorMapper.map(apiName, envelope.error))
        }
        val obj = envelope.data as? JsonObject
            ?: return DsmResult.Success(DockerTaskProgress(taskId = taskId, finished = false))
        val msg = obj.str("status").ifBlank { obj.str("state") }
        val errText = extractJsonErrorMessage(obj).orEmpty()
        if (errText.isNotBlank() || msg.equals("error", ignoreCase = true) || msg.equals("failed", ignoreCase = true)) {
            return DsmResult.Failure(DsmError.ServerError(-1, errText.ifBlank { "Docker task failed ($msg)" }))
        }
        val finishedPrim = obj["finished"] as? JsonPrimitive
        val finished = when {
            finishedPrim?.booleanOrNull != null -> finishedPrim.booleanOrNull == true
            finishedPrim?.longOrNull != null -> finishedPrim.longOrNull != 0L
            finishedPrim?.contentOrNull != null -> {
                val c = finishedPrim.contentOrNull.orEmpty().trim()
                c.equals("true", ignoreCase = true) || c == "1"
            }
            msg.equals("finished", ignoreCase = true) ||
                msg.equals("done", ignoreCase = true) ||
                msg.equals("completed", ignoreCase = true) ||
                msg.equals("success", ignoreCase = true) -> true
            else -> false
        }
        val downloaded = (obj["downloaded"] as? JsonPrimitive)?.longOrNull ?: 0L
        val current = (obj["current"] as? JsonPrimitive)?.longOrNull
        val total = (obj["total"] as? JsonPrimitive)?.longOrNull
        val stepSuffix = if (current != null && total != null && total > 0L) " ($current/$total)" else ""
        return DsmResult.Success(
            DockerTaskProgress(
                taskId = taskId,
                finished = finished,
                downloadedBytes = downloaded,
                message = (msg + stepSuffix).trim(),
            ),
        )
    }

    private suspend fun executeContainerAction(method: String, name: String): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerContainer)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerContainer.apiName))

        return safeCall(CoreApiSpecs.DockerContainer.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = method,
                extraParams = mapOf("name" to name),
            )
            decodeUnit(CoreApiSpecs.DockerContainer.apiName, raw)
        }
    }

    private suspend fun executeProjectAction(method: String, id: String): DsmResult<Unit> {
        val trimmedId = id.trim()
        if (trimmedId.isEmpty()) {
            return DsmResult.Failure(DsmError.ServerError(-1, "Project ID cannot be blank"))
        }
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerProject)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerProject.apiName))

        return safeCall(CoreApiSpecs.DockerProject.apiName) {
            val encodedId = encodeProjectIdParam(trimmedId)
            // DSM 7.2+ Container Manager UI always uses `*_stream` variants (build_stream,
            // clean_stream, start_stream, stop_stream, restart_stream, delete_stream) so the
            // HTTP request waits until docker-compose finishes cleanly. Fall back to non-stream
            // only if the server reports method unsupported (error 103).
            if (!method.endsWith("_stream")) {
                val streamRaw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "${method}_stream",
                    extraParams = mapOf("id" to encodedId),
                    requestTimeoutMillis = 180_000L,
                )
                val streamResult = decodeStreamUnit(CoreApiSpecs.DockerProject.apiName, streamRaw)
                if (streamResult is DsmResult.Success) {
                    return@safeCall streamResult
                }
                val err = (streamResult as DsmResult.Failure).error
                if (err !is DsmError.ApiUnsupported) {
                    return@safeCall streamResult
                }
            }

            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = method,
                extraParams = mapOf("id" to encodedId),
                requestTimeoutMillis = 180_000L,
            )
            decodeUnit(CoreApiSpecs.DockerProject.apiName, raw)
        }
    }

    internal fun decodeStreamUnit(apiName: String, raw: String): DsmResult<Unit> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return DsmResult.Success(Unit)

        // 1. Try parsing the entire response as a single JSON object first (handles both compact
        // and pretty-printed JSON envelopes without letting line heuristics swallow error codes like 103).
        if (trimmed.startsWith("{")) {
            val wholeObj = runCatching {
                DsmJson.decodeFromString(JsonElement.serializer(), trimmed) as? JsonObject
            }.getOrNull()
            if (wholeObj != null) {
                if ("success" in wholeObj) {
                    val singleEnv = runCatching {
                        DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), trimmed)
                    }.getOrNull()
                    if (singleEnv != null) {
                        return if (singleEnv.success) {
                            extractStreamErrorFromJson(singleEnv.data)?.let {
                                DsmResult.Failure(DsmError.ServerError(-1, it.take(400)))
                            } ?: DsmResult.Success(Unit)
                        } else {
                            DsmResult.Failure(SynoErrorMapper.map(apiName, singleEnv.error))
                        }
                    }
                } else {
                    return extractStreamErrorFromJson(wholeObj)?.let {
                        DsmResult.Failure(DsmError.ServerError(-1, it.take(400)))
                    } ?: DsmResult.Success(Unit)
                }
            }
        }

        // 2. Otherwise inspect line-by-line (NDJSON, SSE `data: {...}`, or plain docker-compose stream output).
        val lines = trimmed.lineSequence()
            .map { it.trim().removePrefix("data:").trim() }
            .filter { it.isNotEmpty() }
            .toList()
        var streamErrorText: String? = null

        for (line in lines) {
            if (line.startsWith("{")) {
                val obj = runCatching {
                    DsmJson.decodeFromString(JsonElement.serializer(), line) as? JsonObject
                }.getOrNull()
                if (obj != null) {
                    if ("success" in obj) {
                        val env = runCatching {
                            DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), line)
                        }.getOrNull()
                        if (env != null) {
                            if (!env.success) {
                                return DsmResult.Failure(SynoErrorMapper.map(apiName, env.error))
                            }
                            val dataObj = env.data as? JsonObject
                            if (dataObj != null && extractExplicitExitCode(dataObj) == 0L) {
                                streamErrorText = null
                            } else {
                                extractStreamErrorFromJson(env.data)?.let { streamErrorText = it }
                            }
                            continue
                        }
                    } else {
                        if (extractExplicitExitCode(obj) == 0L) {
                            streamErrorText = null
                        } else {
                            extractStreamErrorFromJson(obj)?.let { streamErrorText = it }
                        }
                        continue
                    }
                }
            }
            if (STREAM_ZERO_EXIT_REGEX.containsMatchIn(line)) {
                streamErrorText = null
            } else if (looksLikeStreamFailureLine(line)) {
                streamErrorText = line
            }
        }

        if (streamErrorText != null) {
            return DsmResult.Failure(DsmError.ServerError(-1, streamErrorText!!.take(400)))
        }
        return DsmResult.Success(Unit)
    }

    private fun extractExplicitExitCode(obj: JsonObject): Long? =
        (obj["exit_code"] as? JsonPrimitive)?.longOrNull
            ?: (obj["exitCode"] as? JsonPrimitive)?.longOrNull

    private fun extractJsonErrorMessage(obj: JsonObject): String? {
        for (key in listOf("error", "err_msg")) {
            val elem = obj[key] ?: continue
            when (elem) {
                is JsonPrimitive -> {
                    if (elem.isString) {
                        val s = elem.content.trim()
                        if (s.isNotEmpty()) return s
                    } else if (elem.booleanOrNull == true) {
                        return "true"
                    } else {
                        val num = elem.longOrNull
                        if (num != null && num != 0L) return "error code $num"
                    }
                }
                is JsonObject -> {
                    if (elem.isNotEmpty()) {
                        val msg = elem.str("message").ifBlank { elem.str("msg") }
                        val code = (elem["code"] as? JsonPrimitive)?.longOrNull
                        return when {
                            msg.isNotBlank() && code != null -> "$msg (code $code)"
                            msg.isNotBlank() -> msg
                            code != null && code != 0L -> "error code $code"
                            else -> elem.toString()
                        }
                    }
                }
                is JsonArray -> {
                    if (elem.isNotEmpty()) return elem.toString()
                }
            }
        }
        return null
    }

    private fun extractStreamErrorFromJson(element: JsonElement?): String? {
        val obj = element as? JsonObject ?: return null
        val exitCode = extractExplicitExitCode(obj)
        if (exitCode != null && exitCode != 0L) {
            return extractJsonErrorMessage(obj)
                ?: obj.str("stream").ifBlank { "Exit Code: $exitCode" }
        }
        val errField = extractJsonErrorMessage(obj)
        if (errField != null) return errField
        val streamText = obj.str("stream").ifBlank { obj.str("msg") }.ifBlank { obj.str("text") }
        if (streamText.isNotBlank() && !STREAM_ZERO_EXIT_REGEX.containsMatchIn(streamText) && looksLikeStreamFailureLine(streamText)) {
            return streamText
        }
        return null
    }

    private fun looksLikeStreamFailureLine(text: String): Boolean {
        val lower = text.lowercase()
        return STREAM_NONZERO_EXIT_REGEX.containsMatchIn(text) ||
            lower.contains("error response from daemon")
    }

    private fun isProjectRunningStatus(status: String): Boolean =
        status.equals("RUNNING", ignoreCase = true) ||
            status.equals("PARTIAL", ignoreCase = true) ||
            status.equals("UNHEALTHY", ignoreCase = true) ||
            status.startsWith("up", ignoreCase = true)

    private fun isComposeManagedContainer(rootObj: JsonObject, profileObj: JsonObject): Boolean {
        val projectKeys = listOf("project_id", "projectId", "project", "project_name", "projectName")
        if (projectKeys.any { profileObj.str(it).isNotBlank() || rootObj.str(it).isNotBlank() }) {
            return true
        }
        val details = rootObj["details"] as? JsonObject
        val detailConfig = details?.get("Config") as? JsonObject
        val rootConfig = rootObj["config"] as? JsonObject
        val labelCandidates = listOfNotNull(
            detailConfig?.get("Labels") as? JsonObject,
            rootConfig?.get("Labels") as? JsonObject,
            rootConfig?.get("labels") as? JsonObject,
            profileObj["labels"] as? JsonObject,
            profileObj["Labels"] as? JsonObject,
            rootObj["labels"] as? JsonObject,
            rootObj["Labels"] as? JsonObject,
        )
        return labelCandidates.any { labels ->
            labels.str("com.docker.compose.project").isNotBlank() ||
                labels.str("com.docker.compose.service").isNotBlank()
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

    private fun formatContainerDetail(data: JsonElement): String {
        val root = data as? JsonObject ?: return data.toString()
        val profile = (root["profile"] as? JsonObject) ?: root
        val details = (root["details"] as? JsonObject) ?: root
        val sb = StringBuilder()

        fun line(k: String, v: String) {
            if (v.isNotBlank()) sb.appendLine("$k: $v")
        }

        line("Name", profile.str("name").ifBlank { details.str("Name") })
        line("Image", profile.str("image").ifBlank { details.str("Image") })
        line("Network", profile.str("network_mode"))
        line("Command", profile.str("cmd"))

        val ports = profile["port_bindings"] as? JsonArray
        if (ports != null && ports.isNotEmpty()) {
            sb.appendLine("\nPorts:")
            ports.forEach { p ->
                val o = p as? JsonObject ?: return@forEach
                sb.appendLine("  ${o.str("host_port")} -> ${o.str("container_port")}/${o.str("type").ifBlank { "tcp" }}")
            }
        }

        val vols = profile["volume_bindings"] as? JsonArray
        if (vols != null && vols.isNotEmpty()) {
            sb.appendLine("\nVolumes:")
            vols.forEach { v ->
                val o = v as? JsonObject ?: return@forEach
                sb.appendLine("  ${o.str("host_volume_file")} : ${o.str("mount_point")} (${o.str("type")})")
            }
        }

        val envs = profile["env_variables"] as? JsonArray
        if (envs != null && envs.isNotEmpty()) {
            sb.appendLine("\nEnvironment:")
            envs.take(25).forEach { e ->
                val o = e as? JsonObject ?: return@forEach
                val key = o.str("key")
                val rawVal = o.str("value")
                val safeVal = redactEnvValue(key, rawVal)
                sb.appendLine("  $key=$safeVal")
            }
        }

        return sb.toString().trim().ifBlank { root.toString().take(1800) }
    }

    private fun redactEnvValue(key: String, value: String): String {
        if (value.isBlank()) return value
        if (SENSITIVE_ENV_KEY_REGEX.containsMatchIn(key)) return "***REDACTED***"
        return URL_CREDENTIALS_REGEX.replace(value) { m -> "${m.groupValues[1]}***REDACTED***${m.groupValues[3]}" }
    }

    companion object {
        private val DOCKER_HUB_HOSTS = setOf(
            "docker.io",
            "index.docker.io",
            "registry-1.docker.io",
            "registry.hub.docker.com",
        )
        private val OCI_TAG_REGEX = Regex("""^[A-Za-z0-9_][A-Za-z0-9_.-]{0,127}$""")
        private val OCI_REPO_PATH_REGEX = Regex("""^[a-z0-9][a-z0-9._/-]*$""")
        private val REGISTRY_HOST_REGEX = Regex("""^[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*$""")
        private val CONTAINER_NAME_REGEX = Regex("""^[a-zA-Z0-9][a-zA-Z0-9_.-]{0,127}$""")
        private val READ_ONLY_PROFILE_KEYS = setOf(
            "id",
            "status",
            "state",
            "up_time",
            "created",
            "finish_time",
            "finished_time",
            "is_ddsm",
            "is_package",
        )
        private val SENSITIVE_ENV_KEY_REGEX = Regex(
            "(?i)(PASS|PWD|SECRET|TOKEN|KEY|AUTH|CREDENTIAL|PRIVATE|COOKIE|DSN|CERT|SIGNATURE)",
        )
        private val URL_CREDENTIALS_REGEX = Regex(
            "(?i)([a-z][a-z0-9+.-]*://[^/\\s:@]+:)([^/\\s@]+)(@)",
        )
        private val STREAM_NONZERO_EXIT_REGEX = Regex(
            """(?i)exit\s+(?:code|status)\s*[:=]?\s*-?[1-9]\d*""",
        )
        private val STREAM_ZERO_EXIT_REGEX = Regex(
            """(?i)exit\s+(?:code|status)\s*[:=]?\s*0(?:\b|$)""",
        )

        /**
         * Splits a Docker image reference into DSM `SYNO.Docker.Image` `pull_start` parameters
         * `(registry?, repository, tag)`.
         *
         * DSM's `pull_start` defaults to `docker.io` when `registry` is omitted and prefixes it
         * blindly onto `repository` (turning `ghcr.io/owner/app` into `docker.io/ghcr.io/owner/app`).
         * Passing custom registry hosts separately via `registry` + host-stripped `repository`
         * matches DSM Container Manager's "Add from URL" flow.
         */
        fun splitPullImageParams(repository: String, tag: String): Triple<String?, String, String>? {
            if (repository.any { it.code < 0x20 || it == '\u007F' }) return null
            if (tag.any { it.code < 0x20 || it == '\u007F' }) return null
            val rawRepo = repository.trim()
            val rawTag = tag.trim()
            if (rawRepo.isEmpty() || rawRepo == "<none>") return null
            if (rawRepo.any { it.isWhitespace() } || rawTag.any { it.isWhitespace() }) return null
            // DSM pull_start does not support digest-pinned `@sha256:...` pulls; reject explicitly instead of silently dropping digest.
            if (rawRepo.contains('@') || rawTag.contains('@')) return null

            val strippedRepo = when {
                rawRepo.startsWith("https://", ignoreCase = true) -> rawRepo.substring(8)
                rawRepo.startsWith("http://", ignoreCase = true) -> rawRepo.substring(7)
                rawRepo.contains("://") -> return null
                else -> rawRepo
            }
            if (strippedRepo.isEmpty() || strippedRepo.startsWith('/') || strippedRepo.endsWith('/') || strippedRepo.contains("//")) {
                return null
            }

            val lastColon = strippedRepo.lastIndexOf(':')
            val lastSlash = strippedRepo.lastIndexOf('/')
            val (repoWithoutTag, embeddedTag) = if (lastColon > lastSlash) {
                val base = strippedRepo.substring(0, lastColon)
                val parsedTag = strippedRepo.substring(lastColon + 1)
                if (base.isEmpty() || parsedTag.isEmpty()) return null
                base to parsedTag
            } else {
                strippedRepo to ""
            }
            if (repoWithoutTag.isEmpty() || repoWithoutTag.endsWith('/')) return null

            if (rawTag == "<none>" || embeddedTag == "<none>") return null
            if (embeddedTag.isNotEmpty() && rawTag.isNotEmpty() && embeddedTag != rawTag) {
                return null
            }
            val effectiveTag = rawTag.ifEmpty { embeddedTag.ifEmpty { "latest" } }
            if (!OCI_TAG_REGEX.matches(effectiveTag)) return null

            val slashIdx = repoWithoutTag.indexOf('/')
            if (slashIdx > 0) {
                val first = repoWithoutTag.substring(0, slashIdx)
                val rest = repoWithoutTag.substring(slashIdx + 1)
                val isRegistryHost = first.contains('.') || first.contains(':') || first.equals("localhost", ignoreCase = true)
                if (isRegistryHost) {
                    if (!isValidRegistryHostPort(first)) return null
                    if (rest.isEmpty() || rest.startsWith('/') || rest.endsWith('/') || rest.contains("//") || rest.contains(':')) {
                        return null
                    }
                    val segments = rest.split('/')
                    if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
                    val lowerHost = first.lowercase()
                    val lowerRest = rest.lowercase()
                    if (!OCI_REPO_PATH_REGEX.matches(lowerRest)) return null
                    return if (lowerHost in DOCKER_HUB_HOSTS) {
                        val normalizedHubRepo = if (lowerRest.startsWith("library/") && lowerRest.indexOf('/', 8) < 0) {
                            lowerRest.removePrefix("library/")
                        } else {
                            lowerRest
                        }
                        Triple(null, normalizedHubRepo, effectiveTag)
                    } else {
                        Triple(lowerHost, lowerRest, effectiveTag)
                    }
                }
            }
            if (repoWithoutTag.contains(':')) return null
            val segments = repoWithoutTag.split('/')
            if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
            val lowerRepo = repoWithoutTag.lowercase()
            if (!OCI_REPO_PATH_REGEX.matches(lowerRepo)) return null
            return Triple(null, lowerRepo, effectiveTag)
        }

        private fun isValidRegistryHostPort(hostPort: String): Boolean {
            if (hostPort.isEmpty()) return false
            val colonIdx = hostPort.indexOf(':')
            val (host, portStr) = if (colonIdx >= 0) {
                if (hostPort.indexOf(':', colonIdx + 1) >= 0) return false
                hostPort.substring(0, colonIdx) to hostPort.substring(colonIdx + 1)
            } else {
                hostPort to null
            }
            if (host.isEmpty() || !REGISTRY_HOST_REGEX.matches(host)) return false
            if (portStr != null) {
                if (portStr.isEmpty() || !portStr.all { it.isDigit() }) return false
                val port = portStr.toIntOrNull() ?: return false
                if (port !in 1..65535) return false
            }
            return true
        }

        fun validateDockerImageRef(raw: String): String? {
            val image = raw.trim()
            if (image.isEmpty() || image.any { it.isWhitespace() || it.code < 0x20 || it == '\u007F' }) {
                return "Invalid Docker image reference: '$raw'."
            }
            if (image.contains("://") || image.contains("//") ||
                image.startsWith(':') || image.endsWith(':') || image.startsWith('@') || image.endsWith('@') ||
                image.startsWith('/') || image.endsWith('/')
            ) {
                return "Invalid Docker image reference: '$raw'."
            }
            val atIdx = image.indexOf('@')
            if (atIdx >= 0) {
                if (image.indexOf('@', atIdx + 1) >= 0) {
                    return "Invalid Docker image reference (multiple '@' digests): '$raw'."
                }
                val beforeAt = image.substring(0, atIdx)
                val digest = image.substring(atIdx + 1)
                if (beforeAt.isEmpty() || beforeAt.endsWith(':') || beforeAt.endsWith('/')) {
                    return "Invalid Docker image reference: '$raw'."
                }
                if (!DockerImageRefUtils.isValidSha256Digest(digest)) {
                    return "Invalid Docker image digest '$digest' in '$raw' (expected sha256:<64 hex chars>)."
                }
            }
            val withoutDigest = if (atIdx >= 0) image.substring(0, atIdx) else image
            val lastColon = withoutDigest.lastIndexOf(':')
            val lastSlash = withoutDigest.lastIndexOf('/')
            if (lastColon > lastSlash) {
                val tag = withoutDigest.substring(lastColon + 1)
                if (tag.isEmpty() || tag.contains(':') || tag.contains('/')) {
                    return "Invalid Docker image tag in '$raw'."
                }
            }
            if (DockerImageRefUtils.parse(image) == null) {
                return "Invalid Docker image reference: '$raw'."
            }
            return null
        }

        fun validateContainerMountPoint(raw: String): String? {
            val mount = raw.trim()
            if (!mount.startsWith("/") || mount.contains('\\') || mount.contains("//") ||
                mount.any { it.code < 0x20 || it == '\u007F' }
            ) {
                return "Invalid container mount point '$raw': must be a clean absolute path starting with '/'."
            }
            val normalized = mount.trimEnd('/')
            if (normalized.isEmpty()) {
                return "Invalid container mount point '$raw': cannot mount directly onto container root '/'."
            }
            val segments = normalized.removePrefix("/").split('/')
            if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
                return "Invalid container mount point '$raw': must not contain '.' or '..' segments."
            }
            return null
        }
    }

    private fun looksLikeProjectObject(obj: JsonObject): Boolean =
        obj.str("id").isNotBlank() ||
            obj.str("name").isNotBlank() ||
            obj.str("status").isNotBlank() ||
            obj.str("state").isNotBlank() ||
            obj.str("path").isNotBlank() ||
            obj.str("share_path").isNotBlank() ||
            obj.str("content").isNotBlank() ||
            obj.str("yml").isNotBlank()

    /**
     * DSM `SYNO.Docker.Project` parses unquoted form parameters through a JSON tokenizer, so a
     * digit-prefixed UUID such as `17ec52bc-...` fails with error code 2104 unless wrapped as a
     * JSON string (`"17ec52bc-..."`), matching DSM Web UI's `SYNO.API.Request` encoding.
     */
    private fun encodeProjectIdParam(id: String): String = JsonPrimitive(id.trim()).toString()

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private suspend inline fun <T> safeCall(
        apiName: String,
        block: () -> DsmResult<T>,
    ): DsmResult<T> = try {
        block()
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        DsmResult.Failure(DsmError.Network(t.message ?: "Container Manager request failed: $apiName", t))
    }
}
