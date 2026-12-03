package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.ProcessInfo
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ResourceMonitorApiTest {

    private val registry = ApiRegistry(
        mapOf(
            "SYNO.Core.System.Process" to ApiDescriptor("SYNO.Core.System.Process", "entry.cgi", 1, 1),
        ),
    )

    @Test
    fun listsProcessesSortedByCpuDescending() = runTest {
        val engine = MockEngine {
            respond(
                """
                {
                  "success": true,
                  "data": {
                    "process": [
                      {"pid": 101, "command": "nginx", "status": "S", "cpu": 15, "mem": 24576},
                      {"pid": 202, "command": "ffmpeg", "status": "R", "cpu": 345, "mem": 524288}
                    ]
                  }
                }
                """.trimIndent(),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val api = ResourceMonitorApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        val processes = assertIs<DsmResult.Success<List<ProcessInfo>>>(api.listProcesses()).data
        assertEquals(2, processes.size)
        assertEquals("ffmpeg", processes[0].command)
        assertEquals(34.5, processes[0].cpuPercent)
        assertEquals("nginx", processes[1].command)
    }
}
