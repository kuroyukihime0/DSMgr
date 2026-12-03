package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.VmmGuest
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
private data class VmmGuestDto(
    @SerialName("guest_id")
    val guestId: String = "",
    @SerialName("guest_name")
    val guestName: String = "",
    val name: String = "",
    val status: String = "",
    @SerialName("vcpu_num")
    val vcpuNum: Int = 0,
    @SerialName("vram_size")
    val vramSize: Long = 0L,
    val description: String = "",
)

@Serializable
private data class VmmGuestListDataDto(
    val guests: List<VmmGuestDto> = emptyList(),
)

class VmmApi(
    private val client: SynologyApiClient,
) {
    private fun resolveGuestEndpoint(): ResolvedEndpoint? =
        client.registry.resolve(CoreApiSpecs.VirtualizationGuest)
            ?: client.registry.resolve(CoreApiSpecs.VirtualizationLegacyGuest)

    private fun resolveActionEndpoint(): ResolvedEndpoint? =
        client.registry.resolve(CoreApiSpecs.VirtualizationGuestAction)
            ?: resolveGuestEndpoint()

    suspend fun listGuests(): DsmResult<List<VmmGuest>> {
        val endpoint = resolveGuestEndpoint()
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.VirtualizationGuest.apiName))

        return safeCall(endpoint.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list",
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(VmmGuestListDataDto.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                val mapped = envelope.data.guests.map { dto ->
                    val status = dto.status.ifBlank { "unknown" }
                    VmmGuest(
                        id = dto.guestId.ifBlank { dto.guestName.ifBlank { dto.name } },
                        name = dto.guestName.ifBlank { dto.name.ifBlank { dto.guestId } },
                        status = status,
                        isRunning = status.equals("running", ignoreCase = true),
                        vcpuCount = dto.vcpuNum,
                        vramMb = dto.vramSize,
                        description = dto.description,
                    )
                }.sortedWith(compareByDescending<VmmGuest> { it.isRunning }.thenBy { it.name.lowercase() })
                DsmResult.Success(mapped)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, envelope.error))
            }
        }
    }

    suspend fun powerOn(guestId: String): DsmResult<Unit> = executeAction("poweron", guestId)

    suspend fun shutdown(guestId: String): DsmResult<Unit> = executeAction("shutdown", guestId)

    suspend fun forcePowerOff(guestId: String): DsmResult<Unit> = executeAction("poweroff", guestId)

    private suspend fun executeAction(method: String, guestId: String): DsmResult<Unit> {
        val endpoint = resolveActionEndpoint()
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.VirtualizationGuestAction.apiName))

        return safeCall(endpoint.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = method,
                extraParams = mapOf("guest_id" to guestId),
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(JsonElement.serializer()),
                raw,
            )
            if (envelope.success) {
                DsmResult.Success(Unit)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, envelope.error))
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
        DsmResult.Failure(DsmError.Network(t.message ?: "VMM request failed: $apiName", t))
    }
}
