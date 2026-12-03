package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DownloadTask
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement

@Serializable
private data class DownloadDetailDto(
    val destination: String = "",
)

@Serializable
private data class DownloadTransferDto(
    @SerialName("size_downloaded")
    val sizeDownloaded: Long = 0L,
    @SerialName("speed_download")
    val speedDownload: Long = 0L,
    @SerialName("speed_upload")
    val speedUpload: Long = 0L,
)

@Serializable
private data class DownloadAdditionalDto(
    val detail: DownloadDetailDto? = null,
    val transfer: DownloadTransferDto? = null,
)

@Serializable
private data class DownloadTaskDto(
    val id: String = "",
    val title: String = "",
    val type: String = "",
    val status: String = "",
    val size: Long = 0L,
    val additional: DownloadAdditionalDto? = null,
)

@Serializable
private data class DownloadTaskListDataDto(
    val tasks: List<DownloadTaskDto> = emptyList(),
)

class DownloadStationApi(
    private val client: SynologyApiClient,
) {
    private fun resolveTaskEndpoint(): Pair<ResolvedEndpoint?, Boolean> {
        client.registry.resolve(CoreApiSpecs.DownloadStationTask)?.let { return it to true }
        client.registry.resolve(CoreApiSpecs.DownloadStationLegacyTask)?.let { return it to false }
        return null to false
    }

    suspend fun listTasks(): DsmResult<List<DownloadTask>> {
        val (endpoint, _) = resolveTaskEndpoint()
        if (endpoint == null) {
            return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DownloadStationTask.apiName))
        }

        return safeCall(endpoint.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list",
                extraParams = mapOf(
                    "offset" to "0",
                    "limit" to "200",
                    "additional" to """["detail","transfer"]""",
                ),
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(DownloadTaskListDataDto.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                val mapped = envelope.data.tasks.map { dto ->
                    DownloadTask(
                        id = dto.id,
                        title = dto.title.ifBlank { dto.id },
                        type = dto.type,
                        status = dto.status,
                        totalBytes = dto.size,
                        downloadedBytes = dto.additional?.transfer?.sizeDownloaded ?: 0L,
                        downloadSpeedBytesPerSec = dto.additional?.transfer?.speedDownload ?: 0L,
                        uploadSpeedBytesPerSec = dto.additional?.transfer?.speedUpload ?: 0L,
                        destination = dto.additional?.detail?.destination.orEmpty(),
                    )
                }
                DsmResult.Success(mapped)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, envelope.error))
            }
        }
    }

    suspend fun createTask(uri: String, destination: String? = null): DsmResult<Unit> {
        val (endpoint, isV2) = resolveTaskEndpoint()
        if (endpoint == null) {
            return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DownloadStationTask.apiName))
        }

        return safeCall(endpoint.apiName) {
            val params = buildMap {
                if (isV2) {
                    put("type", "url")
                    put("url", encodeStringList(listOf(uri.trim())))
                    put("create_list", "false")
                } else {
                    put("uri", uri.trim())
                }
                if (!destination.isNullOrBlank()) {
                    put("destination", destination.trim())
                }
            }
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "create",
                extraParams = params,
            )
            decodeUnitResult(endpoint.apiName, raw)
        }
    }

    suspend fun pauseTask(taskId: String): DsmResult<Unit> = executeTaskControl("pause", taskId)

    suspend fun resumeTask(taskId: String): DsmResult<Unit> = executeTaskControl("resume", taskId)

    suspend fun deleteTask(taskId: String): DsmResult<Unit> = executeTaskControl("delete", taskId)

    private suspend fun executeTaskControl(method: String, taskId: String): DsmResult<Unit> {
        val (endpoint, isV2) = resolveTaskEndpoint()
        if (endpoint == null) {
            return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DownloadStationTask.apiName))
        }

        return safeCall(endpoint.apiName) {
            val params = buildMap {
                put("id", if (isV2) encodeStringList(listOf(taskId)) else taskId)
                if (method == "delete") {
                    put("force_complete", "false")
                }
            }
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = method,
                extraParams = params,
            )
            decodeUnitResult(endpoint.apiName, raw)
        }
    }

    private fun decodeUnitResult(apiName: String, raw: String): DsmResult<Unit> {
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

    private fun encodeStringList(items: List<String>): String =
        DsmJson.encodeToString(ListSerializer(String.serializer()), items)

    private suspend inline fun <T> safeCall(
        apiName: String,
        block: () -> DsmResult<T>,
    ): DsmResult<T> = try {
        block()
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        DsmResult.Failure(DsmError.Network(t.message ?: "Download Station request failed: $apiName", t))
    }
}
