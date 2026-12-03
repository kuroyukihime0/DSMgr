package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.SystemLogEntry
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class LogItemDto(
    val level: String = "info",
    val ltime: String = "",
    val time: String = "",
    val who: String = "",
    val descr: String = "",
    val msg: String = "",
    @SerialName("logtype")
    val logType: String = "",
)

@Serializable
private data class LogListDataDto(
    val items: List<LogItemDto> = emptyList(),
)

class LogCenterApi(
    private val client: SynologyApiClient,
) {
    private fun resolveLogEndpoint(): ResolvedEndpoint? =
        client.registry.resolve(CoreApiSpecs.CoreSyslogLog)
            ?: client.registry.resolve(CoreApiSpecs.LogCenterHistory)

    suspend fun listLogs(limit: Int = 100): DsmResult<List<SystemLogEntry>> {
        val endpoint = resolveLogEndpoint()
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.CoreSyslogLog.apiName))

        return try {
            val params = buildMap {
                put("offset", "0")
                put("limit", limit.toString())
                if (endpoint.apiName == CoreApiSpecs.CoreSyslogLog.apiName) {
                    put("target", "LOCAL")
                    put("logtype", "system")
                }
            }
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list",
                extraParams = params,
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(LogListDataDto.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                DsmResult.Success(
                    envelope.data.items.map { dto ->
                        SystemLogEntry(
                            level = dto.level.lowercase(),
                            time = dto.ltime.ifBlank { dto.time },
                            user = dto.who,
                            description = dto.descr.ifBlank { dto.msg },
                            logType = dto.logType,
                        )
                    },
                )
            } else {
                DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, envelope.error))
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            DsmResult.Failure(DsmError.Network(t.message ?: "Log Center request failed", t))
        }
    }
}
