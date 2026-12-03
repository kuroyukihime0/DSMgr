package com.iky.dsmgr.core.network

import com.iky.dsmgr.core.model.SslPolicy
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UnsafeNumber
import platform.Foundation.NSURLAuthenticationMethodServerTrust
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLSessionAuthChallengePerformDefaultHandling
import platform.Foundation.NSURLSessionAuthChallengeUseCredential
import platform.Foundation.credentialForTrust
import platform.Foundation.serverTrust

@OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
actual fun createPlatformHttpClient(
    sslPolicy: SslPolicy,
    pinnedCertSha256: String?,
    block: HttpClientConfig<*>.() -> Unit,
): HttpClient = HttpClient(Darwin) {
    engine {
        configureRequest {
            setAllowsCellularAccess(true)
        }
        if (sslPolicy == SslPolicy.TRUST_ALL || (sslPolicy == SslPolicy.TOFU_PINNING && pinnedCertSha256.isNullOrBlank())) {
            handleChallenge { _, _, challenge, completionHandler ->
                if (challenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust) {
                    val serverTrust = challenge.protectionSpace.serverTrust
                    if (serverTrust != null) {
                        completionHandler(
                            NSURLSessionAuthChallengeUseCredential,
                            NSURLCredential.credentialForTrust(serverTrust),
                        )
                        return@handleChallenge
                    }
                }
                completionHandler(NSURLSessionAuthChallengePerformDefaultHandling, null)
            }
        }
    }
    installDsmDefaults()
    block()
}
