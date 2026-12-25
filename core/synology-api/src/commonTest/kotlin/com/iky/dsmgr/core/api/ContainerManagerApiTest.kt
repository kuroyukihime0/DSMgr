package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.CreateContainerRequest
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerEnvVariable
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerPortBinding
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DockerVolumeBinding
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.network.DsmJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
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
            "SYNO.Docker.Image" to ApiDescriptor("SYNO.Docker.Image", "entry.cgi", 1, 1),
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
    fun quotesProjectIdAsJsonStringToPreventDsmError2104OnDigitPrefixedUuid() = runTest {
        val digitUuid = "17ec52bc-3a67-4f3a-a281-2948e9cf12ef"
        val seenIds = mutableListOf<Pair<String, String>>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val method = form["method"].orEmpty()
            val rawId = form["id"].orEmpty()
            seenIds += method to rawId
            // Simulate real DSM SYNO.Docker.Project rejecting unquoted digit-prefixed UUID with code 2104
            if (!rawId.startsWith("\"") || !rawId.endsWith("\"")) {
                return@MockEngine respond(
                    """{"success": false, "error": {"code": 2104}}""",
                    HttpStatusCode.OK,
                    headers,
                )
            }
            when (method) {
                "get" -> respond(
                    """{"success": true, "data": {"$digitUuid": {"name": "emby-latest", "status": "RUNNING", "content": "services:\n  emby:\n    image: emby/embyserver:latest"}}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                "clean_stream" -> respond("""{"success": false, "error": {"code": 103}}""", HttpStatusCode.OK, headers)
                else -> respond("""{"success": true, "data": {}}""", HttpStatusCode.OK, headers)
            }
        }

        val api = ContainerManagerApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        // Leading/trailing whitespace must be trimmed both in request encoding AND response rootObj[trimmedId] lookup
        val proj = assertIs<DsmResult.Success<DockerProject>>(api.getProject("  $digitUuid  ")).data
        assertEquals(digitUuid, proj.id)
        assertEquals("emby-latest", proj.name)
        assertTrue(proj.content.contains("emby/embyserver:latest"))
        assertIs<DsmResult.Success<Unit>>(api.updateProject(" $digitUuid ", "services: {}"))
        assertIs<DsmResult.Success<Unit>>(api.cleanProject(" $digitUuid "))

        // Blank IDs must fail locally before sending HTTP requests
        assertIs<DsmResult.Failure>(api.getProject("   "))
        assertIs<DsmResult.Failure>(api.updateProject("", "services: {}"))
        assertIs<DsmResult.Failure>(api.startProject(" "))

        val expectedQuoted = "\"$digitUuid\""
        assertEquals(
            listOf(
                "get" to expectedQuoted,
                "update" to expectedQuoted,
                "clean_stream" to expectedQuoted,
                "clean" to expectedQuoted,
            ),
            seenIds,
        )
    }

    @Test
    fun listProjectsFiltersNonProjectMetadataAndSupportsNestedProjectsMap() = runTest {
        var mode = 0
        val engine = MockEngine {
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val body = if (mode == 0) {
                """
                {
                  "success": true,
                  "data": {
                    "meta": {"total": 1, "offset": 0},
                    "17ec52bc-3a67-4f3a-a281-2948e9cf12ef": {
                      "id": "17ec52bc-3a67-4f3a-a281-2948e9cf12ef",
                      "name": "emby-latest",
                      "status": "RUNNING"
                    }
                  }
                }
                """.trimIndent()
            } else {
                """
                {
                  "success": true,
                  "data": {
                    "projects": {
                      "a592e71d-0000-0000-0000-000000000001": {
                        "name": "redis-stack",
                        "status": "STOPPED"
                      }
                    }
                  }
                }
                """.trimIndent()
            }
            respond(body, HttpStatusCode.OK, headers)
        }

        val api = ContainerManagerApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))
        val first = assertIs<DsmResult.Success<List<DockerProject>>>(api.listProjects()).data
        assertEquals(1, first.size)
        assertEquals("emby-latest", first.single().name)

        mode = 1
        val second = assertIs<DsmResult.Success<List<DockerProject>>>(api.listProjects()).data
        assertEquals(1, second.size)
        assertEquals("a592e71d-0000-0000-0000-000000000001", second.single().id)
        assertEquals("redis-stack", second.single().name)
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

    @Test
    fun createContainerBuildsSynologyProfileAndValidatesInputs() = runTest {
        val capturedForms = mutableListOf<Map<String, String>>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            capturedForms += mapOf(
                "api" to form["api"].orEmpty(),
                "method" to form["method"].orEmpty(),
                "profile" to form["profile"].orEmpty(),
                "is_run_instantly" to form["is_run_instantly"].orEmpty(),
            )
            respond("""{"success":true,"data":{}}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }

        val api = ContainerManagerApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        val bridgeReq = CreateContainerRequest(
            name = "my-redis",
            image = "redis",
            networkMode = "bridge",
            ports = listOf(DockerPortBinding(hostPort = 6379, containerPort = 6379, protocol = "tcp")),
            volumes = listOf(DockerVolumeBinding(hostPath = "/docker/redis/data/", mountPoint = "/data", mode = "rw")),
            envVars = listOf(DockerEnvVariable("TZ", "Asia/Shanghai")),
            enableRestartPolicy = true,
            isPrivileged = false,
            memoryLimitBytes = 512L * 1024L * 1024L,
            command = "redis-server --appendonly yes",
            startImmediately = true,
        )
        assertIs<DsmResult.Success<Unit>>(api.createContainer(bridgeReq))
        assertEquals(1, capturedForms.size)
        val form1 = capturedForms[0]
        assertEquals("SYNO.Docker.Container", form1["api"])
        assertEquals("create", form1["method"])
        assertEquals("true", form1["is_run_instantly"])
        val p1 = DsmJson.parseToJsonElement(form1["profile"]!!).jsonObject
        assertEquals("my-redis", p1["name"]?.jsonPrimitive?.content)
        assertEquals("redis:latest", p1["image"]?.jsonPrimitive?.content)
        assertEquals(false, p1["use_host_network"]?.jsonPrimitive?.boolean)
        assertEquals("bridge", p1["network_mode"]?.jsonPrimitive?.content)
        assertEquals(512L * 1024L * 1024L, p1["memory_limit"]?.jsonPrimitive?.long)
        assertEquals(6379, p1["port_bindings"]?.jsonArray?.get(0)?.jsonObject?.get("host_port")?.jsonPrimitive?.int)
        assertEquals("/docker/redis/data", p1["volume_bindings"]?.jsonArray?.get(0)?.jsonObject?.get("host_volume_file")?.jsonPrimitive?.content)
        assertEquals("TZ", p1["env_variables"]?.jsonArray?.get(0)?.jsonObject?.get("key")?.jsonPrimitive?.content)

        // Host network clears port_bindings and sets use_host_network = true
        val hostReq = CreateContainerRequest(
            name = "host-app",
            image = "ghcr.io/org/app:v2",
            networkMode = "host",
            ports = listOf(DockerPortBinding(hostPort = 8080, containerPort = 80)),
            startImmediately = false,
        )
        assertIs<DsmResult.Success<Unit>>(api.createContainer(hostReq))
        val p2 = DsmJson.parseToJsonElement(capturedForms[1]["profile"]!!).jsonObject
        assertEquals("false", capturedForms[1]["is_run_instantly"])
        assertEquals("ghcr.io/org/app:v2", p2["image"]?.jsonPrimitive?.content)
        assertEquals(true, p2["use_host_network"]?.jsonPrimitive?.boolean)
        assertEquals(0, (p2["port_bindings"] as JsonArray).size)
        assertEquals("host", (p2["network"] as JsonArray)[0].jsonObject["driver"]?.jsonPrimitive?.content)

        // Private registry with port without tag appends :latest; digest-pinned & network=none preserved
        val localRegReq = CreateContainerRequest(
            name = "local-app",
            image = "localhost:5000/team/app",
            networkMode = "none",
            startImmediately = false,
        )
        assertIs<DsmResult.Success<Unit>>(api.createContainer(localRegReq))
        val p3 = DsmJson.parseToJsonElement(capturedForms[2]["profile"]!!).jsonObject
        assertEquals("localhost:5000/team/app:latest", p3["image"]?.jsonPrimitive?.content)
        assertEquals("none", p3["network_mode"]?.jsonPrimitive?.content)
        assertEquals("null", (p3["network"] as JsonArray)[0].jsonObject["driver"]?.jsonPrimitive?.content)

        val validDigest = "sha256:" + "a".repeat(64)
        val digestReq = CreateContainerRequest(
            name = "digest-app",
            image = "ghcr.io/org/app@$validDigest",
        )
        assertIs<DsmResult.Success<Unit>>(api.createContainer(digestReq))
        val p4 = DsmJson.parseToJsonElement(capturedForms[3]["profile"]!!).jsonObject
        assertEquals("ghcr.io/org/app@$validDigest", p4["image"]?.jsonPrimitive?.content)

        // Invalid requests fail locally without sending HTTP requests
        val beforeInvalid = capturedForms.size
        assertIs<DsmResult.Failure>(api.createContainer(bridgeReq.copy(name = "dsmgr-host-shell")))
        assertIs<DsmResult.Failure>(api.createContainer(bridgeReq.copy(name = "-bad-name")))
        assertIs<DsmResult.Failure>(api.createContainer(bridgeReq.copy(image = "nginx:")))
        assertIs<DsmResult.Failure>(api.createContainer(bridgeReq.copy(image = "nginx@")))
        assertIs<DsmResult.Failure>(api.createContainer(bridgeReq.copy(image = ":latest")))
        assertIs<DsmResult.Failure>(api.createContainer(bridgeReq.copy(image = "ghcr.io/a/b@invalid")))
        assertIs<DsmResult.Failure>(api.createContainer(bridgeReq.copy(ports = listOf(DockerPortBinding(80, 0)))))
        assertIs<DsmResult.Failure>(api.createContainer(bridgeReq.copy(volumes = listOf(DockerVolumeBinding("relative/path", "/data")))))
        assertIs<DsmResult.Failure>(api.createContainer(bridgeReq.copy(volumes = listOf(DockerVolumeBinding("/docker/../etc", "/data")))))
        assertIs<DsmResult.Failure>(api.createContainer(bridgeReq.copy(volumes = listOf(DockerVolumeBinding("/docker/a\tb", "/data")))))
        assertIs<DsmResult.Failure>(api.createContainer(bridgeReq.copy(volumes = listOf(DockerVolumeBinding("/docker/app", "/")))))
        assertIs<DsmResult.Failure>(api.createContainer(bridgeReq.copy(volumes = listOf(DockerVolumeBinding("/docker/app", "/data/../etc")))))
        assertIs<DsmResult.Failure>(api.createContainer(bridgeReq.copy(envVars = listOf(DockerEnvVariable("BAD=KEY", "1")))))
        assertEquals(beforeInvalid, capturedForms.size)
    }

    @Test
    fun pullImageStartSplitsThirdPartyRegistryAndStripsDockerHubPrefix() = runTest {
        val captured = mutableListOf<Triple<String?, String, String>>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            assertEquals("SYNO.Docker.Image", form["api"])
            assertEquals("pull_start", form["method"])
            captured += Triple(form["registry"], form["repository"].orEmpty(), form["tag"].orEmpty())
            respond(
                """{"success": true, "data": {"task_id": "t-${captured.size}"}}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val api = ContainerManagerApi(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry))

        assertIs<DsmResult.Success<String>>(api.pullImageStart("ghcr.io/iky002/ambra", "latest"))
        assertIs<DsmResult.Success<String>>(api.pullImageStart("https://GHCR.IO/Iky002/Ambra:Latest-Dev", ""))
        assertIs<DsmResult.Success<String>>(api.pullImageStart("http://192.168.1.10:5000/app", ""))
        assertIs<DsmResult.Success<String>>(api.pullImageStart("lscr.io/linuxserver/jellyfin", "stable"))
        assertIs<DsmResult.Success<String>>(api.pullImageStart("localhost:5000/team/app:v2", "v2"))
        assertIs<DsmResult.Success<String>>(api.pullImageStart("registry.example.com:5000/ns/sub/app:1.0", ""))
        assertIs<DsmResult.Success<String>>(api.pullImageStart("docker.io/dpanel/dpanel", "lite"))
        assertIs<DsmResult.Success<String>>(api.pullImageStart("docker.io/library/nginx", "1.27-alpine"))
        assertIs<DsmResult.Success<String>>(api.pullImageStart("index.docker.io/nginx", "latest"))
        assertIs<DsmResult.Success<String>>(api.pullImageStart("nginx", "1.27-alpine"))

        // Invalid / unsafe / unsupported references must fail locally without HTTP calls
        val validCount = captured.size
        val validDigest = "sha256:" + "a".repeat(64)
        val invalidCases = listOf(
            "   " to "latest",
            "<none>" to "latest",
            "nginx" to "<none>",
            "ghcr.io/" to "latest",
            "ghcr.io/iky002/ambra/" to "latest",
            "ghcr.io//iky002/ambra" to "latest",
            "/nginx" to "latest",
            "https://" to "latest",
            "ftp://ghcr.io/iky002/ambra" to "latest",
            "ghcr.io/iky002/ambra@$validDigest" to "",
            "ghcr.io/iky002/ambra:v1@$validDigest" to "",
            "ghcr.io/iky002/ambra:v1" to "v2",
            "ghcr.io/iky002/ambra:" to "",
            "nginx:" to "latest",
            "nginx:v1:v2" to "",
            "nginx:v1/foo" to "",
            ":5000/app" to "latest",
            "registry.local:/app" to "latest",
            "192.168.1.10:abc/app" to "latest",
            "192.168.1.10:70000/app" to "latest",
            "docker.io/library/" to "latest",
            "ghcr.io/iky002/am bra" to "latest",
            "nginx\n" to "latest",
            "nginx" to "v1/bad",
        )
        invalidCases.forEach { (repo, tag) ->
            assertIs<DsmResult.Failure>(
                api.pullImageStart(repo, tag),
                "Expected failure for repo='$repo', tag='$tag'",
            )
        }
        assertEquals(validCount, captured.size)

        assertEquals(
            listOf(
                Triple("ghcr.io", "iky002/ambra", "latest"),
                Triple("ghcr.io", "iky002/ambra", "Latest-Dev"),
                Triple("192.168.1.10:5000", "app", "latest"),
                Triple("lscr.io", "linuxserver/jellyfin", "stable"),
                Triple("localhost:5000", "team/app", "v2"),
                Triple("registry.example.com:5000", "ns/sub/app", "1.0"),
                Triple(null, "dpanel/dpanel", "lite"),
                Triple(null, "nginx", "1.27-alpine"),
                Triple(null, "nginx", "latest"),
                Triple(null, "nginx", "1.27-alpine"),
            ),
            captured,
        )
    }
}
