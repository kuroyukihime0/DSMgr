package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.InstalledPackage
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
private data class PackageAdditionalDto(
    val status: String = "",
    val description: String = "",
    @SerialName("dname")
    val displayName: String = "",
)

@Serializable
private data class PackageItemDto(
    val id: String = "",
    val name: String = "",
    val dname: String = "",
    val version: String = "",
    val additional: PackageAdditionalDto? = null,
)

@Serializable
private data class PackageListDataDto(
    val packages: List<PackageItemDto> = emptyList(),
)

class PackageCenterApi(
    private val client: SynologyApiClient,
) {
    suspend fun listInstalledPackages(): DsmResult<List<InstalledPackage>> {
        val endpoint = client.registry.resolve(CoreApiSpecs.CorePackage)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.CorePackage.apiName))

        return safeCall(CoreApiSpecs.CorePackage.apiName) {
            var raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list",
                extraParams = mapOf(
                    "additional" to """["status","description"]""",
                ),
            )
            var envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(PackageListDataDto.serializer()),
                raw,
            )
            // Fallback for DSM builds that reject specific `additional` fields with code 120
            if (!envelope.success && envelope.error?.code == 120) {
                raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "list",
                )
                envelope = DsmJson.decodeFromString(
                    SynoEnvelope.serializer(PackageListDataDto.serializer()),
                    raw,
                )
            }
            if (envelope.success && envelope.data != null) {
                val mapped = envelope.data.packages.map { dto ->
                    val status = dto.additional?.status.orEmpty().ifBlank { "unknown" }
                    val displayName = dto.dname
                        .ifBlank { dto.additional?.displayName.orEmpty() }
                        .ifBlank { dto.name.ifBlank { dto.id } }
                    InstalledPackage(
                        id = dto.id,
                        name = displayName,
                        version = dto.version,
                        status = status,
                        isRunning = status.equals("running", ignoreCase = true),
                        description = dto.additional?.description.orEmpty(),
                    )
                }.sortedWith(compareByDescending<InstalledPackage> { it.isRunning }.thenBy { it.name.lowercase() })
                DsmResult.Success(mapped)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.CorePackage.apiName, envelope.error))
            }
        }
    }

    suspend fun startPackage(packageId: String): DsmResult<Unit> = executeControl("start", packageId)

    suspend fun stopPackage(packageId: String): DsmResult<Unit> = executeControl("stop", packageId)

    private suspend fun executeControl(method: String, packageId: String): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.CorePackageControl)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.CorePackageControl.apiName))

        return safeCall(CoreApiSpecs.CorePackageControl.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = method,
                extraParams = mapOf("id" to packageId),
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(JsonElement.serializer()),
                raw,
            )
            if (envelope.success) {
                DsmResult.Success(Unit)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.CorePackageControl.apiName, envelope.error))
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
        DsmResult.Failure(DsmError.Network(t.message ?: "Package Center request failed: $apiName", t))
    }
}
