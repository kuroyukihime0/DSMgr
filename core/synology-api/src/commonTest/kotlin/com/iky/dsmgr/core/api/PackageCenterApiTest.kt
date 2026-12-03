package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.InstalledPackage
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

class PackageCenterApiTest {

    private val registry = ApiRegistry(
        mapOf(
            "SYNO.Core.Package" to ApiDescriptor("SYNO.Core.Package", "entry.cgi", 1, 2),
            "SYNO.Core.Package.Control" to ApiDescriptor("SYNO.Core.Package.Control", "entry.cgi", 1, 1),
        ),
    )

    @Test
    fun listsAndControlsInstalledPackages() = runTest {
        val actions = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            when (form["api"]) {
                "SYNO.Core.Package" -> respond(
                    """
                    {
                      "success": true,
                      "data": {
                        "packages": [
                          {"id": "DownloadStation", "name": "DownloadStation", "version": "3.9.5", "additional": {"status": "stop", "dname": "Download Station", "description": "BT & HTTP downloader"}},
                          {"id": "ContainerManager", "name": "ContainerManager", "version": "24.0.2", "additional": {"status": "running", "dname": "Container Manager", "description": "Docker runtime"}}
                        ]
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    headers,
                )

                "SYNO.Core.Package.Control" -> {
                    actions.add("${form["method"]}:${form["id"]}")
                    respond("""{"success": true, "data": {}}""", HttpStatusCode.OK, headers)
                }

                else -> respond("""{"success": false, "error": {"code": 102}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = PackageCenterApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val pkgs = assertIs<DsmResult.Success<List<InstalledPackage>>>(api.listInstalledPackages()).data
        assertEquals(2, pkgs.size)
        assertEquals("Container Manager", pkgs[0].name)
        assertTrue(pkgs[0].isRunning)
        assertEquals("Download Station", pkgs[1].name)
        assertFalse(pkgs[1].isRunning)

        assertIs<DsmResult.Success<Unit>>(api.startPackage("DownloadStation"))
        assertIs<DsmResult.Success<Unit>>(api.stopPackage("ContainerManager"))
        assertEquals(listOf("start:DownloadStation", "stop:ContainerManager"), actions)
    }
}
