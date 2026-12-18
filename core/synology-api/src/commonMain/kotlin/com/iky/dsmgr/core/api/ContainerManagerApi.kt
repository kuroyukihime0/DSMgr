package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DockerTaskProgress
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
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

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
        val errText = obj.str("error").ifBlank { obj.str("err_msg") }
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
        return DsmResult.Success(
            DockerTaskProgress(
                taskId = taskId,
                finished = finished,
                downloadedBytes = downloaded,
                message = msg,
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
        val READ_ONLY_PROFILE_KEYS = setOf(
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
