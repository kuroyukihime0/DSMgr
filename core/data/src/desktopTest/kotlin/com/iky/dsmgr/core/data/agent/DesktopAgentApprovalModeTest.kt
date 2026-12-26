package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.api.SynologyApiClient
import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.model.AgentApprovalMode
import com.iky.dsmgr.core.model.AgentRole
import com.iky.dsmgr.core.model.AgentToolApprovalSource
import com.iky.dsmgr.core.model.AgentToolCallStatus
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.AiProviderConfig
import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.AppThemeMode
import com.iky.dsmgr.core.model.AuthSession
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.LoginRequest
import com.iky.dsmgr.core.model.NasProfile
import com.iky.dsmgr.core.network.DsmJson
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopAgentApprovalModeTest {

    private fun startServer(): Pair<HttpServer, ExecutorService> {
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
        override val language: StateFlow<AppLanguage> = MutableStateFlow(AppLanguage.ZH_HANS)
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

    private fun fakeShellTool(executions: AtomicInteger): DsmTool = object : DsmTool {
        override val name = "exec_host_shell"
        override val displayTitle = "NAS 主机执行命令"
        override val description = "Run a shell command"
        override val inputSchema: JsonObject = buildJsonObject {
            put("type", "object")
        }

        override fun riskFor(args: JsonObject) = AgentToolRisk.DANGEROUS
        override fun summaryFor(args: JsonObject) = "执行主机命令"
        override fun previewFor(args: JsonObject) =
            "命令: ${(args["command"] as? JsonPrimitive)?.contentOrNull.orEmpty()}"

        override suspend fun execute(args: JsonObject): DsmToolResult {
            executions.incrementAndGet()
            return DsmToolResult.ok("executed: ${(args["command"] as? JsonPrimitive)?.contentOrNull.orEmpty()}")
        }
    }

    private fun writeJsonResponse(ex: com.sun.net.httpserver.HttpExchange, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        ex.sendResponseHeaders(code, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }

    private fun toolCallResponseJson(callId: String, command: String): String =
        buildJsonObject {
            put(
                "choices",
                JsonArray(
                    listOf(
                        buildJsonObject {
                            put(
                                "message",
                                buildJsonObject {
                                    put("role", "assistant")
                                    put("content", "")
                                    put(
                                        "tool_calls",
                                        JsonArray(
                                            listOf(
                                                buildJsonObject {
                                                    put("id", callId)
                                                    put("type", "function")
                                                    put(
                                                        "function",
                                                        buildJsonObject {
                                                            put("name", "exec_host_shell")
                                                            put(
                                                                "arguments",
                                                                buildJsonObject {
                                                                    put("command", command)
                                                                    put("description", "Run $command")
                                                                }.toString(),
                                                            )
                                                        },
                                                    )
                                                },
                                            ),
                                        ),
                                    )
                                },
                            )
                        },
                    ),
                ),
            )
        }.toString()

    private fun assistantTextResponseJson(content: String): String =
        buildJsonObject {
            put(
                "choices",
                JsonArray(
                    listOf(
                        buildJsonObject {
                            put(
                                "message",
                                buildJsonObject {
                                    put("role", "assistant")
                                    put("content", content)
                                },
                            )
                        },
                    ),
                ),
            )
        }.toString()

    @Test
    fun aiAutoReviewUsesIsolatedRequestSupportsMaxCompletionTokensFallbackAndAutoApprovesSafeCommand(): Unit = runBlocking {
        val (server, executor) = startServer()
        val port = server.address.port
        val toolRuns = AtomicInteger(0)
        val mainRounds = AtomicInteger(0)
        val reviewRequests = CopyOnWriteArrayList<JsonObject>()
        val store = AgentSessionStore(dbPathProvider = { ":memory:" })

        server.createContext("/v1/chat/completions") { ex ->
            val raw = ex.requestBody.bufferedReader(Charsets.UTF_8).readText()
            val req = DsmJson.parseToJsonElement(raw) as JsonObject
            val isStream = (req["stream"] as? JsonPrimitive)?.booleanOrNull == true
            if (!isStream) {
                reviewRequests.add(req)
                // Simulate a strict model that rejects `max_tokens` and demands `max_completion_tokens`
                if (req.containsKey("max_tokens")) {
                    writeJsonResponse(
                        ex,
                        400,
                        """{"error":{"message":"Unsupported parameter: 'max_tokens' is not supported with this model. Use 'max_completion_tokens' instead."}}""",
                    )
                } else {
                    writeJsonResponse(
                        ex,
                        200,
                        assistantTextResponseJson("""{"decision":"ALLOW","reason":"只读查看磁盘占用，安全可控"}"""),
                    )
                }
            } else {
                val round = mainRounds.incrementAndGet()
                if (round == 1) {
                    writeJsonResponse(ex, 200, toolCallResponseJson("tc_df", "df -h"))
                } else {
                    writeJsonResponse(ex, 200, assistantTextResponseJson("磁盘空间充足。"))
                }
            }
        }
        server.start()

        try {
            val service = DefaultDsmAgentService(
                authRepository = fakeAuth(),
                preferencesRepository = fakePrefs(
                    AiProviderConfig(baseUrl = "http://127.0.0.1:$port/v1", apiKey = "k", model = "custom-strict-model"),
                ),
                toolRegistry = DsmToolRegistry(listOf(fakeShellTool(toolRuns))),
                sessionStore = store,
            )
            // Calling setApprovalMode immediately on fresh service (before init finishes) must NOT be clobbered!
            service.setApprovalMode(AgentApprovalMode.AI_AUTO_REVIEW)
            service.sendMessage("看看磁盘剩余空间")

            withTimeout(10_000L) {
                while (service.isBusy.value || service.messages.value.none { it.role == AgentRole.ASSISTANT && !it.isRunning }) {
                    delay(20)
                }
            }

            assertEquals(1, toolRuns.get())
            assertEquals(2, reviewRequests.size, "Expected 1st request with max_tokens + fallback retry with max_completion_tokens")
            val retriedReq = reviewRequests.last()
            assertNull(retriedReq["tools"], "Reviewer call must not pass tools")
            assertTrue(retriedReq.containsKey("max_completion_tokens"))
            assertFalse(retriedReq.containsKey("max_tokens"))
            assertEquals(false, (retriedReq["stream"] as? JsonPrimitive)?.booleanOrNull)
            val reviewMsgs = retriedReq["messages"] as JsonArray
            assertEquals(2, reviewMsgs.size, "Reviewer call must be isolated (system + user only)")

            val asst = service.messages.value.last { it.role == AgentRole.ASSISTANT }
            assertEquals("磁盘空间充足。", asst.text)
            val tc = asst.toolCalls.single()
            assertEquals(AgentToolCallStatus.SUCCEEDED, tc.status)
            assertEquals(AgentToolApprovalSource.AI_AUTO_REVIEW, tc.approvalSource)
            assertEquals("只读查看磁盘占用，安全可控", tc.reviewReason)

            // Also verify testConnection succeeds against the same max_completion_tokens-only model
            val testRes = service.testConnection(
                AiProviderConfig(baseUrl = "http://127.0.0.1:$port/v1", apiKey = "k", model = "o4-mini"),
            )
            assertTrue(testRes.isSuccess, "Expected testConnection to succeed for o4-mini: $testRes")
        } finally {
            store.close()
            server.stop(0)
            executor.shutdownNow()
        }
    }

    @Test
    fun aiAutoReviewEscalatesRiskyFailClosedOversizedAndPreFlightCatastrophic(): Unit = runBlocking {
        val (server, executor) = startServer()
        val port = server.address.port
        val toolRuns = AtomicInteger(0)
        val mainRounds = AtomicInteger(0)
        val reviewCount = AtomicInteger(0)
        val store = AgentSessionStore(dbPathProvider = { ":memory:" })

        server.createContext("/v1/chat/completions") { ex ->
            val raw = ex.requestBody.bufferedReader(Charsets.UTF_8).readText()
            val req = DsmJson.parseToJsonElement(raw) as JsonObject
            val isStream = (req["stream"] as? JsonPrimitive)?.booleanOrNull == true
            if (!isStream) {
                when (reviewCount.incrementAndGet()) {
                    // 1st review: explicit REQUIRE_CONFIRM
                    1 -> writeJsonResponse(
                        ex,
                        200,
                        assistantTextResponseJson("""{"decision":"REQUIRE_CONFIRM","reason":"可能删除业务文件，需手动确认"}"""),
                    )
                    // 2nd review: HTTP 500 -> fail closed
                    else -> writeJsonResponse(ex, 500, """{"error":{"message":"upstream down"}}""")
                }
            } else {
                when (mainRounds.incrementAndGet()) {
                    1 -> writeJsonResponse(ex, 200, toolCallResponseJson("tc_1", "rm /tmp/a.log"))
                    2 -> writeJsonResponse(ex, 200, toolCallResponseJson("tc_2", "ls /tmp"))
                    3 -> writeJsonResponse(ex, 200, toolCallResponseJson("tc_3", "rm -rf /volume1/*"))
                    4 -> writeJsonResponse(ex, 200, toolCallResponseJson("tc_4", "echo " + "x".repeat(7_000)))
                    else -> writeJsonResponse(ex, 200, assistantTextResponseJson("全部处理完毕"))
                }
            }
        }
        server.start()

        try {
            val service = DefaultDsmAgentService(
                authRepository = fakeAuth(),
                preferencesRepository = fakePrefs(
                    AiProviderConfig(baseUrl = "http://127.0.0.1:$port/v1", apiKey = "k", model = "m"),
                ),
                toolRegistry = DsmToolRegistry(listOf(fakeShellTool(toolRuns))),
                sessionStore = store,
            )
            service.setApprovalMode(AgentApprovalMode.AI_AUTO_REVIEW)
            service.sendMessage("清理临时文件")

            // Call 1: escalated by reviewer -> user rejects
            withTimeout(10_000L) {
                while (service.messages.value.lastOrNull()?.toolCalls?.firstOrNull { it.id == "tc_1" }?.status != AgentToolCallStatus.PENDING_APPROVAL) {
                    delay(20)
                }
            }
            val tc1 = service.messages.value.last().toolCalls.first { it.id == "tc_1" }
            assertEquals("可能删除业务文件，需手动确认", tc1.reviewReason)
            assertEquals(0, toolRuns.get())
            service.approveToolCall("tc_1", false)

            // Call 2: reviewer HTTP 500 -> fail closed to PENDING_APPROVAL -> user approves manually
            withTimeout(10_000L) {
                while (service.messages.value.lastOrNull()?.toolCalls?.firstOrNull { it.id == "tc_2" }?.status != AgentToolCallStatus.PENDING_APPROVAL) {
                    delay(20)
                }
            }
            val tc2 = service.messages.value.last().toolCalls.first { it.id == "tc_2" }
            assertTrue(tc2.reviewReason.orEmpty().contains("HTTP 500"))
            service.approveToolCall("tc_2", true)

            // Call 3: pre-flight catastrophic guardrail (`rm -rf /volume1/*`) -> instant PENDING_APPROVAL without LLM call
            withTimeout(10_000L) {
                while (service.messages.value.lastOrNull()?.toolCalls?.firstOrNull { it.id == "tc_3" }?.status != AgentToolCallStatus.PENDING_APPROVAL) {
                    delay(20)
                }
            }
            val tc3 = service.messages.value.last().toolCalls.first { it.id == "tc_3" }
            assertTrue(tc3.reviewReason.orEmpty().contains("rm -rf"))
            service.approveToolCall("tc_3", false)

            // Call 4: oversized payload (> 6000 chars) -> pre-flight fail-closed without LLM call
            withTimeout(10_000L) {
                while (service.messages.value.lastOrNull()?.toolCalls?.firstOrNull { it.id == "tc_4" }?.status != AgentToolCallStatus.PENDING_APPROVAL) {
                    delay(20)
                }
            }
            val tc4 = service.messages.value.last().toolCalls.first { it.id == "tc_4" }
            assertTrue(tc4.reviewReason.orEmpty().contains("过长"))
            service.approveToolCall("tc_4", false)

            withTimeout(10_000L) {
                while (service.isBusy.value) {
                    delay(20)
                }
            }

            assertEquals(2, reviewCount.get(), "tc_3 (catastrophic) and tc_4 (oversized) must fail closed pre-flight without hitting LLM")
            assertEquals(1, toolRuns.get(), "Only manually approved tc_2 should have executed")
            val finalCalls = service.messages.value.last { it.role == AgentRole.ASSISTANT }.toolCalls
            assertEquals(AgentToolCallStatus.REJECTED, finalCalls.first { it.id == "tc_1" }.status)
            assertEquals(AgentToolCallStatus.SUCCEEDED, finalCalls.first { it.id == "tc_2" }.status)
            assertEquals(AgentToolApprovalSource.MANUAL, finalCalls.first { it.id == "tc_2" }.approvalSource)
            assertEquals(AgentToolCallStatus.REJECTED, finalCalls.first { it.id == "tc_3" }.status)
            assertEquals(AgentToolCallStatus.REJECTED, finalCalls.first { it.id == "tc_4" }.status)
        } finally {
            store.close()
            server.stop(0)
            executor.shutdownNow()
        }
    }

    @Test
    fun inFlightReviewInterruptsImmediatelyOnModeSwitchToManualAndManualToAiReEvaluates(): Unit = runBlocking {
        val (server, executor) = startServer()
        val port = server.address.port
        val toolRuns = AtomicInteger(0)
        val mainRounds = AtomicInteger(0)
        val reviewStarted = CountDownLatch(1)
        val releaseSlowReview = CountDownLatch(1)
        val reviewCalls = AtomicInteger(0)
        val store = AgentSessionStore(dbPathProvider = { ":memory:" })

        server.createContext("/v1/chat/completions") { ex ->
            val raw = ex.requestBody.bufferedReader(Charsets.UTF_8).readText()
            val req = DsmJson.parseToJsonElement(raw) as JsonObject
            val isStream = (req["stream"] as? JsonPrimitive)?.booleanOrNull == true
            if (!isStream) {
                val n = reviewCalls.incrementAndGet()
                if (n == 1) {
                    reviewStarted.countDown()
                    // Hold slow review open; switching to MANUAL should interrupt immediately without waiting!
                    releaseSlowReview.await(10, TimeUnit.SECONDS)
                    writeJsonResponse(ex, 200, assistantTextResponseJson("""{"decision":"ALLOW","reason":"slow allow"}"""))
                } else {
                    writeJsonResponse(ex, 200, assistantTextResponseJson("""{"decision":"ALLOW","reason":"切换后立即审核通过"}"""))
                }
            } else {
                when (mainRounds.incrementAndGet()) {
                    1 -> writeJsonResponse(ex, 200, toolCallResponseJson("tc_slow", "uptime"))
                    2 -> writeJsonResponse(ex, 200, toolCallResponseJson("tc_reeval", "whoami"))
                    else -> writeJsonResponse(ex, 200, assistantTextResponseJson("完成"))
                }
            }
        }
        server.start()

        try {
            val service = DefaultDsmAgentService(
                authRepository = fakeAuth(),
                preferencesRepository = fakePrefs(
                    AiProviderConfig(baseUrl = "http://127.0.0.1:$port/v1", apiKey = "k", model = "m"),
                ),
                toolRegistry = DsmToolRegistry(listOf(fakeShellTool(toolRuns))),
                sessionStore = store,
            )
            service.setApprovalMode(AgentApprovalMode.AI_AUTO_REVIEW)
            service.sendMessage("检查系统状态")

            assertTrue(reviewStarted.await(5, TimeUnit.SECONDS), "Expected slow review request to start")
            // Switch to MANUAL while slow review is still in flight -> must transition to PENDING_APPROVAL right away!
            service.setApprovalMode(AgentApprovalMode.MANUAL)
            withTimeout(2_000L) {
                while (service.messages.value.lastOrNull()?.toolCalls?.firstOrNull { it.id == "tc_slow" }?.status != AgentToolCallStatus.PENDING_APPROVAL) {
                    delay(20)
                }
            }
            assertEquals(0, toolRuns.get(), "Interrupted review must never auto-execute")
            service.approveToolCall("tc_slow", true)

            // Next tool waits in MANUAL -> switching live to AI_AUTO_REVIEW must trigger immediate AI review & auto-run!
            withTimeout(5_000L) {
                while (service.messages.value.lastOrNull()?.toolCalls?.firstOrNull { it.id == "tc_reeval" }?.status != AgentToolCallStatus.PENDING_APPROVAL) {
                    delay(20)
                }
            }
            service.setApprovalMode(AgentApprovalMode.AI_AUTO_REVIEW)

            withTimeout(10_000L) {
                while (service.isBusy.value) delay(20)
            }

            assertEquals(2, toolRuns.get())
            val calls = service.messages.value.last { it.role == AgentRole.ASSISTANT }.toolCalls
            assertEquals(AgentToolApprovalSource.MANUAL, calls.first { it.id == "tc_slow" }.approvalSource)
            assertEquals(AgentToolApprovalSource.AI_AUTO_REVIEW, calls.first { it.id == "tc_reeval" }.approvalSource)
            assertEquals("切换后立即审核通过", calls.first { it.id == "tc_reeval" }.reviewReason)
        } finally {
            releaseSlowReview.countDown()
            store.close()
            server.stop(0)
            executor.shutdownNow()
        }
    }

    @Test
    fun fullAutoAndLiveModeSwitchAndImmediateSessionSwitchPersistWithoutRace(): Unit = runBlocking {
        val (server, executor) = startServer()
        val port = server.address.port
        val toolRuns = AtomicInteger(0)
        val mainRounds = AtomicInteger(0)
        val store = AgentSessionStore(dbPathProvider = { ":memory:" })

        server.createContext("/v1/chat/completions") { ex ->
            val raw = ex.requestBody.bufferedReader(Charsets.UTF_8).readText()
            val req = DsmJson.parseToJsonElement(raw) as JsonObject
            val isStream = (req["stream"] as? JsonPrimitive)?.booleanOrNull == true
            if (!isStream) {
                writeJsonResponse(
                    ex,
                    200,
                    assistantTextResponseJson("""{"decision":"ALLOW","reason":"safe"}"""),
                )
            } else {
                when (mainRounds.incrementAndGet()) {
                    1 -> writeJsonResponse(ex, 200, toolCallResponseJson("tc_live", "uptime"))
                    2 -> writeJsonResponse(ex, 200, assistantTextResponseJson("完成 1"))
                    3 -> writeJsonResponse(ex, 200, toolCallResponseJson("tc_full", "uname -a"))
                    else -> writeJsonResponse(ex, 200, assistantTextResponseJson("完成 2"))
                }
            }
        }
        server.start()

        try {
            val service = DefaultDsmAgentService(
                authRepository = fakeAuth(),
                preferencesRepository = fakePrefs(
                    AiProviderConfig(baseUrl = "http://127.0.0.1:$port/v1", apiKey = "k", model = "m"),
                ),
                toolRegistry = DsmToolRegistry(listOf(fakeShellTool(toolRuns))),
                sessionStore = store,
            )

            withTimeout(5_000L) {
                while (service.activeSessionId.value == null) delay(10)
            }
            val sessionAId = service.activeSessionId.value!!
            assertEquals(AgentApprovalMode.MANUAL, service.approvalMode.value)

            // Turn 1 in MANUAL: waits in PENDING_APPROVAL, then switching to FULL_AUTO unblocks immediately!
            service.sendMessage("看运行时间")
            withTimeout(10_000L) {
                while (service.messages.value.lastOrNull()?.toolCalls?.firstOrNull { it.id == "tc_live" }?.status != AgentToolCallStatus.PENDING_APPROVAL) {
                    delay(20)
                }
            }
            assertEquals(0, toolRuns.get())
            service.setApprovalMode(AgentApprovalMode.FULL_AUTO)

            withTimeout(10_000L) {
                while (service.isBusy.value) delay(20)
            }
            assertEquals(1, toolRuns.get())
            val tcLive = service.messages.value.last { it.role == AgentRole.ASSISTANT }.toolCalls.single()
            assertEquals(AgentToolCallStatus.SUCCEEDED, tcLive.status)
            assertEquals(AgentToolApprovalSource.FULL_AUTO, tcLive.approvalSource)

            // Turn 2 already in FULL_AUTO: executes without waiting or calling reviewer
            service.sendMessage("看内核版本")
            withTimeout(10_000L) {
                while (service.isBusy.value || toolRuns.get() < 2) delay(20)
            }
            assertEquals(2, toolRuns.get())

            // Create new session B: defaults safely to MANUAL
            service.createNewSession()
            withTimeout(5_000L) {
                while (service.activeSessionId.value == sessionAId) delay(10)
            }
            val sessionBId = service.activeSessionId.value!!
            assertEquals(AgentApprovalMode.MANUAL, service.approvalMode.value)

            // Switch B to AI_AUTO_REVIEW and IMMEDIATELY select session A (zero sleep!) -> B's mode must NOT be lost!
            service.setApprovalMode(AgentApprovalMode.AI_AUTO_REVIEW)
            service.selectSession(sessionAId)
            withTimeout(5_000L) {
                while (service.activeSessionId.value != sessionAId) delay(10)
            }
            assertEquals(AgentApprovalMode.FULL_AUTO, service.approvalMode.value)

            service.selectSession(sessionBId)
            withTimeout(5_000L) {
                while (service.activeSessionId.value != sessionBId) delay(10)
            }
            assertEquals(AgentApprovalMode.AI_AUTO_REVIEW, service.approvalMode.value)
            assertFalse(service.isBusy.value)
            assertNotNull(store.loadSession("default", sessionAId))
        } finally {
            store.close()
            server.stop(0)
            executor.shutdownNow()
        }
    }
}
