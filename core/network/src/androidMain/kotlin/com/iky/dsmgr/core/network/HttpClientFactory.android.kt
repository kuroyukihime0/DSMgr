package com.iky.dsmgr.core.network

import com.iky.dsmgr.core.model.SslPolicy
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

actual fun createPlatformHttpClient(
    sslPolicy: SslPolicy,
    pinnedCertSha256: String?,
    block: HttpClientConfig<*>.() -> Unit,
): HttpClient = HttpClient(OkHttp) {
    engine {
        config {
            pingInterval(20, TimeUnit.SECONDS)
            if (sslPolicy == SslPolicy.TRUST_ALL || sslPolicy == SslPolicy.TOFU_PINNING) {
                val normalizedPin = pinnedCertSha256
                    ?.replace(":", "")
                    ?.replace(" ", "")
                    ?.trim()
                    ?.lowercase()
                val trustManager = object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                        if (sslPolicy == SslPolicy.TOFU_PINNING) {
                            if (normalizedPin.isNullOrEmpty()) {
                                throw CertificateException("TOFU_PINNING requires a pinned SHA-256 certificate fingerprint")
                            }
                            val leaf = chain?.firstOrNull()
                                ?: throw CertificateException("Empty server certificate chain")
                            val digest = MessageDigest.getInstance("SHA-256").digest(leaf.encoded)
                            val fingerprint = digest.joinToString("") { "%02x".format(it) }
                            if (fingerprint != normalizedPin) {
                                throw CertificateException("Certificate SHA-256 mismatch: $fingerprint")
                            }
                        }
                    }

                    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                }
                val sslContext = SSLContext.getInstance("TLS").apply {
                    init(null, arrayOf(trustManager), SecureRandom())
                }
                sslSocketFactory(sslContext.socketFactory, trustManager)
                hostnameVerifier { _, _ -> true }
            }
        }
    }
    installDsmDefaults()
    block()
}
