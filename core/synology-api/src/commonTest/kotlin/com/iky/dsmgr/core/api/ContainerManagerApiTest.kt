package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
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
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ContainerManagerApiTest {

    private val registry = ApiRegistry(
        mapOf(
            "SYNO.Docker.Container" to ApiDescriptor("SYNO.Docker.Container", "entry.cgi", 1, 1),
            "SYNO.Docker.Container.Log" to ApiDescriptor("SYNO.Docker.Container.Log", "entry.cgi", 1, 1),
            "SYNO.Docker.Project" to ApiDescriptor("SYNO.Docker.Project", "entry.cgi", 1, 1),
        ),
    )

    @Test
    fun listsContainersActionsAndLogs() = runTest {
        val actions = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            when (form["api"]) {
                "SYNO.Docker.Container" -> {
                    val method = form["method"].orEmpty()
                    if (method == "list") {
                        respond(
                            """
                            {
                              "success": true,
                              "data": {
                                "containers": [
                                  {"name": "/redis", "image": "redis:7-alpine", "status": "stopped", "cpu_usage": 0.0, "memory_usage": 0},
                                  {"name": "/nginx", "image": "nginx:latest", "status": "running", "cpu_usage": 1.5, "memory_usage": 33554432}
                                ]
                              }
                            }
                            """.trimIndent(),
                            HttpStatusCode.OK,
                            headers,
                        )
                    } else {
                        actions.add("$method:${form["name"]}")
                        respond("""{"success": true, "data": {}}""", HttpStatusCode.OK, headers)
                    }
                }

                "SYNO.Docker.Container.Log" -> respond(
                    """
                    {
                      "success": true,
                      "data": {
                        "logs": [
                          {"created": "2026-12-03 14:00:00", "stream": "stdout", "text": "nginx started"}
                        ]
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    headers,
                )

                else -> respond("""{"success": false, "error": {"code": 102}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = ContainerManagerApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val list = assertIs<DsmResult.Success<List<DockerContainer>>>(api.listContainers()).data
        assertEquals(2, list.size)
        assertEquals("nginx", list[0].name)
        assertTrue(list[0].isRunning)
        assertEquals("redis", list[1].name)
        assertFalse(list[1].isRunning)

        assertIs<DsmResult.Success<Unit>>(api.startContainer("redis"))
        assertIs<DsmResult.Success<Unit>>(api.restartContainer("nginx"))
        assertIs<DsmResult.Success<Unit>>(api.stopContainer("nginx"))
        assertEquals(listOf("start:redis", "restart:nginx", "stop:nginx"), actions)

        val logs = assertIs<DsmResult.Success<List<DockerLogEntry>>>(api.fetchLogs("nginx")).data
        assertEquals(1, logs.size)
        assertEquals("nginx started", logs.first().message)
    }

    @Test
    fun parsesDsm7UuidKeyedComposeProjectsAndFallsBackToStreamActions() = runTest {
        val methods = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val method = form["method"].orEmpty()
            methods.add(method)
            when (method) {
                "list" -> respond(
                    """
                    {
                      "success": true,
                      "data": {
                        "bddfea05-8010-4dd9-a1c8-8d93867040b8": {
                          "id": "bddfea05-8010-4dd9-a1c8-8d93867040b8",
                          "name": "forgejo",
                          "path": "/volume1/docker/forgejo",
                          "status": "running"
                        },
                        "11223344-aaaa-bbbb-cccc-ddddeeeeffff": {
                          "name": "immich",
                          "path": "/volume1/docker/immich",
                          "status": "stopped"
                        }
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    headers,
                )
                "start" -> respond("""{"success": false, "error": {"code": 103}}""", HttpStatusCode.OK, headers)
                "start_stream" -> respond("""{"success": true, "data": {}}""", HttpStatusCode.OK, headers)
                else -> respond("""{"success": false, "error": {"code": 103}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = ContainerManagerApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        val projects = assertIs<DsmResult.Success<List<DockerProject>>>(api.listProjects()).data
        assertEquals(2, projects.size)
        assertEquals("forgejo", projects[0].name)
        assertTrue(projects[0].isRunning)
        assertEquals("11223344-aaaa-bbbb-cccc-ddddeeeeffff", projects[1].id)
        assertEquals("immich", projects[1].name)

        assertIs<DsmResult.Success<Unit>>(api.startProject("11223344-aaaa-bbbb-cccc-ddddeeeeffff"))
        assertEquals(listOf("list", "start", "start_stream"), methods)
    }

    @Test
    fun fetchLogsUsesGetAndFallsBackToContainerGetLog() = runTest {
        val calls = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val api = form["api"].orEmpty()
            val method = form["method"].orEmpty()
            calls.add("$api:$method")
            when {
                api == "SYNO.Docker.Container.Log" && method == "get" -> respond(
                    """{"success": false, "error": {"code": 103}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                api == "SYNO.Docker.Container" && method == "get_log" -> respond(
                    """{"success": true, "data": {"logs": [{"date": "2026-12-04 10:00:00", "stream": "stdout", "text": "container ready"}]}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                else -> respond("""{"success": false, "error": {"code": 102}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = ContainerManagerApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        val logs = assertIs<DsmResult.Success<List<DockerLogEntry>>>(api.fetchLogs("nginx")).data
        assertEquals(1, logs.size)
        assertEquals("container ready", logs.first().message)
        assertEquals(listOf("SYNO.Docker.Container.Log:get", "SYNO.Docker.Container:get_log"), calls)
    }

    @Test
    fun parsesCpuAndMemoryFromDirectFieldsAndResourceFallback() = runTest {
        val regWithResource = ApiRegistry(
            mapOf(
                "SYNO.Docker.Container" to ApiDescriptor("SYNO.Docker.Container", "entry.cgi", 1, 1),
                "SYNO.Docker.Container.Resource" to ApiDescriptor("SYNO.Docker.Container.Resource", "entry.cgi", 1, 1),
            ),
        )
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            when (form["api"]) {
                "SYNO.Docker.Container" -> respond(
                    """{"success": true, "data": {"containers": [
                        {"id": "c1", "name": "/plex", "image": "plexinc/pms", "status": "Up 2 days", "cpu": 3.4, "memory": 536870912, "memoryPercent": 6.2},
                        {"id": "c2", "name": "jellyfin", "image": "jellyfin/jellyfin", "status": "running", "cpu": 0, "memory": 0}
                    ]}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                "SYNO.Docker.Container.Resource" -> respond(
                    """{"success": true, "data": {"containers": [
                        {"name": "jellyfin", "cpu": {"usage": 12.6}, "memory": {"usage": 1073741824, "percentage": 12.5}}
                    ]}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                else -> respond("""{"success": false, "error": {"code": 102}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = ContainerManagerApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), regWithResource))
        val containers = assertIs<DsmResult.Success<List<DockerContainer>>>(api.listContainers()).data
        assertEquals(2, containers.size)
        val jellyfin = containers.first { it.name == "jellyfin" }
        val plex = containers.first { it.name == "plex" }
        assertEquals(3.4, plex.cpuPercent)
        assertEquals(536870912L, plex.memoryBytes)
        assertEquals(6.2, plex.memoryPercent)
        assertEquals(12.6, jellyfin.cpuPercent)
        assertEquals(1073741824L, jellyfin.memoryBytes)
        assertEquals(12.5, jellyfin.memoryPercent)
    }
}
