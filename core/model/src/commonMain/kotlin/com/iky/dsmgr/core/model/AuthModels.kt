package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
data class DsmSystemInfo(
    val model: String = "Unknown",
    val versionString: String = "",
    val ramMb: Long = 0,
    val temperature: Int? = null,
    val temperatureWarn: Boolean = false,
    val uptimeSeconds: Long = 0,
    val hostname: String? = null,
)

data class AuthSession(
    val profile: NasProfile,
    val sid: String,
    val synoToken: String,
    val deviceId: String?,
    val systemInfo: DsmSystemInfo?,
    val capabilities: DsmCapabilities,
) {
    val serverName: String
        get() = systemInfo?.hostname?.takeIf { it.isNotBlank() }
            ?: profile.name.takeIf { it.isNotBlank() }
            ?: systemInfo?.model?.takeIf { it.isNotBlank() }
            ?: profile.host
}

data class LoginRequest(
    val host: String,
    val port: Int = 5001,
    val useHttps: Boolean = true,
    val sslPolicy: SslPolicy = SslPolicy.TRUST_ALL,
    val pinnedCertSha256: String? = null,
    val username: String,
    val password: String,
    val otpCode: String? = null,
    val deviceId: String? = null,
    val rememberDevice: Boolean = true,
    val quickConnectId: String? = null,
) {
    val baseUrl: String
        get() {
            val cleaned = host.trim()
                .replace(Regex("^https?://", RegexOption.IGNORE_CASE), "")
                .substringBefore('/')
                .trim()
            val formattedHost = when {
                cleaned.startsWith('[') -> {
                    val closingIdx = cleaned.indexOf(']')
                    if (closingIdx > 0) cleaned.substring(0, closingIdx + 1) else cleaned
                }
                cleaned.count { it == ':' } > 1 -> "[$cleaned]"
                cleaned.contains(':') -> cleaned.substringBefore(':')
                else -> cleaned
            }
            return "${if (useHttps) "https" else "http"}://$formattedHost:$port"
        }
}
