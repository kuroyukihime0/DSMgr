package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class SslPolicy {
    STRICT_CA,
    TOFU_PINNING,
    TRUST_ALL,
}

@Serializable
data class NasProfile(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 5001,
    val useHttps: Boolean = true,
    val sslPolicy: SslPolicy = SslPolicy.TOFU_PINNING,
    val pinnedCertSha256: String? = null,
    val username: String,
    val dsmVersion: String? = null,
    val model: String? = null,
    val quickConnectId: String? = null,
) {
    val baseUrl: String
        get() = "${if (useHttps) "https" else "http"}://$host:$port"

    val displayEndpoint: String
        get() = quickConnectId?.takeIf { it.isNotBlank() }?.let { "QuickConnect: $it" } ?: baseUrl
}

@Serializable
data class ApiDescriptor(
    val name: String,
    val path: String,
    val minVersion: Int,
    val maxVersion: Int,
    val requestFormat: String? = null,
)

data class DsmCapabilities(
    val hasFileStation: Boolean = false,
    val hasContainerManager: Boolean = false,
    val hasContainerProjects: Boolean = false,
    val hasDownloadStation: Boolean = false,
    val hasVirtualMachineManager: Boolean = false,
    val hasStorageTiering: Boolean = false,
    val hasPhotos: Boolean = false,
)

enum class TwoFactorType {
    OTP,
    APPROVE_SIGN_IN,
    UNKNOWN,
}

sealed interface DsmError {
    data class Network(val message: String, val cause: Throwable? = null) : DsmError
    data class SslUntrusted(val host: String, val sha256Fingerprint: String) : DsmError
    data class SessionExpired(val code: Int) : DsmError
    data class TwoFactorRequired(val type: TwoFactorType) : DsmError
    data class PermissionDenied(val code: Int) : DsmError
    data class ApiUnsupported(val apiName: String) : DsmError
    data class ServerError(val code: Int, val rawMessage: String? = null) : DsmError
}

sealed interface DsmResult<out T> {
    data class Success<T>(val data: T) : DsmResult<T>
    data class Failure(val error: DsmError) : DsmResult<Nothing>
}
