package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.FileEntry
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
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FileStationApiTest {

    private val registry = ApiRegistry(
        mapOf(
            "SYNO.FileStation.List" to ApiDescriptor("SYNO.FileStation.List", "entry.cgi", 1, 2),
            "SYNO.FileStation.CreateFolder" to ApiDescriptor("SYNO.FileStation.CreateFolder", "entry.cgi", 1, 2),
            "SYNO.FileStation.Rename" to ApiDescriptor("SYNO.FileStation.Rename", "entry.cgi", 1, 2),
            "SYNO.FileStation.Delete" to ApiDescriptor("SYNO.FileStation.Delete", "entry.cgi", 1, 2),
        ),
    )

    @Test
    fun listsSharesAndFolderWithDirectoriesFirst() = runTest {
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            when (form["method"]) {
                "list_share" -> respond(
                    """
                    {
                      "success": true,
                      "data": {
                        "shares": [
                          {"name": "docker", "path": "/docker", "isdir": true, "additional": {"description": "Container data"}},
                          {"name": "video", "path": "/video", "isdir": true}
                        ]
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    headers,
                )

                "list" -> {
                    assertEquals("/docker", form["folder_path"])
                    respond(
                        """
                        {
                          "success": true,
                          "data": {
                            "files": [
                              {"name": "compose.yaml", "path": "/docker/compose.yaml", "isdir": false, "additional": {"size": 2048, "time": {"mtime": 1733200000}, "owner": {"user": "admin"}}},
                              {"name": "nginx", "path": "/docker/nginx", "isdir": true}
                            ]
                          }
                        }
                        """.trimIndent(),
                        HttpStatusCode.OK,
                        headers,
                    )
                }

                else -> respond("""{"success": false, "error": {"code": 103}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = FileStationApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val shares = assertIs<DsmResult.Success<List<FileEntry>>>(api.listShares()).data
        assertEquals(2, shares.size)
        assertEquals("Container data", shares.first().description)

        val entries = assertIs<DsmResult.Success<List<FileEntry>>>(api.listFolder("/docker")).data
        assertEquals(2, entries.size)
        assertTrue(entries[0].isDirectory)
        assertEquals("nginx", entries[0].name)
        assertFalse(entries[1].isDirectory)
        assertEquals(2048L, entries[1].sizeBytes)
        assertEquals("admin", entries[1].owner)
    }

    @Test
    fun performsCreateFolderRenameAndDelete() = runTest {
        val recordedCalls = mutableListOf<Pair<String, String>>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            recordedCalls.add(form["api"].orEmpty() to form["method"].orEmpty())
            respond(
                """{"success": true, "data": {}}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val api = FileStationApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        assertIs<DsmResult.Success<Unit>>(api.createFolder("/docker", "redis"))
        assertIs<DsmResult.Success<Unit>>(api.rename("/docker/redis", "redis-data"))
        assertIs<DsmResult.Success<Unit>>(api.delete(listOf("/docker/redis-data")))

        assertEquals(
            listOf(
                "SYNO.FileStation.CreateFolder" to "create",
                "SYNO.FileStation.Rename" to "rename",
                "SYNO.FileStation.Delete" to "delete",
            ),
            recordedCalls,
        )
    }
}
