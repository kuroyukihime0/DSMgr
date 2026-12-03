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
)

data class AuthSession(
    val profile: NasProfile,
    val sid: String,
    val synoToken: String,
    val deviceId: String?,
    val systemInfo: DsmSystemInfo?,
    val capabilities: DsmCapabilities,
)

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
        get() = "${if (useHttps) "https" else "http"}://${host.trim()}:$port"
}
