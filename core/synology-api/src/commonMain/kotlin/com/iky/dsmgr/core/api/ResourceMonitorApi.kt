package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.ProcessInfo
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable

@Serializable
private data class ProcessItemDto(
    val pid: Int = 0,
    val command: String = "",
    val status: String = "",
    val cpu: Int = 0,
    val mem: Long = 0L,
)

@Serializable
private data class ProcessListDataDto(
    val process: List<ProcessItemDto> = emptyList(),
)

class ResourceMonitorApi(
    private val client: SynologyApiClient,
) {
    suspend fun listProcesses(): DsmResult<List<ProcessInfo>> {
        val endpoint = client.registry.resolve(CoreApiSpecs.SystemProcess)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.SystemProcess.apiName))

        return try {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list",
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(ProcessListDataDto.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                val mapped = envelope.data.process.map {
                    ProcessInfo(
                        pid = it.pid,
                        command = it.command,
                        status = it.status,
                        cpuPermille = it.cpu,
                        memoryKb = it.mem,
                    )
                }.sortedByDescending { it.cpuPermille }
                DsmResult.Success(mapped)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, envelope.error))
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            DsmResult.Failure(DsmError.Network(t.message ?: "Failed to list processes", t))
        }
    }
}
