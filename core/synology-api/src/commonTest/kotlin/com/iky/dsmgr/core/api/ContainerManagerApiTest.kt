package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DsmError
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
                "start_stream" -> respond("""{"success": true, "data": {}}""", HttpStatusCode.OK, headers)
                "clean_stream" -> respond("""{"success": false, "error": {"code": 103}}""", HttpStatusCode.OK, headers)
                "clean" -> respond("""{"success": true, "data": {}}""", HttpStatusCode.OK, headers)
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
        assertIs<DsmResult.Success<Unit>>(api.cleanProject("11223344-aaaa-bbbb-cccc-ddddeeeeffff"))
        assertEquals(listOf("list", "start_stream", "clean_stream", "clean"), methods)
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

    @Test
    fun decodeStreamUnitDetectsNdjsonErrorsAndPlainComposeOutput() {
        val api = ContainerManagerApi(
            SynologyApiClient("https://nas.local:5001", HttpClient(MockEngine { error("unused") }), registry),
        )

        // NDJSON envelope with non-zero exit_code must fail
        val ndjsonErr = """
            {"success":true,"data":{"stream":"Stopping dpanel...\n"}}
            {"success":true,"data":{"exit_code":1}}
        """.trimIndent()
        assertIs<DsmResult.Failure>(api.decodeStreamUnit("SYNO.Docker.Project", ndjsonErr))

        // Multi-line NDJSON without `success` key must succeed without throwing SerializationException
        val ndjsonPlainOk = """
            {"stream":"Container dpanel Stopping\n"}
            {"stream":"Container dpanel Removed\n"}
        """.trimIndent()
        assertIs<DsmResult.Success<Unit>>(api.decodeStreamUnit("SYNO.Docker.Project", ndjsonPlainOk))

        // Multi-line NDJSON without `success` key reporting error must fail
        val ndjsonPlainFail = """
            {"stream":"Pulling...\n"}
            {"exit_code":1,"error":"port already allocated"}
        """.trimIndent()
        assertIs<DsmResult.Failure>(api.decodeStreamUnit("SYNO.Docker.Project", ndjsonPlainFail))

        // False/zero error primitives must NOT cause false-positive failures
        assertIs<DsmResult.Success<Unit>>(
            api.decodeStreamUnit("SYNO.Docker.Project", """{"success":true,"data":{"error":false,"err_msg":0}}"""),
        )
        // Non-empty JsonObject error without `success` key must fail
        assertIs<DsmResult.Failure>(
            api.decodeStreamUnit("SYNO.Docker.Project", """{"error":{"code":500,"message":"daemon failed"}}"""),
        )

        // Plain compose text with Exit Code: 0 succeeds (even if earlier log mentioned daemon error);
        // non-zero & negative Exit Code fails
        assertIs<DsmResult.Success<Unit>>(
            api.decodeStreamUnit("SYNO.Docker.Project", "Error response from daemon: transient\nContainer dpanel Started\nExit Code: 0"),
        )
        assertIs<DsmResult.Failure>(
            api.decodeStreamUnit("SYNO.Docker.Project", "Error response from daemon: conflict\nExit Code: 1"),
        )
        assertIs<DsmResult.Failure>(
            api.decodeStreamUnit("SYNO.Docker.Project", "Container failed\nExit Code: -1"),
        )

        // SSE `data:` prefix with error envelope maps cleanly to ApiUnsupported (103)
        val sseErr = """data: {"success":false,"error":{"code":103}}"""
        val sseRes = assertIs<DsmResult.Failure>(api.decodeStreamUnit("SYNO.Docker.Project", sseErr))
        assertIs<DsmError.ApiUnsupported>(sseRes.error)

        // Pretty-printed single JSON error envelope with error keywords preserves mapped ApiUnsupported (103)
        val prettyErr = """
            {
              "success": false,
              "error": {
                "code": 103,
                "message": "Error response from daemon: Exit Code: 1"
              }
            }
        """.trimIndent()
        val prettyRes = assertIs<DsmResult.Failure>(api.decodeStreamUnit("SYNO.Docker.Project", prettyErr))
        assertIs<DsmError.ApiUnsupported>(prettyRes.error)
    }

    @Test
    fun streamActionDoesNotFallbackOnNonUnsupportedFailureAndGetProjectMatchesRunningStatus() = runTest {
        val methods = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val method = form["method"].orEmpty()
            methods.add(method)
            when (method) {
                "build_stream" -> respond("Error response from daemon: port busy\nExit Code: 1", HttpStatusCode.OK, headers)
                "get" -> respond(
                    """{"success":true,"data":{"id":"p1","name":"stack","status":"PARTIAL","content":"services:\n  web:\n    image: nginx:latest"}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                else -> error("Should NOT fall back to non-stream method $method")
            }
        }

        val api = ContainerManagerApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        assertIs<DsmResult.Failure>(api.buildProject("p1"))
        val proj = assertIs<DsmResult.Success<DockerProject>>(api.getProject("p1")).data
        assertTrue(proj.isRunning)
        assertEquals(listOf("build_stream", "get"), methods)
    }

    @Test
    fun recreateContainerFromProfileRefusesComposeManagedContainerWithoutMutating() = runTest {
        val methods = mutableListOf<String>()
        var payloadMode = 0
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val method = form["method"].orEmpty()
            methods.add(method)
            when (method) {
                "get" -> {
                    val body = when (payloadMode) {
                        // Empty details.Config.Labels must NOT short-circuit before checking profile.labels
                        0 -> """
                            {
                              "success": true,
                              "data": {
                                "profile": {
                                  "name": "dpanel-web-1",
                                  "image": "dpanel/dpanel:lite",
                                  "labels": {
                                    "com.docker.compose.project": "dpanel-8860"
                                  }
                                },
                                "details": {
                                  "Config": {
                                    "Labels": {}
                                  }
                                }
                              }
                            }
                        """.trimIndent()
                        else -> """
                            {
                              "success": true,
                              "data": {
                                "project_name": "dpanel-8860",
                                "profile": {
                                  "name": "dpanel-web-2",
                                  "image": "dpanel/dpanel:lite"
                                }
                              }
                            }
                        """.trimIndent()
                    }
                    respond(body, HttpStatusCode.OK, headers)
                }
                else -> error("Unexpected mutating call $method for Compose-managed container")
            }
        }

        val api = ContainerManagerApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        assertIs<DsmResult.Failure>(api.recreateContainerFromProfile("dpanel-web-1", wasRunning = true))
        payloadMode = 1
        assertIs<DsmResult.Failure>(api.recreateContainerFromProfile("dpanel-web-2", wasRunning = true))
        assertEquals(listOf("get", "get"), methods)
    }
}
