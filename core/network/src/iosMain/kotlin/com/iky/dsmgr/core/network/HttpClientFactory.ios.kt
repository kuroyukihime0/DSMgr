package com.iky.dsmgr.core.network

import com.iky.dsmgr.core.model.SslPolicy
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UnsafeNumber
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.CoreFoundation.CFDataGetBytePtr
import platform.CoreFoundation.CFDataGetLength
import platform.CoreFoundation.CFRelease
import platform.Foundation.NSURLAuthenticationMethodServerTrust
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLSessionAuthChallengeCancelAuthenticationChallenge
import platform.Foundation.NSURLSessionAuthChallengePerformDefaultHandling
import platform.Foundation.NSURLSessionAuthChallengeUseCredential
import platform.Foundation.credentialForTrust
import platform.Foundation.serverTrust
import platform.Security.SecCertificateCopyData
import platform.Security.SecTrustGetCertificateAtIndex
import platform.Security.SecTrustGetCertificateCount
import platform.Security.SecTrustRef

@OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
actual fun createPlatformHttpClient(
    sslPolicy: SslPolicy,
    pinnedCertSha256: String?,
    block: HttpClientConfig<*>.() -> Unit,
): HttpClient = HttpClient(Darwin) {
    val normalizedPin = pinnedCertSha256
        ?.replace(":", "")
        ?.replace(" ", "")
        ?.trim()
        ?.lowercase()
        ?.takeIf { it.isNotEmpty() }

    engine {
        configureRequest {
            setAllowsCellularAccess(true)
        }
        if (sslPolicy == SslPolicy.TRUST_ALL || sslPolicy == SslPolicy.TOFU_PINNING) {
            handleChallenge { _, _, challenge, completionHandler ->
                if (challenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust) {
                    val serverTrust = challenge.protectionSpace.serverTrust
                    if (serverTrust != null) {
                        val trusted = when {
                            sslPolicy == SslPolicy.TRUST_ALL -> true
                            normalizedPin == null -> false
                            else -> verifyLeafCertSha256(serverTrust, normalizedPin)
                        }
                        if (trusted) {
                            completionHandler(
                                NSURLSessionAuthChallengeUseCredential,
                                NSURLCredential.credentialForTrust(serverTrust),
                            )
                        } else {
                            completionHandler(
                                NSURLSessionAuthChallengeCancelAuthenticationChallenge,
                                null,
                            )
                        }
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

@OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
private fun verifyLeafCertSha256(serverTrust: SecTrustRef, expectedHex: String): Boolean {
    if (SecTrustGetCertificateCount(serverTrust) <= 0L) return false
    val leafCert = SecTrustGetCertificateAtIndex(serverTrust, 0L) ?: return false
    val derData = SecCertificateCopyData(leafCert) ?: return false
    return try {
        val ptr = CFDataGetBytePtr(derData) ?: return false
        val len = CFDataGetLength(derData)
        if (len <= 0L) return false
        val digest = UByteArray(CC_SHA256_DIGEST_LENGTH)
        digest.usePinned { pinned ->
            CC_SHA256(ptr, len.toUInt(), pinned.addressOf(0))
        }
        val actualHex = buildString(CC_SHA256_DIGEST_LENGTH * 2) {
            for (b in digest) {
                val v = b.toInt() and 0xFF
                append("0123456789abcdef"[v ushr 4])
                append("0123456789abcdef"[v and 0x0F])
            }
        }
        actualHex == expectedHex
    } finally {
        CFRelease(derData)
    }
}
