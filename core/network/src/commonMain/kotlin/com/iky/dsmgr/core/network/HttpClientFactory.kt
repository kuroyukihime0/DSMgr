package com.iky.dsmgr.core.network

import com.iky.dsmgr.core.model.SslPolicy
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

val DsmJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
}

expect fun createPlatformHttpClient(
    sslPolicy: SslPolicy = SslPolicy.STRICT_CA,
    pinnedCertSha256: String? = null,
    block: HttpClientConfig<*>.() -> Unit = {},
): HttpClient

fun HttpClientConfig<*>.installDsmDefaults() {
    install(ContentNegotiation) {
        json(DsmJson)
    }
    install(HttpCookies)
    install(WebSockets) {
        pingIntervalMillis = 20_000L
    }
    install(HttpTimeout) {
        requestTimeoutMillis = 30_000
        connectTimeoutMillis = 15_000
        socketTimeoutMillis = 30_000
    }
}
