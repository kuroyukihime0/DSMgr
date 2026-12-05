package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DashboardSnapshot
import com.iky.dsmgr.core.model.DsmResult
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

class DashboardApiTest {

    private val testRegistry = ApiRegistry(
        mapOf(
            "SYNO.Entry.Request" to ApiDescriptor("SYNO.Entry.Request", "entry.cgi", 1, 2),
            "SYNO.DSM.Info" to ApiDescriptor("SYNO.DSM.Info", "entry.cgi", 1, 2),
            "SYNO.Core.System.Utilization" to ApiDescriptor("SYNO.Core.System.Utilization", "entry.cgi", 1, 1),
            "SYNO.Storage.CGI.Storage" to ApiDescriptor("SYNO.Storage.CGI.Storage", "entry.cgi", 1, 1),
            "SYNO.Core.CurrentConnection" to ApiDescriptor("SYNO.Core.CurrentConnection", "entry.cgi", 1, 1),
            "SYNO.Core.System" to ApiDescriptor("SYNO.Core.System", "entry.cgi", 1, 3),
        ),
    )

    @Test
    fun parsesCompoundDashboardSnapshotWithStringNumbersAndPartialFailure() = runTest {
        val engine = MockEngine {
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            respond(
                """
                {
                  "success": true,
                  "data": {
                    "has_fail": false,
                    "result": [
                      {
                        "api": "SYNO.DSM.Info",
                        "method": "getinfo",
                        "version": 2,
                        "success": true,
                        "data": {"model": "DS923+", "version_string": "DSM 7.3.2-86009", "ram": 16384, "temperature": 39, "uptime": 172800}
                      },
                      {
                        "api": "SYNO.Core.System.Utilization",
                        "method": "get",
                        "version": 1,
                        "success": true,
                        "data": {
                          "cpu": {"user_load": 18, "system_load": 7},
                          "memory": {"real_usage": 42, "memory_size": 16777216},
                          "network": [{"device": "eth0", "rx": 1000, "tx": 500}, {"device": "total", "rx": 2048000, "tx": 512000}]
                        }
                      },
                      {
                        "api": "SYNO.Storage.CGI.Storage",
                        "method": "load_info",
                        "version": 1,
                        "success": true,
                        "data": {
                          "volumes": [
                            {"id": "volume_1", "status": "normal", "fs_type": "btrfs", "size": {"total": "4000000000000", "used": "1500000000000"}}
                          ],
                          "storagePools": [
                            {"id": "reuse_1", "status": "normal", "raidType": "shr_1"}
                          ]
                        }
                      },
                      {
                        "api": "SYNO.Core.CurrentConnection",
                        "method": "list",
                        "version": 1,
                        "success": true,
                        "data": {
                          "items": [
                            {"who": "admin", "from": "192.168.1.25", "type": "SMB", "time": "2026-12-03 12:00:00"}
                          ]
                        }
                      }
                    ]
                  }
                }
                """.trimIndent(),
                HttpStatusCode.OK,
                headers,
            )
        }

        val client = SynologyApiClient("https://nas.local:5001", HttpClient(engine), testRegistry)
        val api = DashboardApi(client)

        val result = assertIs<DsmResult.Success<DashboardSnapshot>>(api.fetchSnapshot())
        val snapshot = result.data

        assertEquals("DS923+", snapshot.systemInfo?.model)
        assertEquals(25, snapshot.utilization?.cpuTotalPercent)
        assertEquals(42, snapshot.utilization?.memoryUsagePercent)
        assertEquals(2048000L, snapshot.utilization?.networkRxBytesPerSec)

        assertEquals(1, snapshot.volumes.size)
        assertEquals("volume_1", snapshot.volumes.first().id)
        assertEquals(4_000_000_000_000L, snapshot.volumes.first().totalBytes)
        assertEquals(1, snapshot.pools.size)
        assertEquals("shr_1", snapshot.pools.first().raidType)

        assertEquals(1, snapshot.connections.size)
        assertEquals("SMB", snapshot.connections.first().protocol)
    }

    @Test
    fun sendsRebootAndShutdownRequests() = runTest {
        val methods = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            assertEquals("SYNO.Core.System", form["api"])
            assertEquals("3", form["version"])
            methods.add(form["method"].orEmpty())
            respond(
                """{"success": true}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val client = SynologyApiClient("https://nas.local:5001", HttpClient(engine), testRegistry)
        val api = DashboardApi(client)

        assertIs<DsmResult.Success<Unit>>(api.reboot())
        assertIs<DsmResult.Success<Unit>>(api.shutdown())
        assertEquals(listOf("reboot", "shutdown"), methods)
    }

    @Test
    fun prefersCoreSystemTemperatureOverDsmInfoTemperature() = runTest {
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val compound = form["compound"].orEmpty()
            assertEquals(true, compound.contains("SYNO.Core.System"))
            assertEquals(true, compound.contains("\"method\":\"info\""))
            respond(
                """
                {
                  "success": true,
                  "data": {
                    "has_fail": false,
                    "result": [
                      {
                        "api": "SYNO.Core.System",
                        "method": "info",
                        "version": 3,
                        "success": true,
                        "data": {"sys_temp": 45, "sys_tempwarn": false}
                      },
                      {
                        "api": "SYNO.DSM.Info",
                        "method": "getinfo",
                        "version": 2,
                        "success": true,
                        "data": {"model": "DS923+", "version_string": "DSM 7.3.2-86009", "ram": 32768, "temperature": 60, "temperature_warn": true, "uptime": 210141}
                      }
                    ]
                  }
                }
                """.trimIndent(),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val client = SynologyApiClient("https://nas.local:5001", HttpClient(engine), testRegistry)
        val api = DashboardApi(client)

        val result = assertIs<DsmResult.Success<DashboardSnapshot>>(api.fetchSnapshot(includeStorageAndConnections = false))
        assertEquals(45, result.data.systemInfo?.temperature)
        assertEquals(false, result.data.systemInfo?.temperatureWarn)
    }

    @Test
    fun fallsBackToDsmInfoTemperatureWhenCoreSystemInvalidOrMissingWarn() = runTest {
        val engine = MockEngine {
            respond(
                """
                {
                  "success": true,
                  "data": {
                    "has_fail": false,
                    "result": [
                      {
                        "api": "SYNO.Core.System",
                        "method": "info",
                        "version": 3,
                        "success": true,
                        "data": {"sys_temp": 0}
                      },
                      {
                        "api": "SYNO.DSM.Info",
                        "method": "getinfo",
                        "version": 2,
                        "success": true,
                        "data": {"model": "DS923+", "version_string": "DSM 7.3.2-86009", "ram": 32768, "temperature": 48, "temperature_warn": true, "uptime": 100}
                      }
                    ]
                  }
                }
                """.trimIndent(),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val client = SynologyApiClient("https://nas.local:5001", HttpClient(engine), testRegistry)
        val api = DashboardApi(client)

        val result = assertIs<DsmResult.Success<DashboardSnapshot>>(api.fetchSnapshot(includeStorageAndConnections = false))
        assertEquals(48, result.data.systemInfo?.temperature)
        assertEquals(true, result.data.systemInfo?.temperatureWarn)
    }
}
