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
    val sslPolicy: SslPolicy = SslPolicy.TRUST_ALL,
    val pinnedCertSha256: String? = null,
    val username: String,
    val dsmVersion: String? = null,
    val model: String? = null,
    val quickConnectId: String? = null,
) {
    val baseUrl: String
        get() {
            val cleaned = host.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
                .trim()
            val isIpv6 = cleaned.startsWith("[") || cleaned.count { it == ':' } > 1
            val hostOnly = when {
                cleaned.startsWith("[") && cleaned.contains("]") -> cleaned.substring(0, cleaned.indexOf(']') + 1)
                !isIpv6 && cleaned.contains(":") -> cleaned.substringBefore(":")
                else -> cleaned
            }
            val formattedHost = if (isIpv6 && !hostOnly.startsWith("[")) "[$hostOnly]" else hostOnly
            return "${if (useHttps) "https" else "http"}://$formattedHost:$port"
        }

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

fun DsmError.toLocalizedMessage(): String = when (this) {
    is DsmError.Network -> "Network error: $message"
    is DsmError.SslUntrusted -> "Untrusted certificate ($host). Please check SSL policy."
    is DsmError.TwoFactorRequired -> "Two-factor authentication required (6-digit OTP)."
    is DsmError.PermissionDenied -> "Authentication failed or permission denied (code $code)."
    is DsmError.SessionExpired -> "Session expired, please sign in again (code $code)."
    is DsmError.ApiUnsupported -> "API not supported by target NAS: $apiName."
    is DsmError.ServerError -> rawMessage?.takeIf { it.isNotBlank() }?.let { "Server error ($code): $it" }
        ?: "Server returned error (code $code)."
}
