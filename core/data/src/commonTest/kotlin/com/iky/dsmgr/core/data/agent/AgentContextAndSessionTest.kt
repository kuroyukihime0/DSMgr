package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.model.AgentMessage
import com.iky.dsmgr.core.model.AgentRole
import com.iky.dsmgr.core.model.AgentSessionStats
import com.iky.dsmgr.core.model.AgentToolCallRecord
import com.iky.dsmgr.core.model.AgentToolCallStatus
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.AiProviderConfig
import com.iky.dsmgr.core.model.DEFAULT_AGENT_CONTEXT_WINDOW_TOKENS
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AgentContextAndSessionTest {

    @Test
    fun defaultContextWindowIs272kAndClampedSafely() {
        val defaultCfg = AiProviderConfig()
        assertEquals(272_000, defaultCfg.contextWindowTokens)
        assertEquals(DEFAULT_AGENT_CONTEXT_WINDOW_TOKENS, defaultCfg.effectiveContextWindowTokens)

        assertEquals(8_192, AiProviderConfig(contextWindowTokens = 100).effectiveContextWindowTokens)
        assertEquals(4_000_000, AiProviderConfig(contextWindowTokens = 9_999_999).effectiveContextWindowTokens)
    }

    @Test
    fun oversizedSingleToolOutputRespects50PercentBudgetForMixedCjkAndAscii() {
        // Mixed CJK head/tail + dense ASCII middle to stress token-budget scanning.
        val mixedLog = buildString {
            appendLine("开头标识_HEAD_START")
            repeat(5_000) { append("群晖硬盘健康检测日志与容器异常堆栈信息") }
            repeat(8_000) { idx -> appendLine("2026-12-04 18:00:00 [INFO] container log line $idx") }
            repeat(5_000) { append("结尾标识关键堆栈错误详情") }
            appendLine("结尾标识_TAIL_END")
        }
        val window = 32_000
        val maxBudget = (window * AgentContextManager.SINGLE_TOOL_OUTPUT_MAX_RATIO).toInt()
        val trimmed = AgentContextManager.trimSingleToolOutput(
            rawOutput = mixedLog,
            contextWindowTokens = window,
        )
        assertTrue(trimmed.length < mixedLog.length)
        assertTrue(trimmed.contains("开头标识_HEAD_START"))
        assertTrue(trimmed.contains("结尾标识_TAIL_END"))
        assertTrue(trimmed.contains("输出已自动精简"))
        assertTrue(trimmed.contains("50%"))
        assertTrue(AgentContextManager.estimateTextTokens(trimmed) <= maxBudget)
    }

    @Test
    fun microCompactionFoldsOnlyOlderToolOutputs() {
        val bigToolContent = "X".repeat(3_000)
        val history = mutableListOf(
            buildJsonObject { put("role", "system"); put("content", "sys") },
            buildJsonObject { put("role", "user"); put("content", "turn 1") },
            buildJsonObject { put("role", "tool"); put("tool_call_id", "t1"); put("content", bigToolContent) },
            buildJsonObject { put("role", "assistant"); put("content", "ans 1") },
            buildJsonObject { put("role", "user"); put("content", "turn 2") },
            buildJsonObject { put("role", "tool"); put("tool_call_id", "t2"); put("content", bigToolContent) },
            buildJsonObject { put("role", "assistant"); put("content", "ans 2") },
            buildJsonObject { put("role", "user"); put("content", "turn 3") },
            buildJsonObject { put("role", "tool"); put("tool_call_id", "t3"); put("content", bigToolContent) },
        )

        val saved = AgentContextManager.microCompactOldToolResults(history, keepRecentUserTurns = 2)
        assertTrue(saved > 0)

        val oldTool = (history[2]["content"] as JsonPrimitive).contentOrNull.orEmpty()
        val recentTool2 = (history[5]["content"] as JsonPrimitive).contentOrNull.orEmpty()
        val recentTool3 = (history[8]["content"] as JsonPrimitive).contentOrNull.orEmpty()

        assertTrue(oldTool.contains("较早步骤工具输出已折叠"))
        assertEquals(bigToolContent, recentTool2)
        assertEquals(bigToolContent, recentTool3)
    }

    @Test
    fun singleTurnMultiToolFallbackFoldsEarlierToolCallsInSameTurn() {
        val bigToolContent = "Y".repeat(3_000)
        val dummyCalls = buildJsonArray { add(buildJsonObject { put("id", "c1") }) }
        val history = mutableListOf(
            buildJsonObject { put("role", "system"); put("content", "sys") },
            buildJsonObject { put("role", "user"); put("content", "inspect everything") },
            buildJsonObject { put("role", "assistant"); put("tool_calls", dummyCalls) },
            buildJsonObject { put("role", "tool"); put("tool_call_id", "c1"); put("content", bigToolContent) },
            buildJsonObject { put("role", "assistant"); put("tool_calls", dummyCalls) },
            buildJsonObject { put("role", "tool"); put("tool_call_id", "c2"); put("content", bigToolContent) },
        )

        val saved = AgentContextManager.microCompactCurrentTurnToolResults(history)
        assertTrue(saved > 0)
        assertTrue((history[3]["content"] as JsonPrimitive).contentOrNull.orEmpty().contains("较早步骤工具输出已折叠"))
        assertEquals(bigToolContent, (history[5]["content"] as JsonPrimitive).contentOrNull)
    }

    @Test
    fun compactionSplitSkipsReSummarizingExistingSummaryWithSingleRealTurn() {
        val history = listOf(
            buildJsonObject { put("role", "system"); put("content", "sys") },
            buildJsonObject { put("role", "user"); put("content", "${AgentContextManager.SUMMARY_OPEN_TAG}\nold\n</conversation_summary>") },
            buildJsonObject { put("role", "assistant"); put("content", "ack") },
            buildJsonObject { put("role", "user"); put("content", "only one real turn") },
            buildJsonObject { put("role", "assistant"); put("content", "answer") },
        )
        assertNull(
            AgentContextManager.selectCompactionSplit(
                history = history,
                keepRecentTokenBudget = 500,
                minRecentUserTurns = 1,
            ),
        )
    }

    @Test
    fun nasPathValidationBlocksTraversalAndTopLevelDeletes() {
        assertNotNull(validateNasAbsolutePath("/", minSegments = 2))
        assertNotNull(validateNasAbsolutePath("/docker", minSegments = 2))
        assertNotNull(validateNasAbsolutePath("//docker", minSegments = 2))
        assertNotNull(validateNasAbsolutePath("/docker/sub/..", minSegments = 2))
        assertNotNull(validateNasAbsolutePath("/docker/.", minSegments = 2))
        assertNull(validateNasAbsolutePath("/docker/app/config.yml", minSegments = 2))
        assertNull(validateNasAbsolutePath("/docker", minSegments = 1))
    }

    @Test
    fun sqliteSessionStoreSupportsUnlimitedSessionsSanitizationAndSearch() = runTest {
        val store = AgentSessionStore(dbPathProvider = { ":memory:" })
        try {
            // Verify > 30 sessions are preserved without arbitrary cap
            for (i in 1..35) {
                val s = PersistedAgentSession(
                    id = "s_$i",
                    title = if (i == 12) "排查 Nginx 502 报错" else "常规巡检 #$i",
                    createdAtEpochMs = i * 1_000L,
                    updatedAtEpochMs = i * 1_000L,
                    uiMessages = listOf(
                        AgentMessage(
                            id = "u_$i",
                            role = AgentRole.USER,
                            text = if (i == 12) "帮我看下 nginx 为什么 502" else "检查硬盘温度",
                            createdAtEpochMs = i * 1_000L,
                        ),
                        AgentMessage(
                            id = "a_$i",
                            role = AgentRole.ASSISTANT,
                            text = if (i == 12) "上游容器 php-fpm 未启动导致 502 Bad Gateway" else "所有硬盘温度正常 36°C",
                            isRunning = true,
                            toolCalls = listOf(
                                AgentToolCallRecord(
                                    id = "tc_$i",
                                    toolName = "get_container_logs",
                                    displayTitle = "查看容器日志",
                                    argumentsSummary = "nginx",
                                    argumentsPreview = "{}",
                                    risk = AgentToolRisk.READ_ONLY,
                                    status = AgentToolCallStatus.RUNNING,
                                    resultText = if (i == 12) "Z".repeat(10_000) else "ok",
                                ),
                            ),
                            createdAtEpochMs = i * 1_000L + 500L,
                        ),
                    ),
                )
                store.saveSession("nas_1", s, estimatedTokens = 1_500, markAsActive = (i == 35))
            }

            val index = store.loadIndex("nas_1")
            assertEquals("s_35", index.activeSessionId)
            assertEquals(35, index.sessions.size)

            // Verify sanitization on persisted session
            val loaded12 = store.loadSession("nas_1", "s_12")
            assertNotNull(loaded12)
            val asst = loaded12.uiMessages.last()
            assertEquals(false, asst.isRunning)
            assertEquals(AgentToolCallStatus.CANCELLED, asst.toolCalls.first().status)
            assertTrue((asst.toolCalls.first().resultText?.length ?: 0) < 9_000)

            // Verify cross-session search with multi-keyword AND matching (title + body) & snippet extraction
            val hits = store.searchSessions("nas_1", "报错 php-fpm")
            assertEquals(1, hits.size)
            assertEquals("s_12", hits.first().id)
            assertTrue(hits.first().matchedSnippet.orEmpty().contains("php-fpm"))

            // Verify cascade delete removes session and search hits
            store.deleteSession("nas_1", "s_12")
            assertNull(store.loadSession("nas_1", "s_12"))
            assertEquals(0, store.searchSessions("nas_1", "php-fpm").size)
        } finally {
            store.close()
        }
    }

    @Test
    fun repairLlmHistoryDropsOrphanedToolsAndUnclosedToolCalls() {
        val tc1 = buildJsonArray {
            add(buildJsonObject { put("id", "call_1") })
            add(buildJsonObject { put("id", "call_2") })
        }
        val tc2 = buildJsonArray {
            add(buildJsonObject { put("id", "call_3") })
        }
        val broken = listOf(
            buildJsonObject { put("role", "system"); put("content", "sys") },
            buildJsonObject { put("role", "tool"); put("tool_call_id", "orphan"); put("content", "stale") },
            buildJsonObject { put("role", "user"); put("content", "q1") },
            buildJsonObject { put("role", "assistant"); put("tool_calls", tc2) },
            buildJsonObject { put("role", "tool"); put("tool_call_id", "call_3"); put("content", "ok3") },
            buildJsonObject { put("role", "assistant"); put("content", "a1") },
            buildJsonObject { put("role", "user"); put("content", "q2") },
            // Unclosed tool_calls: expects call_1 & call_2, only call_1 present
            buildJsonObject { put("role", "assistant"); put("tool_calls", tc1) },
            buildJsonObject { put("role", "tool"); put("tool_call_id", "call_1"); put("content", "partial") },
        )
        val repaired = AgentSessionStore.repairLlmHistory(broken)
        assertEquals(6, repaired.size)
        assertEquals("system", (repaired[0]["role"] as JsonPrimitive).contentOrNull)
        assertEquals("user", (repaired[1]["role"] as JsonPrimitive).contentOrNull)
        assertEquals("assistant", (repaired[2]["role"] as JsonPrimitive).contentOrNull)
        assertEquals("tool", (repaired[3]["role"] as JsonPrimitive).contentOrNull)
        assertEquals("assistant", (repaired[4]["role"] as JsonPrimitive).contentOrNull)
        assertEquals("user", (repaired[5]["role"] as JsonPrimitive).contentOrNull)
    }

    @Test
    fun sseAccumulatorParsesStreamedTextToolCallsAndCacheUsage() {
        val acc = OpenAiSseAccumulator()
        val d1 = acc.acceptDataPayload("""{"choices":[{"delta":{"content":"正在"}}]}""")
        assertEquals("正在", d1.textDelta)
        assertTrue(d1.hasAnyOutput)
        val d2 = acc.acceptDataPayload("""{"choices":[{"delta":{"content":"检查"}}]}""")
        assertEquals("检查", d2.textDelta)
        assertTrue(d2.hasAnyOutput)
        val d3 = acc.acceptDataPayload("""{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_w1","type":"function","function":{"name":"wait_","arguments":"{\"sec"}}]}}]}""")
        assertNull(d3.textDelta)
        assertTrue(d3.hasAnyOutput)
        acc.acceptDataPayload("""{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"name":"seconds","arguments":"onds\":20}"}}]}}]}""")
        acc.acceptDataPayload("""{"choices":[],"usage":{"prompt_tokens":10000,"completion_tokens":450,"prompt_tokens_details":{"cached_tokens":6500}}}""")
        acc.acceptDataPayload("[DONE]")

        val reply = acc.buildResult { "gen_1" }
        assertEquals("正在检查", reply.content)
        assertEquals(1, reply.toolCalls.size)
        assertEquals("call_w1", reply.toolCalls[0].id)
        assertEquals("wait_seconds", reply.toolCalls[0].name)
        assertEquals("""{"seconds":20}""", reply.toolCalls[0].argumentsJson)
        assertNotNull(reply.usage)
        assertEquals(10_000, reply.usage?.promptTokens)
        assertEquals(450, reply.usage?.completionTokens)
        assertEquals(6_500, reply.usage?.cachedTokens)
        assertTrue(acc.currentOutputForSpeedEstimate.length > reply.content.length)
    }

    @Test
    fun sseAccumulatorHandlesMissingToolIndexAndMidStreamErrors() {
        val acc = OpenAiSseAccumulator()
        acc.acceptDataPayload("""{"choices":[{"delta":{"tool_calls":[{"id":"call_a","function":{"name":"wait_seconds","arguments":"{\"sec"}}]}}]}""")
        acc.acceptDataPayload("""{"choices":[{"delta":{"tool_calls":[{"function":{"arguments":"onds\":10}"}}]}}]}""")
        acc.acceptDataPayload("""{"choices":[{"delta":{"tool_calls":[{"id":"call_b","function":{"name":"get_system_info","arguments":"{}"}}]}}]}""")

        val reply = acc.buildResult { "gen_fallback" }
        assertEquals(2, reply.toolCalls.size)
        assertEquals("call_a", reply.toolCalls[0].id)
        assertEquals("""{"seconds":10}""", reply.toolCalls[0].argumentsJson)
        assertEquals("call_b", reply.toolCalls[1].id)
        assertEquals("get_system_info", reply.toolCalls[1].name)

        val errAcc = OpenAiSseAccumulator()
        errAcc.acceptDataPayload("""{"error":{"message":"rate limit exceeded"}}""")
        assertEquals("rate limit exceeded", errAcc.streamErrorMessage)
    }

    @Test
    fun jsonIntOrNullAcceptsIntegerValuedFloats() {
        val obj = buildJsonObject {
            put("intVal", 15)
            put("floatIntVal", 20.0)
            put("strVal", "30")
            put("fractionalVal", 12.5)
        }
        assertEquals(15, obj.intOrNull("intVal"))
        assertEquals(20, obj.intOrNull("floatIntVal"))
        assertEquals(30, obj.intOrNull("strVal"))
        assertNull(obj.intOrNull("fractionalVal"))
    }

    @Test
    fun agentMessageHasPartialProgressDistinguishesRetryVsContinue() {
        val zeroProgress = AgentMessage(
            id = "a1",
            role = AgentRole.ASSISTANT,
            text = "",
            isInterrupted = true,
            errorText = "HTTP 502",
        )
        assertEquals(false, zeroProgress.hasPartialProgress)

        val partialText = AgentMessage(
            id = "a2",
            role = AgentRole.ASSISTANT,
            text = "正在分析日志...",
            isInterrupted = true,
            errorText = "Socket closed",
        )
        assertTrue(partialText.hasPartialProgress)

        val completedTool = AgentMessage(
            id = "a3",
            role = AgentRole.ASSISTANT,
            text = "",
            toolCalls = listOf(
                AgentToolCallRecord(
                    id = "tc1",
                    toolName = "list_containers",
                    displayTitle = "List containers",
                    argumentsSummary = "",
                    argumentsPreview = "{}",
                    risk = AgentToolRisk.READ_ONLY,
                    status = AgentToolCallStatus.SUCCEEDED,
                    resultText = "ok",
                ),
            ),
            isInterrupted = true,
            errorText = "Rate limit",
        )
        assertTrue(completedTool.hasPartialProgress)

        val rejectedTool = completedTool.copy(
            id = "a4",
            toolCalls = listOf(completedTool.toolCalls.first().copy(status = AgentToolCallStatus.REJECTED)),
        )
        assertTrue(rejectedTool.hasPartialProgress)
    }

    @Test
    fun sqlitePersistsInterruptedFlagAndClosesTrailingToolHistory() = runTest {
        val store = AgentSessionStore(dbPathProvider = { ":memory:" })
        try {
            val s = PersistedAgentSession(
                id = "s_interrupted",
                title = "中断恢复测试",
                createdAtEpochMs = 1_000L,
                updatedAtEpochMs = 2_000L,
                uiMessages = listOf(
                    AgentMessage(id = "u1", role = AgentRole.USER, text = "检查容器", createdAtEpochMs = 1_000L),
                    AgentMessage(id = "a1", role = AgentRole.ASSISTANT, text = "", isRunning = true, createdAtEpochMs = 1_500L),
                ),
                llmHistory = listOf(
                    buildJsonObject { put("role", "user"); put("content", "检查容器") },
                ),
            )
            store.saveSession("nas_1", s, estimatedTokens = 100, markAsActive = true)
            val loaded = store.loadSession("nas_1", "s_interrupted")
            assertNotNull(loaded)
            val asst = loaded.uiMessages.last()
            assertEquals(false, asst.isRunning)
            assertEquals(true, asst.isInterrupted)
            assertEquals(0, loaded.llmHistory.size)
        } finally {
            store.close()
        }
    }

    @Test
    fun sqlitePersistsSessionStatsAndCacheHitRate() = runTest {
        val store = AgentSessionStore(dbPathProvider = { ":memory:" })
        try {
            val stats = AgentSessionStats(
                requestRounds = 4,
                lastInputTokens = 8_000,
                lastOutputTokens = 320,
                lastCachedTokens = 4_800,
                totalInputTokens = 20_000L,
                totalOutputTokens = 1_100L,
                totalCachedTokens = 12_000L,
                usageReportedByApi = true,
                toolCallCounts = mapOf("wait_seconds" to 1, "get_container_logs" to 2),
            )
            assertEquals(0.6f, stats.cacheHitRate)
            val s = PersistedAgentSession(
                id = "s_stats",
                title = "容器重启巡检",
                createdAtEpochMs = 1_000L,
                updatedAtEpochMs = 2_000L,
                stats = stats,
            )
            store.saveSession("nas_1", s, estimatedTokens = 8_000, markAsActive = true)
            val loaded = store.loadSession("nas_1", "s_stats")
            assertNotNull(loaded)
            assertEquals(4, loaded.stats.requestRounds)
            assertEquals(12_000L, loaded.stats.totalCachedTokens)
            assertEquals(2, loaded.stats.toolCallCounts["get_container_logs"])
            assertEquals(1, loaded.stats.toolCallCounts["wait_seconds"])
        } finally {
            store.close()
        }
    }

    @Test
    fun sqlitePersistsShellCommandTextAndDescriptionWithLegacyCompatibility() = runTest {
        val store = AgentSessionStore(dbPathProvider = { ":memory:" })
        try {
            val session = PersistedAgentSession(
                id = "s_shell_cmd",
                title = "容器日志排查",
                createdAtEpochMs = 1_000L,
                updatedAtEpochMs = 2_000L,
                uiMessages = listOf(
                    AgentMessage(
                        id = "a_1",
                        role = AgentRole.ASSISTANT,
                        toolCalls = listOf(
                            AgentToolCallRecord(
                                id = "tc_1",
                                toolName = "exec_container_shell",
                                displayTitle = "容器 Shell 执行命令",
                                argumentsSummary = "在容器 movie-pilot-v2-3001 中执行命令",
                                argumentsPreview = "容器: movie-pilot-v2-3001\n入口: /bin/sh\n命令: ls /config/logs",
                                risk = AgentToolRisk.DANGEROUS,
                                status = AgentToolCallStatus.SUCCEEDED,
                                resultText = "Exit code: 0\nmoviepilot.log",
                                commandText = "ls /config/logs",
                                commandDescription = "查看日志目录文件列表",
                            ),
                        ),
                    ),
                ),
            )
            store.saveSession("nas_1", session, estimatedTokens = 120, markAsActive = true)
            val loaded = store.loadSession("nas_1", "s_shell_cmd")
            assertNotNull(loaded)
            val rec = loaded.uiMessages.first().toolCalls.first()
            assertEquals("ls /config/logs", rec.commandText)
            assertEquals("查看日志目录文件列表", rec.commandDescription)

            // Searchable index includes both commandDescription and commandText
            val hits = store.searchSessions("nas_1", "/config/logs")
            assertTrue(hits.any { it.id == "s_shell_cmd" })

            // Legacy JSON without commandText / commandDescription deserializes cleanly with null defaults
            val legacyJson = """
                {
                  "id": "tc_legacy",
                  "toolName": "exec_container_shell",
                  "displayTitle": "容器 Shell 执行命令",
                  "argumentsSummary": "在容器 nginx 中执行命令",
                  "argumentsPreview": "容器: nginx\n入口: /bin/sh\n命令: nginx -t",
                  "risk": "DANGEROUS",
                  "status": "SUCCEEDED",
                  "resultText": "Exit code: 0"
                }
            """.trimIndent()
            val legacy = com.iky.dsmgr.core.network.DsmJson.decodeFromString(AgentToolCallRecord.serializer(), legacyJson)
            assertNull(legacy.commandText)
            assertNull(legacy.commandDescription)
        } finally {
            store.close()
        }
    }
}
