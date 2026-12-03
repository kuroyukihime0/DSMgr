package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.TwoFactorType
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SynologyApiClientTest {

    private val apiInfoJson = """
        {
          "success": true,
          "data": {
            "SYNO.API.Auth": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 7},
            "SYNO.DSM.Info": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 2},
            "SYNO.Entry.Request": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 2},
            "SYNO.FileStation.List": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 2},
            "SYNO.Docker.Container": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 1},
            "SYNO.Docker.Project": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 1},
            "SYNO.Storage.Tiering.Plan": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 1}
          }
        }
    """.trimIndent()

    @Test
    fun loginWith2FaThenFetchDsmInfoInjectsSynoTokenAndCookie() = runTest {
        var capturedTokenHeader: String? = null
        var capturedCookieHeader: String? = null
        var loginAttempt = 0

        val engine = MockEngine { request ->
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val url = request.url.toString()

            if (request.method == HttpMethod.Get && url.contains("SYNO.API.Info")) {
                return@MockEngine respond(apiInfoJson, HttpStatusCode.OK, headers)
            }

            assertEquals(HttpMethod.Post, request.method)
            val form = assertIs<FormDataContent>(request.body).formData
            val api = form["api"]

            when (api) {
                "SYNO.API.Auth" -> {
                    assertEquals("7", form["version"])
                    assertEquals("yes", form["enable_syno_token"])
                    assertEquals("cookie", form["format"])
                    loginAttempt++
                    if (form["otp_code"] == null) {
                        respond(
                            """{"success":false,"error":{"code":403,"errors":{"types":[{"type":"otp"}]}}}""",
                            HttpStatusCode.OK,
                            headers,
                        )
                    } else {
                        assertEquals("123456", form["otp_code"])
                        respond(
                            """{"success":true,"data":{"sid":"SID_73","synotoken":"TOKEN_74","did":"DID_ABC"}}""",
                            HttpStatusCode.OK,
                            headers,
                        )
                    }
                }

                "SYNO.DSM.Info" -> {
                    capturedTokenHeader = request.headers["X-SYNO-TOKEN"]
                    capturedCookieHeader = request.headers[HttpHeaders.Cookie]
                    respond(
                        """{"success":true,"data":{"model":"DS923+","version_string":"DSM 7.4-90080","ram":8192,"temperature":42,"temperature_warn":false,"uptime":86400}}""",
                        HttpStatusCode.OK,
                        headers,
                    )
                }

                else -> respond("""{"success":false,"error":{"code":102}}""", HttpStatusCode.OK, headers)
            }
        }

        val client = SynologyApiClient("https://nas.local:5001", HttpClient(engine))

        val infoResult = client.fetchApiInfo()
        assertIs<DsmResult.Success<ApiRegistry>>(infoResult)
        assertTrue(client.capabilities.hasContainerProjects)
        assertTrue(client.capabilities.hasStorageTiering)

        val firstLogin = client.login("admin", "secret")
        val twoFactorFailure = assertIs<DsmResult.Failure>(firstLogin)
        val twoFactorError = assertIs<DsmError.TwoFactorRequired>(twoFactorFailure.error)
        assertEquals(TwoFactorType.OTP, twoFactorError.type)

        val secondLogin = client.login("admin", "secret", otpCode = "123456")
        val loginSuccess = assertIs<DsmResult.Success<LoginOutcome>>(secondLogin)
        assertEquals("SID_73", loginSuccess.data.sid)
        assertEquals("TOKEN_74", loginSuccess.data.synoToken)
        assertEquals("DID_ABC", loginSuccess.data.deviceId)
        assertEquals(2, loginAttempt)

        val dsmInfo = client.fetchDsmInfo()
        val infoSuccess = assertIs<DsmResult.Success<*>>(dsmInfo)
        assertEquals("TOKEN_74", capturedTokenHeader)
        assertEquals("id=SID_73; did=DID_ABC", capturedCookieHeader)
        assertTrue(infoSuccess.data.toString().contains("DSM 7.4-90080"))
    }

    @Test
    fun mapsSessionExpiredAndSupportsCompoundRequest() = runTest {
        val engine = MockEngine { request ->
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            if (request.method == HttpMethod.Get) {
                return@MockEngine respond(apiInfoJson, HttpStatusCode.OK, headers)
            }
            val form = assertIs<FormDataContent>(request.body).formData
            when (form["api"]) {
                "SYNO.DSM.Info" -> respond("""{"success":false,"error":{"code":119}}""", HttpStatusCode.OK, headers)
                "SYNO.Entry.Request" -> {
                    assertEquals("parallel", form["mode"])
                    assertEquals("false", form["stop_when_error"])
                    respond(
                        """
                        {
                          "success": true,
                          "data": {
                            "has_fail": true,
                            "result": [
                              {"api":"SYNO.DSM.Info","method":"getinfo","version":2,"success":true,"data":{"model":"DS923+"}},
                              {"api":"SYNO.Docker.Container","method":"list","version":1,"success":false,"error":{"code":105}}
                            ]
                          }
                        }
                        """.trimIndent(),
                        HttpStatusCode.OK,
                        headers,
                    )
                }
                else -> respond("""{"success":false,"error":{"code":102}}""", HttpStatusCode.OK, headers)
            }
        }

        val client = SynologyApiClient("https://nas.local:5001", HttpClient(engine))
        client.fetchApiInfo()

        val expired = assertIs<DsmResult.Failure>(client.fetchDsmInfo())
        val expiredErr = assertIs<DsmError.SessionExpired>(expired.error)
        assertEquals(119, expiredErr.code)

        val compound = client.executeCompound(
            listOf(
                CompoundSubRequest("SYNO.DSM.Info", "getinfo", 2),
                CompoundSubRequest("SYNO.Docker.Container", "list", 1),
            ),
        )
        val compoundSuccess = assertIs<DsmResult.Success<List<CompoundItemResultDto>>>(compound)
        assertEquals(2, compoundSuccess.data.size)
        assertTrue(compoundSuccess.data[0].success)
        assertEquals(105, compoundSuccess.data[1].error?.code)
    }

    @Test
    fun mapsCode403AsPermissionDeniedForNonAuthApis() {
        val authErr = SynoErrorMapper.map(CoreApiSpecs.Auth.apiName, SynoErrorPayload(403))
        assertIs<DsmError.TwoFactorRequired>(authErr)

        val fileErr = SynoErrorMapper.map(CoreApiSpecs.FileStationList.apiName, SynoErrorPayload(403))
        val denied = assertIs<DsmError.PermissionDenied>(fileErr)
        assertEquals(403, denied.code)
    }
}
