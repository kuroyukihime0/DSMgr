package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DownloadTask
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
import kotlin.test.assertTrue

class DownloadStationApiTest {

    private val registryV2 = ApiRegistry(
        mapOf(
            "SYNO.DownloadStation2.Task" to ApiDescriptor("SYNO.DownloadStation2.Task", "entry.cgi", 1, 2),
        ),
    )

    @Test
    fun listsCreatesAndControlsDownloadTasksV2() = runTest {
        val calls = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            assertEquals("SYNO.DownloadStation2.Task", form["api"])
            val method = form["method"].orEmpty()
            calls.add(method)
            when (method) {
                "list" -> respond(
                    """
                    {
                      "success": true,
                      "data": {
                        "tasks": [
                          {
                            "id": "dbid_1",
                            "title": "ubuntu-24.04.iso",
                            "type": "bt",
                            "status": "downloading",
                            "size": 1000000,
                            "additional": {
                              "detail": {"destination": "downloads"},
                              "transfer": {"size_downloaded": 500000, "speed_download": 102400, "speed_upload": 10240}
                            }
                          }
                        ]
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    headers,
                )

                "create" -> {
                    assertEquals("url", form["type"])
                    assertTrue(form["url"].orEmpty().contains("magnet:?xt=urn:btih:123"))
                    respond("""{"success": true, "data": {}}""", HttpStatusCode.OK, headers)
                }

                else -> respond("""{"success": true, "data": {}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = DownloadStationApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registryV2))

        val tasks = assertIs<DsmResult.Success<List<DownloadTask>>>(api.listTasks()).data
        assertEquals(1, tasks.size)
        assertEquals(0.5f, tasks.first().progressFraction)
        assertEquals("downloads", tasks.first().destination)

        assertIs<DsmResult.Success<Unit>>(api.createTask("magnet:?xt=urn:btih:123", "downloads"))
        assertIs<DsmResult.Success<Unit>>(api.pauseTask("dbid_1"))
        assertIs<DsmResult.Success<Unit>>(api.resumeTask("dbid_1"))
        assertIs<DsmResult.Success<Unit>>(api.deleteTask("dbid_1"))
        assertEquals(listOf("list", "create", "pause", "resume", "delete"), calls)
    }
}
