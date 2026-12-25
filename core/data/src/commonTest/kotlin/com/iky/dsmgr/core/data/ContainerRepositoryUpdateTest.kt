package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.ApiRegistry
import com.iky.dsmgr.core.api.SynologyApiClient
import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.AuthSession
import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.LoginRequest
import com.iky.dsmgr.core.model.NasProfile
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ContainerRepositoryUpdateTest {

    private val registry = ApiRegistry(
        mapOf(
            "SYNO.Docker.Image" to ApiDescriptor("SYNO.Docker.Image", "entry.cgi", 1, 1),
            "SYNO.Docker.Project" to ApiDescriptor("SYNO.Docker.Project", "entry.cgi", 1, 1),
            "SYNO.Docker.Container" to ApiDescriptor("SYNO.Docker.Container", "entry.cgi", 1, 1),
        ),
    )

    private fun fakeAuth(client: SynologyApiClient): AuthRepository = object : AuthRepository {
        override val activeSession: StateFlow<AuthSession?> = MutableStateFlow(null)
        override val savedProfiles: StateFlow<List<NasProfile>> = MutableStateFlow(emptyList())
        override val sessionExpiredMessage: StateFlow<String?> = MutableStateFlow(null)
        override val activeClient: SynologyApiClient = client
        override suspend fun login(request: LoginRequest): DsmResult<AuthSession> =
            DsmResult.Failure(DsmError.Network("unused"))
        override suspend fun loginWithSavedProfile(profileId: String, otpCode: String?): DsmResult<AuthSession> =
            DsmResult.Failure(DsmError.Network("unused"))
        override fun deleteSavedProfile(profileId: String) = Unit
        override suspend fun handleSessionExpired(message: String) = Unit
        override fun clearSessionExpiredMessage() = Unit
        override suspend fun logout() = Unit
    }

    @Test
    fun nativeUpgradeFastPathWorksForComposeProjectsAndDoesNotTriggerDeferredRebuild() = runTest {
        val calls = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val method = form["method"].orEmpty()
            calls.add("${form["api"]}:$method")
            when (method) {
                "upgrade_start" -> respond("""{"success":true,"data":{"task_id":"up-1"}}""", HttpStatusCode.OK, headers)
                "upgrade_status" -> respond(
                    """{"success":true,"data":{"finished":true,"state":"finished","current":2,"total":2}}""",
                    HttpStatusCode.OK,
                    headers,
                )
                else -> error("Unexpected call $method")
            }
        }

        val repo = DefaultContainerRepository(
            authRepository = fakeAuth(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry)),
            clockProvider = { 1_000L },
        )
        val deferred = mutableListOf<DockerProject>()
        val res = repo.updateImageAndRestart(
            image = DockerImage(id = "sha256:aaa", repository = "dpanel/dpanel", tags = listOf("lite"), dsmUpgradable = true),
            tag = "lite",
            affectedProjects = listOf(DockerProject(id = "p1", name = "dpanel-8860", status = "RUNNING", isRunning = true)),
            affectedContainers = emptyList(),
            onProjectsNeedRebuild = { deferred.addAll(it) },
        )
        assertIs<DsmResult.Success<Unit>>(res)
        assertTrue(deferred.isEmpty())
        assertEquals(
            listOf("SYNO.Docker.Image:upgrade_start", "SYNO.Docker.Image:upgrade_status"),
            calls,
        )
    }

    @Test
    fun nativeUpgradeEmptyTaskIdDoesNotFallThroughToCompetingPull() = runTest {
        val calls = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val method = form["method"].orEmpty()
            calls.add(method)
            when (method) {
                "upgrade_start" -> respond("""{"success":true,"data":{"task_id":""}}""", HttpStatusCode.OK, headers)
                else -> error("Must not fall through to $method")
            }
        }

        val repo = DefaultContainerRepository(
            authRepository = fakeAuth(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry)),
            clockProvider = { 1_000L },
        )
        val res = repo.updateImageAndRestart(
            image = DockerImage(id = "sha256:aaa", repository = "dpanel/dpanel", tags = listOf("lite"), dsmUpgradable = true),
            tag = "lite",
            affectedProjects = listOf(DockerProject(id = "p1", name = "dpanel-8860", status = "RUNNING", isRunning = true)),
            affectedContainers = emptyList(),
        )
        assertIs<DsmResult.Failure>(res)
        assertEquals(listOf("upgrade_start"), calls)
    }

    @Test
    fun nativeUpgradeApiUnsupportedFallsBackToPullAndRegistersDeferredProject() = runTest {
        val calls = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val method = form["method"].orEmpty()
            calls.add(method)
            when (method) {
                "upgrade_start" -> respond("""{"success":false,"error":{"code":103}}""", HttpStatusCode.OK, headers)
                "pull_start" -> respond("""{"success":true,"data":{"task_id":"pull-1"}}""", HttpStatusCode.OK, headers)
                "pull_status" -> respond("""{"success":true,"data":{"finished":true}}""", HttpStatusCode.OK, headers)
                else -> error("Unexpected inline call $method when onProjectsNeedRebuild is set")
            }
        }

        val repo = DefaultContainerRepository(
            authRepository = fakeAuth(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry)),
            clockProvider = { 1_000L },
        )
        val deferred = mutableListOf<DockerProject>()
        val runningProj = DockerProject(id = "p1", name = "stack", status = "RUNNING", isRunning = true)
        val stoppedProj = DockerProject(id = "p2", name = "stopped-stack", status = "STOPPED", isRunning = false)
        val res = repo.updateImageAndRestart(
            image = DockerImage(id = "sha256:aaa", repository = "nginx", tags = listOf("latest"), dsmUpgradable = true),
            tag = "latest",
            affectedProjects = listOf(runningProj, stoppedProj),
            affectedContainers = emptyList(),
            onProjectsNeedRebuild = { deferred.addAll(it) },
        )
        assertIs<DsmResult.Success<Unit>>(res)
        assertEquals(listOf(runningProj), deferred)
        assertEquals(listOf("upgrade_start", "pull_start", "pull_status"), calls)
    }

    @Test
    fun nonNativeImagePullsAndRunsCleanStreamThenBuildStreamForRunningProjectsOnly() = runTest {
        val calls = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val method = form["method"].orEmpty()
            calls.add("${form["api"]}:$method:${form["id"].orEmpty()}")
            when (method) {
                "pull_start" -> {
                    assertEquals("ghcr.io", form["registry"])
                    assertEquals("iky002/ambra", form["repository"])
                    assertEquals("latest", form["tag"])
                    respond("""{"success":true,"data":{"task_id":"pull-2"}}""", HttpStatusCode.OK, headers)
                }
                "pull_status" -> respond("""{"success":true,"data":{"finished":true}}""", HttpStatusCode.OK, headers)
                "clean_stream", "build_stream" -> respond("Exit Code: 0", HttpStatusCode.OK, headers)
                else -> error("Unexpected call $method")
            }
        }

        val repo = DefaultContainerRepository(
            authRepository = fakeAuth(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry)),
            clockProvider = { 1_000L },
        )
        val res = repo.updateImageAndRestart(
            image = DockerImage(id = "sha256:aaa", repository = "ghcr.io/iky002/ambra", tags = listOf("latest"), dsmUpgradable = false),
            tag = "latest",
            affectedProjects = listOf(
                DockerProject(id = "p-run", name = "ambra", status = "RUNNING", isRunning = true),
                DockerProject(id = "p-stop", name = "ambra-old", status = "STOPPED", isRunning = false),
            ),
            affectedContainers = emptyList(),
        )
        assertIs<DsmResult.Success<Unit>>(res)
        assertEquals(
            listOf(
                "SYNO.Docker.Image:pull_start:",
                "SYNO.Docker.Image:pull_status:",
                "SYNO.Docker.Project:clean_stream:\"p-run\"",
                "SYNO.Docker.Project:build_stream:\"p-run\"",
            ),
            calls,
        )
    }

    @Test
    fun rebuildProjectCleanlyReturnsActionableErrorIfBuildFailsAfterClean() = runTest {
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            when (form["method"].orEmpty()) {
                "clean_stream" -> respond("Exit Code: 0", HttpStatusCode.OK, headers)
                "build_stream" -> respond("Error response from daemon: port busy\nExit Code: 1", HttpStatusCode.OK, headers)
                else -> error("Unexpected call ${form["method"]}")
            }
        }

        val repo = DefaultContainerRepository(
            authRepository = fakeAuth(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry)),
            clockProvider = { 1_000L },
        )
        val res = assertIs<DsmResult.Failure>(repo.rebuildProjectCleanly("p1", "dpanel-8860"))
        val err = assertIs<DsmError.ServerError>(res.error)
        val msg = err.rawMessage.orEmpty()
        assertTrue(msg.contains("dpanel-8860"))
        assertTrue(msg.contains("cleaned", ignoreCase = true))
    }

    @Test
    fun pullImageAndWaitPollsUntilFinishedAndRejectsBlankTaskId() = runTest {
        val calls = mutableListOf<String>()
        var statusPollCount = 0
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val method = form["method"].orEmpty()
            calls += "$method:${form["registry"].orEmpty()}:${form["repository"].orEmpty()}:${form["tag"].orEmpty()}:${form["task_id"].orEmpty()}"
            when (method) {
                "pull_start" -> {
                    val repo = form["repository"].orEmpty()
                    if (repo == "broken/empty") {
                        respond("""{"success":true,"data":{"task_id":""}}""", HttpStatusCode.OK, headers)
                    } else {
                        respond("""{"success":true,"data":{"task_id":"pull-99"}}""", HttpStatusCode.OK, headers)
                    }
                }
                "pull_status" -> {
                    statusPollCount++
                    val done = statusPollCount % 2 == 0
                    respond("""{"success":true,"data":{"finished":$done}}""", HttpStatusCode.OK, headers)
                }
                else -> error("Unexpected call $method")
            }
        }

        val repo = DefaultContainerRepository(
            authRepository = fakeAuth(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry)),
            clockProvider = { 1_000L },
        )
        assertIs<DsmResult.Success<Unit>>(repo.pullImageAndWait("redis", "7-alpine"))
        assertIs<DsmResult.Success<Unit>>(repo.pullImageAndWait("ghcr.io/iky002/ambra", "latest"))
        assertEquals(4, statusPollCount)
        assertEquals(
            listOf(
                "pull_start::redis:7-alpine:",
                "pull_status::::pull-99",
                "pull_status::::pull-99",
                "pull_start:ghcr.io:iky002/ambra:latest:",
                "pull_status::::pull-99",
                "pull_status::::pull-99",
            ),
            calls,
        )

        val emptyTaskRes = assertIs<DsmResult.Failure>(repo.pullImageAndWait("broken/empty", "latest"))
        assertIs<DsmError.ServerError>(emptyTaskRes.error)
    }

    @Test
    fun thirdPartyRegistryError1050FallsBackToHostShellAndRebuildsComposeProject() = runTest {
        val calls = mutableListOf<String>()
        val fallbackPulled = mutableListOf<String>()
        val progressDetails = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val method = form["method"].orEmpty()
            calls += "${form["api"]}:$method"
            when (method) {
                "pull_start" -> respond("""{"success":true,"data":{"task_id":"@administrators/SYNO_DOCKER_IMAGE_PULL123"}}""", HttpStatusCode.OK, headers)
                "pull_status" -> respond("""{"success":false,"error":{"code":1050}}""", HttpStatusCode.OK, headers)
                "clean_stream", "build_stream" -> respond("Exit Code: 0", HttpStatusCode.OK, headers)
                else -> error("Unexpected call $method")
            }
        }

        val repo = DefaultContainerRepository(
            authRepository = fakeAuth(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry)),
            clockProvider = { 1_000L },
            hostShellDockerPullExecutor = { imageRef, onLine ->
                fallbackPulled += imageRef
                onLine("Downloading 12MB/20MB")
                DsmResult.Success(Unit)
            },
        )
        val res = repo.updateImageAndRestart(
            image = DockerImage(id = "sha256:aaa", repository = "ghcr.io/iky002/ambra", tags = listOf("latest"), dsmUpgradable = false),
            tag = "latest",
            affectedProjects = listOf(DockerProject(id = "17ec52bc-3a67-4f3a-a281-2948e9cf12ef", name = "ambra", status = "RUNNING", isRunning = true)),
            affectedContainers = emptyList(),
            onProgress = { progressDetails += it.detail },
        )
        assertIs<DsmResult.Success<Unit>>(res)
        assertEquals(listOf("ghcr.io/iky002/ambra:latest"), fallbackPulled)
        assertTrue(progressDetails.any { it.contains("Downloading 12MB/20MB") })
        assertEquals(
            listOf(
                "SYNO.Docker.Image:pull_start",
                "SYNO.Docker.Image:pull_status",
                "SYNO.Docker.Project:clean_stream",
                "SYNO.Docker.Project:build_stream",
            ),
            calls,
        )
    }

    @Test
    fun thirdPartyRegistryError1050WithoutHostShellReturnsActionableErrorAndSkipsRebuild() = runTest {
        val calls = mutableListOf<String>()
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            val method = form["method"].orEmpty()
            calls += method
            when (method) {
                "pull_start" -> respond("""{"success":true,"data":{"task_id":"t-1050"}}""", HttpStatusCode.OK, headers)
                "pull_status" -> respond("""{"success":false,"error":{"code":1050}}""", HttpStatusCode.OK, headers)
                else -> error("Should not proceed to $method when pull fails")
            }
        }
        val notInstalledHostShell = object : HostShellManager {
            override suspend fun inspectStatus() = DsmResult.Success<HostShellStatus>(HostShellStatus.NotInstalled)
            override suspend fun install(sharePath: String, onStep: (HostShellInstallStep) -> Unit) = error("unused")
            override suspend fun ensureRunning() = error("unused")
            override suspend fun acquireSessionLease() = error("unused")
            override suspend fun releaseSessionLease(autoStop: Boolean, onlyIfWokenByLease: Boolean) = error("unused")
            override fun releaseSessionLeaseAsync(autoStop: Boolean, onlyIfWokenByLease: Boolean) {}
            override suspend fun stop() = error("unused")
            override suspend fun upgrade() = error("unused")
            override suspend fun uninstall() = error("unused")
        }

        val repo = DefaultContainerRepository(
            authRepository = fakeAuth(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry)),
            clockProvider = { 1_000L },
            hostShellManagerProvider = { notInstalledHostShell },
        )
        val res = repo.updateImageAndRestart(
            image = DockerImage(id = "sha256:aaa", repository = "ghcr.io/iky002/ambra", tags = listOf("latest"), dsmUpgradable = false),
            tag = "latest",
            affectedProjects = listOf(DockerProject(id = "p1", name = "ambra", status = "RUNNING", isRunning = true)),
            affectedContainers = emptyList(),
        )
        val err = assertIs<DsmError.ServerError>(assertIs<DsmResult.Failure>(res).error)
        assertTrue(err.rawMessage.orEmpty().contains("Host Shell"))
        assertTrue(err.rawMessage.orEmpty().contains("ghcr.io"))
        assertEquals(listOf("pull_start", "pull_status"), calls)
    }

    @Test
    fun dockerHubPullFailureDoesNotFallbackToHostShell() = runTest {
        var fallbackCalled = false
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            when (form["method"].orEmpty()) {
                "pull_start" -> respond("""{"success":true,"data":{"task_id":"t-hub"}}""", HttpStatusCode.OK, headers)
                "pull_status" -> respond("""{"success":false,"error":{"code":1050}}""", HttpStatusCode.OK, headers)
                else -> error("unexpected")
            }
        }
        val repo = DefaultContainerRepository(
            authRepository = fakeAuth(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry)),
            clockProvider = { 1_000L },
            hostShellDockerPullExecutor = { _, _ ->
                fallbackCalled = true
                DsmResult.Success(Unit)
            },
        )
        val res = repo.pullImageAndWait("nginx", "latest")
        assertIs<DsmResult.Failure>(res)
        assertEquals(false, fallbackCalled)
    }

    @Test
    fun pullStart1050WithAllowHostShellFallbackFalseRefusesHostShell() = runTest {
        var fallbackCalled = false
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            when (form["method"].orEmpty()) {
                "pull_start" -> respond("""{"success":false,"error":{"code":1050}}""", HttpStatusCode.OK, headers)
                else -> error("unexpected")
            }
        }
        val repo = DefaultContainerRepository(
            authRepository = fakeAuth(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry)),
            clockProvider = { 1_000L },
            hostShellDockerPullExecutor = { _, _ ->
                fallbackCalled = true
                DsmResult.Success(Unit)
            },
        )
        val res = repo.pullImageAndWait("ghcr.io/iky002/ambra", "latest", allowHostShellFallback = false)
        val err = assertIs<DsmError.ServerError>(assertIs<DsmResult.Failure>(res).error)
        assertEquals(false, fallbackCalled)
        assertTrue(err.rawMessage.orEmpty().contains("AI Host Shell"))
    }

    @Test
    fun sessionExpiredAndLocalTimeoutDoNotTriggerHostShellFallback() = runTest {
        var fallbackCalls = 0
        var mode = 0
        var fakeClock = 0L
        val engine = MockEngine { request ->
            val form = assertIs<FormDataContent>(request.body).formData
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            when (form["method"].orEmpty()) {
                "pull_start" -> if (mode == 0) {
                    respond("""{"success":false,"error":{"code":119}}""", HttpStatusCode.OK, headers)
                } else {
                    respond("""{"success":true,"data":{"task_id":"t-slow"}}""", HttpStatusCode.OK, headers)
                }
                "pull_status" -> {
                    fakeClock += 11L * 60L * 1000L // Exceed 10-minute local poll timeout
                    respond("""{"success":true,"data":{"finished":false}}""", HttpStatusCode.OK, headers)
                }
                else -> error("unexpected")
            }
        }
        val repo = DefaultContainerRepository(
            authRepository = fakeAuth(SynologyApiClient("https://nas.local:5001", HttpClient(engine), registry)),
            clockProvider = { fakeClock },
            hostShellDockerPullExecutor = { _, _ ->
                fallbackCalls++
                DsmResult.Success(Unit)
            },
        )

        val expiredRes = repo.pullImageAndWait("ghcr.io/iky002/ambra", "latest")
        assertIs<DsmError.SessionExpired>(assertIs<DsmResult.Failure>(expiredRes).error)

        mode = 1
        fakeClock = 1_000L
        val timeoutRes = repo.pullImageAndWait("ghcr.io/iky002/ambra", "latest")
        val timeoutErr = assertIs<DsmError.ServerError>(assertIs<DsmResult.Failure>(timeoutRes).error)
        assertTrue(timeoutErr.rawMessage.orEmpty().contains("timed out"))
        assertEquals(0, fallbackCalls)
    }
}
