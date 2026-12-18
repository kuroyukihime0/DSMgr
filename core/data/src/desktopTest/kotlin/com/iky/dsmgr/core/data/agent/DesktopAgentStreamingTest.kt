package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.api.SynologyApiClient
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.model.AgentRole
import com.iky.dsmgr.core.model.AiProviderConfig
import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.AppThemeMode
import com.iky.dsmgr.core.model.AuthSession
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.LoginRequest
import com.iky.dsmgr.core.model.NasProfile
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopAgentStreamingTest {

    private fun startConcurrentServer(): Pair<HttpServer, ExecutorService> {
        val executor = Executors.newCachedThreadPool()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = executor
        return server to executor
    }

    private fun fakeAuth(): AuthRepository = object : AuthRepository {
        override val activeSession: StateFlow<AuthSession?> = MutableStateFlow(null)
        override val savedProfiles: StateFlow<List<NasProfile>> = MutableStateFlow(emptyList())
        override val sessionExpiredMessage: StateFlow<String?> = MutableStateFlow(null)
        override val activeClient: SynologyApiClient? = null
        override suspend fun login(request: LoginRequest): DsmResult<AuthSession> =
            DsmResult.Failure(DsmError.Network("unused"))
        override suspend fun loginWithSavedProfile(profileId: String, otpCode: String?): DsmResult<AuthSession> =
            DsmResult.Failure(DsmError.Network("unused"))
        override fun deleteSavedProfile(profileId: String) = Unit
        override suspend fun handleSessionExpired(message: String) = Unit
        override fun clearSessionExpiredMessage() = Unit
        override suspend fun logout() = Unit
    }

    private fun fakePrefs(config: AiProviderConfig): PreferencesRepository = object : PreferencesRepository {
        override val themeMode: StateFlow<AppThemeMode> = MutableStateFlow(AppThemeMode.SYSTEM)
        override val language: StateFlow<AppLanguage> = MutableStateFlow(AppLanguage.SYSTEM)
        override val autoCheckUpdates: StateFlow<Boolean> = MutableStateFlow(false)
        override val defaultProfileId: StateFlow<String?> = MutableStateFlow(null)
        override val photosViewMode: StateFlow<String> = MutableStateFlow("grid")
        override val aiConfig: StateFlow<AiProviderConfig> = MutableStateFlow(config)
        override fun setThemeMode(mode: AppThemeMode) = Unit
        override fun setLanguage(language: AppLanguage) = Unit
        override fun setAutoCheckUpdates(enabled: Boolean) = Unit
        override fun setDefaultProfileId(profileId: String?) = Unit
        override fun setPhotosViewMode(mode: String) = Unit
        override fun getLastUpdateCheckEpochMs(): Long = 0L
        override fun setLastUpdateCheckEpochMs(epochMs: Long) = Unit
        override fun getIgnoredUpdateVersion(): String? = null
        override fun setIgnoredUpdateVersion(versionTag: String?) = Unit
        override fun getUpdateEtag(): String? = null
        override fun setUpdateEtag(etag: String?) = Unit
    }

    @Test
    fun streamsIncrementallyOnDesktopEvenWhenServerGzipCompressesIfAccepted() = runBlocking {
        val (server, executor) = startConcurrentServer()
        val port = server.address.port
        val capturedAcceptEncoding = AtomicReference<String?>(null)
        val capturedCacheControl = AtomicReference<String?>(null)
        val firstChunkObservedByClient = CountDownLatch(1)
        val streamClosedAtMs = AtomicLong(0L)

        server.createContext("/v1/chat/completions") { ex ->
            val ae = ex.requestHeaders.getFirst("Accept-Encoding")
            capturedAcceptEncoding.set(ae)
            capturedCacheControl.set(ex.requestHeaders.getFirst("Cache-Control"))
            val useGzip = ae.orEmpty().contains("gzip", ignoreCase = true)
            ex.responseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
            if (useGzip) ex.responseHeaders.add("Content-Encoding", "gzip")
            ex.sendResponseHeaders(200, 0)
            ex.responseBody.use { rawOut ->
                val out = if (useGzip) GZIPOutputStream(rawOut) else rawOut
                out.write("data: {\"choices\":[{\"delta\":{\"content\":\"part1 \"}}]}\n\n".toByteArray(Charsets.UTF_8))
                out.flush()
                // Wait briefly for client to observe part1 before sending remaining chunks (deterministic, no flake)
                firstChunkObservedByClient.await(2, TimeUnit.SECONDS)
                for (i in 2..4) {
                    Thread.sleep(80)
                    out.write("data: {\"choices\":[{\"delta\":{\"content\":\"part$i \"}}]}\n\n".toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                out.write("data: [DONE]\n\n".toByteArray(Charsets.UTF_8))
                out.flush()
                if (out is GZIPOutputStream) out.finish()
            }
            streamClosedAtMs.set(System.currentTimeMillis())
        }
        server.start()

        try {
            val service = DefaultDsmAgentService(
                authRepository = fakeAuth(),
                preferencesRepository = fakePrefs(
                    AiProviderConfig(
                        baseUrl = "http://127.0.0.1:$port/v1",
                        apiKey = "test-key",
                        model = "test-model",
                    ),
                ),
                toolRegistry = DsmToolRegistry(emptyList()),
                sessionStore = AgentSessionStore(dbPathProvider = { ":memory:" }),
            )

            val observedProgress = CopyOnWriteArrayList<Pair<Long, String>>()
            val collector = launch {
                service.messages.collect { list ->
                    val text = list.lastOrNull { it.role == AgentRole.ASSISTANT }?.text.orEmpty()
                    if (text.isNotEmpty() && observedProgress.lastOrNull()?.second != text) {
                        observedProgress.add(System.currentTimeMillis() to text)
                        firstChunkObservedByClient.countDown()
                    }
                }
            }

            service.sendMessage("hello")
            withTimeout(10_000L) {
                while (service.isBusy.value || observedProgress.isEmpty()) {
                    delay(20)
                }
            }
            collector.cancel()

            assertEquals("identity", capturedAcceptEncoding.get())
            assertEquals("no-cache", capturedCacheControl.get())
            assertTrue(
                observedProgress.size >= 2,
                "Expected incremental UI emissions, got ${observedProgress.size}: $observedProgress",
            )
            assertEquals("part1 ", observedProgress.first().second)
            assertTrue(
                streamClosedAtMs.get() - observedProgress.first().first >= 150L,
                "Expected first chunk well before stream close",
            )
            assertEquals("part1 part2 part3 part4 ", observedProgress.last().second)
        } finally {
            firstChunkObservedByClient.countDown()
            server.stop(0)
            executor.shutdownNow()
        }
    }

    @Test
    fun sniffsAndStreamsSseEvenWhenProxyReturnsTextPlainContentType() = runBlocking {
        val (server, executor) = startConcurrentServer()
        val port = server.address.port
        val firstChunkObservedByClient = CountDownLatch(1)
        val streamClosedAtMs = AtomicLong(0L)

        server.createContext("/v1/chat/completions") { ex ->
            ex.responseHeaders.add("Content-Type", "text/plain; charset=utf-8")
            ex.sendResponseHeaders(200, 0)
            ex.responseBody.use { out ->
                out.write(": keep-alive\n\n".toByteArray(Charsets.UTF_8))
                out.flush()
                out.write("data: {\"choices\":[{\"delta\":{\"content\":\"tok1 \"}}]}\n\n".toByteArray(Charsets.UTF_8))
                out.flush()
                firstChunkObservedByClient.await(2, TimeUnit.SECONDS)
                for (i in 2..4) {
                    Thread.sleep(80)
                    out.write("data: {\"choices\":[{\"delta\":{\"content\":\"tok$i \"}}]}\n\n".toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                out.write("data: [DONE]\n\n".toByteArray(Charsets.UTF_8))
                out.flush()
            }
            streamClosedAtMs.set(System.currentTimeMillis())
        }
        server.start()

        try {
            val service = DefaultDsmAgentService(
                authRepository = fakeAuth(),
                preferencesRepository = fakePrefs(
                    AiProviderConfig(
                        baseUrl = "http://127.0.0.1:$port/v1",
                        apiKey = "test-key",
                        model = "test-model",
                    ),
                ),
                toolRegistry = DsmToolRegistry(emptyList()),
                sessionStore = AgentSessionStore(dbPathProvider = { ":memory:" }),
            )

            val observedProgress = CopyOnWriteArrayList<Pair<Long, String>>()
            val collector = launch {
                service.messages.collect { list ->
                    val text = list.lastOrNull { it.role == AgentRole.ASSISTANT }?.text.orEmpty()
                    if (text.isNotEmpty() && observedProgress.lastOrNull()?.second != text) {
                        observedProgress.add(System.currentTimeMillis() to text)
                        firstChunkObservedByClient.countDown()
                    }
                }
            }

            service.sendMessage("hello proxy")
            withTimeout(10_000L) {
                while (service.isBusy.value || observedProgress.isEmpty()) {
                    delay(20)
                }
            }
            collector.cancel()

            assertTrue(
                observedProgress.size >= 2,
                "Expected incremental UI emissions under text/plain SSE, got ${observedProgress.size}: $observedProgress",
            )
            assertEquals("tok1 ", observedProgress.first().second)
            assertTrue(
                streamClosedAtMs.get() - observedProgress.first().first >= 150L,
                "Expected first chunk before stream close under text/plain",
            )
            assertEquals("tok1 tok2 tok3 tok4 ", observedProgress.last().second)
        } finally {
            firstChunkObservedByClient.countDown()
            server.stop(0)
            executor.shutdownNow()
        }
    }

    @Test
    fun fallsBackCleanlyForGenuineNonStreamingJsonAndRawErrorUnderEventStream() = runBlocking {
        val (server, executor) = startConcurrentServer()
        val port = server.address.port
        val step = AtomicInteger(0)

        server.createContext("/v1/chat/completions") { ex ->
            when (step.incrementAndGet()) {
                1 -> {
                    val body = """
                        {
                          "choices": [
                            {
                              "message": {
                                "role": "assistant",
                                "content": "Non-streaming JSON OK"
                              }
                            }
                          ],
                          "usage": { "prompt_tokens": 10, "completion_tokens": 5 }
                        }
                    """.trimIndent().toByteArray(Charsets.UTF_8)
                    ex.responseHeaders.add("Content-Type", "application/json")
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                }
                else -> {
                    // Proxy returns raw JSON error with Content-Type: text/event-stream
                    val body = """{"error":{"message":"upstream quota exceeded"}}""".toByteArray(Charsets.UTF_8)
                    ex.responseHeaders.add("Content-Type", "text/event-stream")
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                }
            }
        }
        server.start()

        try {
            val service = DefaultDsmAgentService(
                authRepository = fakeAuth(),
                preferencesRepository = fakePrefs(
                    AiProviderConfig(
                        baseUrl = "http://127.0.0.1:$port/v1",
                        apiKey = "test-key",
                        model = "test-model",
                    ),
                ),
                toolRegistry = DsmToolRegistry(emptyList()),
                sessionStore = AgentSessionStore(dbPathProvider = { ":memory:" }),
            )

            service.sendMessage("hello json")
            withTimeout(10_000L) {
                while (service.isBusy.value || service.messages.value.none { it.role == AgentRole.ASSISTANT && !it.isRunning }) {
                    delay(20)
                }
            }
            assertEquals("Non-streaming JSON OK", service.messages.value.last { it.role == AgentRole.ASSISTANT }.text)

            service.sendMessage("trigger error")
            withTimeout(10_000L) {
                while (service.isBusy.value || service.messages.value.count { it.role == AgentRole.ASSISTANT && !it.isRunning } < 2) {
                    delay(20)
                }
            }
            assertEquals(
                "upstream quota exceeded",
                service.messages.value.last { it.role == AgentRole.ASSISTANT }.errorText,
            )
        } finally {
            server.stop(0)
            executor.shutdownNow()
        }
    }

    @Test
    fun queuedPromptsSupportEditDeleteAndAutoDrainAfterCleanTurn() = runBlocking {
        val (server, executor) = startConcurrentServer()
        val port = server.address.port
        val turn1Started = CountDownLatch(1)
        val releaseTurn1 = CountDownLatch(1)
        val receivedUserPrompts = CopyOnWriteArrayList<String>()
        val callCount = AtomicInteger(0)

        server.createContext("/v1/chat/completions") { ex ->
            val reqBody = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            val idx = callCount.incrementAndGet()
            receivedUserPrompts.add(reqBody)
            if (idx == 1) {
                turn1Started.countDown()
                releaseTurn1.await(5, TimeUnit.SECONDS)
            }
            ex.responseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
            ex.sendResponseHeaders(200, 0)
            ex.responseBody.use { out ->
                out.write("data: {\"choices\":[{\"delta\":{\"content\":\"reply-$idx\"}}]}\n\n".toByteArray(Charsets.UTF_8))
                out.write("data: [DONE]\n\n".toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
        server.start()

        try {
            val service = DefaultDsmAgentService(
                authRepository = fakeAuth(),
                preferencesRepository = fakePrefs(
                    AiProviderConfig(
                        baseUrl = "http://127.0.0.1:$port/v1",
                        apiKey = "test-key",
                        model = "test-model",
                    ),
                ),
                toolRegistry = DsmToolRegistry(emptyList()),
                sessionStore = AgentSessionStore(dbPathProvider = { ":memory:" }),
            )

            service.sendMessage("first prompt")
            assertTrue(turn1Started.await(5, TimeUnit.SECONDS))
            assertTrue(service.isBusy.value)

            service.enqueuePrompt("second draft")
            service.enqueuePrompt("to be deleted")
            assertEquals(2, service.queuedPrompts.value.size)

            val toEditId = service.queuedPrompts.value[0].id
            val toDeleteId = service.queuedPrompts.value[1].id
            service.removeQueuedPrompt(toDeleteId)
            assertEquals(1, service.queuedPrompts.value.size)

            // Hold head while editing; release turn 1 and confirm it waits until edit completes
            service.setEditingQueuedPrompt(toEditId)
            releaseTurn1.countDown()

            withTimeout(5_000L) {
                while (service.isBusy.value) {
                    delay(20)
                }
            }
            delay(80)
            assertEquals(1, service.queuedPrompts.value.size)
            assertEquals(1, callCount.get())

            // Finishing edit automatically drains and sends the updated prompt
            service.updateQueuedPrompt(toEditId, "edited second prompt")
            withTimeout(5_000L) {
                while (callCount.get() < 2 || service.isBusy.value) {
                    delay(20)
                }
            }
            assertTrue(service.queuedPrompts.value.isEmpty())
            assertEquals(2, callCount.get())
            assertTrue(receivedUserPrompts[1].contains("edited second prompt"))
            val assistantTexts = service.messages.value.filter { it.role == AgentRole.ASSISTANT }.map { it.text }
            assertEquals(listOf("reply-1", "reply-2"), assistantTexts)
        } finally {
            releaseTurn1.countDown()
            server.stop(0)
            executor.shutdownNow()
        }
    }

    @Test
    fun explicitStopAndCompactPreservePausedQueueUntilManualSend() = runBlocking {
        val (server, executor) = startConcurrentServer()
        val port = server.address.port
        val turn1Started = CountDownLatch(1)
        val releaseTurn1 = CountDownLatch(1)
        val callCount = AtomicInteger(0)

        server.createContext("/v1/chat/completions") { ex ->
            val idx = callCount.incrementAndGet()
            if (idx == 1) {
                turn1Started.countDown()
                ex.responseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
                ex.sendResponseHeaders(200, 0)
                runCatching {
                    ex.responseBody.use { out ->
                        out.write(": keep-alive\n\n".toByteArray(Charsets.UTF_8))
                        out.flush()
                        releaseTurn1.await(5, TimeUnit.SECONDS)
                    }
                }
                return@createContext
            }
            ex.responseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
            ex.sendResponseHeaders(200, 0)
            ex.responseBody.use { out ->
                out.write("data: {\"choices\":[{\"delta\":{\"content\":\"manual-reply\"}}]}\n\n".toByteArray(Charsets.UTF_8))
                out.write("data: [DONE]\n\n".toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
        server.start()

        try {
            val service = DefaultDsmAgentService(
                authRepository = fakeAuth(),
                preferencesRepository = fakePrefs(
                    AiProviderConfig(
                        baseUrl = "http://127.0.0.1:$port/v1",
                        apiKey = "test-key",
                        model = "test-model",
                    ),
                ),
                toolRegistry = DsmToolRegistry(emptyList()),
                sessionStore = AgentSessionStore(dbPathProvider = { ":memory:" }),
            )

            service.sendMessage("long running task")
            assertTrue(turn1Started.await(5, TimeUnit.SECONDS))
            service.enqueuePrompt("follow up after stop")
            assertEquals(1, service.queuedPrompts.value.size)

            service.stop()
            releaseTurn1.countDown()
            withTimeout(5_000L) {
                while (service.isBusy.value) {
                    delay(20)
                }
            }
            delay(80)
            // Must NOT auto-drain after explicit Stop; user keeps their queued prompt
            assertEquals(1, service.queuedPrompts.value.size)
            assertEquals(1, callCount.get())

            // Running compactConversation while paused must NOT unpause or auto-drain the queued prompt
            service.compactConversation()
            withTimeout(5_000L) {
                while (service.isBusy.value) {
                    delay(20)
                }
            }
            delay(80)
            assertEquals(1, service.queuedPrompts.value.size)
            assertEquals(1, callCount.get())

            // Clicking Send Now dispatches it immediately
            val queuedId = service.queuedPrompts.value.first().id
            service.sendQueuedPromptNow(queuedId)
            withTimeout(5_000L) {
                while (callCount.get() < 2 || service.isBusy.value) {
                    delay(20)
                }
            }
            assertTrue(service.queuedPrompts.value.isEmpty())
            assertEquals("manual-reply", service.messages.value.last { it.role == AgentRole.ASSISTANT }.text)
        } finally {
            releaseTurn1.countDown()
            server.stop(0)
            executor.shutdownNow()
        }
    }
}
