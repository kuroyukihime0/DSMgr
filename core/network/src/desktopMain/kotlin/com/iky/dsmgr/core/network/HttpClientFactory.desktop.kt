package com.iky.dsmgr.core.network

import com.iky.dsmgr.core.model.SslPolicy
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

actual fun createPlatformHttpClient(
    sslPolicy: SslPolicy,
    pinnedCertSha256: String?,
    block: HttpClientConfig<*>.() -> Unit,
): HttpClient = HttpClient(OkHttp) {
    engine {
        if (sslPolicy == SslPolicy.TRUST_ALL) {
            config {
                val trustAll = object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                }
                val sslContext = SSLContext.getInstance("TLS").apply {
                    init(null, arrayOf(trustAll), SecureRandom())
                }
                sslSocketFactory(sslContext.socketFactory, trustAll)
                hostnameVerifier { _, _ -> true }
            }
        }
    }
    installDsmDefaults()
    block()
}
