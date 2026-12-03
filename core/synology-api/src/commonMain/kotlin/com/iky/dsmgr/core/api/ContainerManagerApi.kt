package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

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

    suspend fun fetchLogs(name: String, limit: Int = 100): DsmResult<List<DockerLogEntry>> {
        val endpoint = client.registry.resolve(CoreApiSpecs.DockerLog)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DockerLog.apiName))

        return safeCall(CoreApiSpecs.DockerLog.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list",
                extraParams = mapOf(
                    "name" to name,
                    "offset" to "0",
                    "limit" to limit.toString(),
                    "sort_dir" to "DESC",
                ),
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(DockerLogDataDto.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                DsmResult.Success(
                    envelope.data.logs.map {
                        DockerLogEntry(
                            timestamp = it.created,
                            stream = it.stream,
                            message = it.text,
                        )
                    },
                )
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.DockerLog.apiName, envelope.error))
            }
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
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(JsonElement.serializer()),
                raw,
            )
            if (envelope.success) {
                DsmResult.Success(Unit)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.DockerContainer.apiName, envelope.error))
            }
        }
    }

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
