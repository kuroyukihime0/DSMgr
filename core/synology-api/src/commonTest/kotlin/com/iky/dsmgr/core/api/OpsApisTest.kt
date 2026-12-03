package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.SystemLogEntry
import com.iky.dsmgr.core.model.VmmGuest
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class OpsApisTest {

    private val registry = ApiRegistry(
        mapOf(
            "SYNO.Virtualization.API.Guest" to ApiDescriptor("SYNO.Virtualization.API.Guest", "entry.cgi", 1, 1),
            "SYNO.Virtualization.API.Guest.Action" to ApiDescriptor("SYNO.Virtualization.API.Guest.Action", "entry.cgi", 1, 1),
            "SYNO.Core.SyslogClient.Log" to ApiDescriptor("SYNO.Core.SyslogClient.Log", "entry.cgi", 1, 1),
        ),
    )

    @Test
    fun listsAndControlsVmmGuests() = runTest {
        val actions = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            when (form["api"]) {
                "SYNO.Virtualization.API.Guest" -> respond(
                    """
                    {
                      "success": true,
                      "data": {
                        "guests": [
                          {"guest_id": "vm-1", "guest_name": "Ubuntu-Lab", "status": "running", "vcpu_num": 4, "vram_size": 4096}
                        ]
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    headers,
                )

                "SYNO.Virtualization.API.Guest.Action" -> {
                    actions.add("${form["method"]}:${form["guest_id"]}")
                    respond("""{"success": true, "data": {}}""", HttpStatusCode.OK, headers)
                }

                else -> respond("""{"success": false, "error": {"code": 102}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = VmmApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        val guests = assertIs<DsmResult.Success<List<VmmGuest>>>(api.listGuests()).data
        assertEquals(1, guests.size)
        assertTrue(guests.first().isRunning)
        assertEquals(4, guests.first().vcpuCount)

        assertIs<DsmResult.Success<Unit>>(api.shutdown("vm-1"))
        assertIs<DsmResult.Success<Unit>>(api.powerOn("vm-1"))
        assertEquals(listOf("shutdown:vm-1", "poweron:vm-1"), actions)
    }

    @Test
    fun listsSystemLogs() = runTest {
        val engine = MockEngine {
            respond(
                """
                {
                  "success": true,
                  "data": {
                    "items": [
                      {"level": "warn", "ltime": "2026-12-03 15:00:00", "who": "admin", "descr": "Login failed from 192.168.1.99", "logtype": "Connection"}
                    ]
                  }
                }
                """.trimIndent(),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val api = LogCenterApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        val logs = assertIs<DsmResult.Success<List<SystemLogEntry>>>(api.listLogs()).data
        assertEquals(1, logs.size)
        assertEquals("warn", logs.first().level)
        assertEquals("admin", logs.first().user)
    }
}
