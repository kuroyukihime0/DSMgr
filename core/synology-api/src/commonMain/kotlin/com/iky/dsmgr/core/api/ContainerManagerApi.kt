package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@Serializable
private data class DockerContainerDto(
    val name: String = "",
    val image: String = "",
    val status: String = "",
    val state: String = "",
    @SerialName("cpu_usage")
    val cpuUsage: Double = 0.0,
    @SerialName("memory_usage")
    val memoryUsage: Long = 0L,
    @SerialName("memory_percent")
    val memoryPercent: Double = 0.0,
)

@Serializable
private data class DockerListDataDto(
    val containers: List<DockerContainerDto> = emptyList(),
)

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
                SynoEnvelope.serializer(DockerListDataDto.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                val mapped = envelope.data.containers.map { dto ->
                    val statusText = dto.status.ifBlank { dto.state.ifBlank { "unknown" } }
                    val running = dto.status.equals("running", ignoreCase = true) ||
                        dto.status.startsWith("up", ignoreCase = true) ||
                        dto.state.equals("running", ignoreCase = true) ||
                        dto.state.startsWith("up", ignoreCase = true)
                    DockerContainer(
                        name = dto.name.removePrefix("/"),
                        image = dto.image,
                        status = statusText,
                        isRunning = running,
                        cpuPercent = dto.cpuUsage,
                        memoryBytes = dto.memoryUsage,
                        memoryPercent = dto.memoryPercent,
                    )
                }.sortedWith(compareByDescending<DockerContainer> { it.isRunning }.thenBy { it.name.lowercase() })
                DsmResult.Success(mapped)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.DockerContainer.apiName, envelope.error))
            }
        }
    }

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
                        if (projectsArr != null) {
                            projectsArr.mapNotNull { el ->
                                val obj = el as? JsonObject ?: return@mapNotNull null
                                obj.str("id") to obj
                            }
                        } else {
                            // DSM 7.2+ Container Manager returns a UUID-keyed map: { "<uuid>": { "id": ..., "name": ... } }
                            data.entries.mapNotNull { (key, value) ->
                                val obj = value as? JsonObject ?: return@mapNotNull null
                                key to obj
                            }
                        }
                    }
                    else -> emptyList()
                }
                val projects = items.map { (mapKey, obj) ->
                    val id = obj.str("id").ifBlank { mapKey.ifBlank { obj.str("name") } }
                    val name = obj.str("name").ifBlank { id }
                    val status = obj.str("status").ifBlank { obj.str("state").ifBlank { "unknown" } }
                    val path = obj.str("path").ifBlank { obj.str("share_path") }
                    val running = status.equals("RUNNING", ignoreCase = true) ||
                        status.startsWith("up", ignoreCase = true)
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
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerProject)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerProject.apiName))

        return safeCall(CoreApiSpecs.DockerProject.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "get",
                extraParams = mapOf("id" to id),
            )
            val envelope = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
            if (envelope.success && envelope.data != null) {
                val rootObj = envelope.data as? JsonObject
                    ?: return@safeCall DsmResult.Failure(DsmError.ServerError(-1, "Unexpected project payload"))
                val obj = (rootObj[id] as? JsonObject) ?: rootObj
                val status = obj.str("status").ifBlank { "unknown" }
                val yaml = obj.str("content")
                    .ifBlank { obj.str("yml") }
                    .ifBlank { obj.str("docker_compose") }
                DsmResult.Success(
                    DockerProject(
                        id = obj.str("id").ifBlank { id },
                        name = obj.str("name").ifBlank { id },
                        status = status,
                        path = obj.str("path").ifBlank { obj.str("share_path") },
                        isRunning = status.equals("RUNNING", ignoreCase = true),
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
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerProject)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerProject.apiName))

        return safeCall(CoreApiSpecs.DockerProject.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "update",
                extraParams = mapOf(
                    "id" to id,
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
                    DockerImage(
                        id = img.str("id").ifBlank { "$repo:${tags.firstOrNull().orEmpty()}" },
                        repository = repo,
                        tags = tags,
                        sizeBytes = size,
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

    suspend fun pullImage(repository: String, tag: String): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerImage)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerImage.apiName))

        return safeCall(CoreApiSpecs.DockerImage.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "pull_start",
                extraParams = mapOf(
                    "repository" to repository.trim(),
                    "tag" to tag.trim().ifBlank { "latest" },
                ),
            )
            decodeUnit(CoreApiSpecs.DockerImage.apiName, raw)
        }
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
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerProject)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerProject.apiName))

        return safeCall(CoreApiSpecs.DockerProject.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = method,
                extraParams = mapOf("id" to id),
            )
            val first = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
            if (first.success) {
                return@safeCall DsmResult.Success(Unit)
            }
            // DSM 7.2+ Container Manager exposes stream variants (start_stream, stop_stream, build_stream, etc.)
            // which return newline-delimited JSON (NDJSON) events rather than a single JSON envelope.
            if (first.error?.code == 103 && !method.endsWith("_stream")) {
                val streamRaw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "${method}_stream",
                    extraParams = mapOf("id" to id),
                    requestTimeoutMillis = 180_000L,
                )
                return@safeCall decodeStreamUnit(CoreApiSpecs.DockerProject.apiName, streamRaw)
            }
            DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.DockerProject.apiName, first.error))
        }
    }

    private fun decodeStreamUnit(apiName: String, raw: String): DsmResult<Unit> {
        val lines = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return DsmResult.Success(Unit)
        var sawValidEvent = false
        for (line in lines) {
            val env = runCatching {
                DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), line)
            }.getOrNull() ?: continue
            sawValidEvent = true
            if (!env.success) {
                return DsmResult.Failure(SynoErrorMapper.map(apiName, env.error))
            }
        }
        return if (sawValidEvent) {
            DsmResult.Success(Unit)
        } else {
            decodeUnit(apiName, raw)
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

    private companion object {
        val SENSITIVE_ENV_KEY_REGEX = Regex(
            "(?i)(PASS|PWD|SECRET|TOKEN|KEY|AUTH|CREDENTIAL|PRIVATE|COOKIE|DSN|CERT|SIGNATURE)",
        )
        val URL_CREDENTIALS_REGEX = Regex(
            "(?i)([a-z][a-z0-9+.-]*://[^/\\s:@]+:)([^/\\s@]+)(@)",
        )
    }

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
