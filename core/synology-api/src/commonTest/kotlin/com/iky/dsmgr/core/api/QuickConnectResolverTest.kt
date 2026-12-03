package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class QuickConnectResolverTest {

    @Test
    fun resolvesLanDdnsExternalAndRelayCandidatesInPriorityOrder() = runTest {
        val engine = MockEngine {
            respond(
                """
                {
                  "errno": 0,
                  "service": {"port": 5001, "ext_port": 5001, "relay_ip": "1.2.3.4", "relay_port": 443, "relay_region": "cn2"},
                  "server": {
                    "ddns": "myhome.synology.me",
                    "external": {"ip": "203.0.113.10"},
                    "interface": [{"ip": "192.168.1.50"}]
                  }
                }
                """.trimIndent(),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val resolver = QuickConnectResolver(HttpClient(engine))
        val result = assertIs<DsmResult.Success<QuickConnectResolution>>(resolver.resolve("mynas")).data

        assertEquals("mynas", result.serverId)
        assertEquals("https://192.168.1.50:5001", result.candidateBaseUrls[0])
        assertTrue(result.candidateBaseUrls.contains("https://myhome.synology.me:5001"))
        assertTrue(result.candidateBaseUrls.contains("https://203.0.113.10:5001"))
        assertTrue(result.candidateBaseUrls.contains("https://mynas.cn2.quickconnect.to"))
    }

    @Test
    fun usesHttpPortalIdWhenPreferHttpsIsFalse() = runTest {
        var capturedBody = ""
        val engine = MockEngine { request ->
            capturedBody = assertIs<TextContent>(request.body).text
            respond(
                """{"errno": 0, "service": {"port": 5000}, "server": {"interface": [{"ip": "192.168.1.50"}]}}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val resolver = QuickConnectResolver(HttpClient(engine))
        val result = assertIs<DsmResult.Success<QuickConnectResolution>>(resolver.resolve("mynas", preferHttps = false)).data

        assertTrue(capturedBody.contains(""""id":"dsm_portal""""))
        assertEquals("http://192.168.1.50:5000", result.candidateBaseUrls.first())
    }
}
