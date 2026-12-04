package com.iky.dsmgr.core.data.agent

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

fun formatAgentTokenCount(tokens: Int): String = when {
    tokens >= 1_000_000 -> "${((tokens / 10_000) / 100.0)}M"
    tokens >= 10_000 -> "${tokens / 1_000}k"
    tokens >= 1_000 -> {
        val tenths = (tokens * 10) / 1_000
        if (tenths % 10 == 0) "${tenths / 10}k" else "${tenths / 10}.${tenths % 10}k"
    }
    else -> "$tokens"
}

internal object AgentContextManager {
    /**
     * Trigger automatic compaction once estimated context usage exceeds 80% of the configured window.
     */
    const val AUTO_COMPACT_THRESHOLD_RATIO: Double = 0.80

    /**
     * Target budget ratio for recent turns kept verbatim during compaction.
     */
    const val KEEP_RECENT_BUDGET_RATIO: Double = 0.25

    /**
     * Maximum single tool output share of the configured context window (50%).
     */
    const val SINGLE_TOOL_OUTPUT_MAX_RATIO: Double = 0.50

    const val SUMMARY_OPEN_TAG: String = "<conversation_summary>"
    private const val FOLDED_TOOL_PREFIX: String = "[DSMGR_FOLDED_TOOL_OUTPUT]\n"
    private const val OLD_TOOL_FOLD_CHAR_THRESHOLD: Int = 1_200
    private const val OLD_TOOL_FOLD_KEEP_HEAD_CHARS: Int = 420
    private const val OLD_TOOL_FOLD_KEEP_TAIL_CHARS: Int = 180

    private fun charTokenCost(ch: Char): Double = if (ch.code <= 0x7F) (1.0 / 3.6) else (1.0 / 1.5)

    /**
     * Conservative cross-platform token estimator for mixed English/code + CJK text.
     * - ASCII characters: ~3.6 chars/token
     * - Non-ASCII (CJK, emoji, etc.): ~1.5 chars/token
     */
    fun estimateTextTokens(text: String): Int {
        if (text.isEmpty()) return 0
        var cost = 0.0
        for (ch in text) {
            cost += charTokenCost(ch)
        }
        return cost.toInt().coerceAtLeast(1)
    }

    fun estimateMessageTokens(message: JsonObject): Int {
        var total = 8
        val content = (message["content"] as? JsonPrimitive)?.contentOrNull
        if (!content.isNullOrEmpty()) {
            total += estimateTextTokens(content)
        }
        val toolCalls = message["tool_calls"] as? JsonArray
        if (toolCalls != null && toolCalls.isNotEmpty()) {
            total += estimateTextTokens(toolCalls.toString())
        }
        return total
    }

    fun estimateHistoryTokens(
        history: List<JsonObject>,
        toolsOverheadTokens: Int = 0,
    ): Int {
        if (history.isEmpty()) return 0
        var total = toolsOverheadTokens.coerceAtLeast(0)
        for (msg in history) {
            total += estimateMessageTokens(msg)
        }
        return total
    }

    fun formatTokenCount(tokens: Int): String = formatAgentTokenCount(tokens)

    /**
     * Trims an oversized single tool result when it exceeds 50% of [contextWindowTokens].
     * Scans head and tail strictly by per-character token cost (60% head / 40% tail of the budget)
     * so mixed CJK/ASCII payloads never overshoot the budget, and inserts an explicit annotation.
     */
    fun trimSingleToolOutput(
        rawOutput: String,
        contextWindowTokens: Int,
    ): String {
        val window = contextWindowTokens.coerceAtLeast(8_192)
        val maxToolTokens = (window * SINGLE_TOOL_OUTPUT_MAX_RATIO).toInt().coerceAtLeast(2_000)

        val estimatedTokens = estimateTextTokens(rawOutput)
        if (estimatedTokens <= maxToolTokens) return rawOutput

        val annotationReserveTokens = 140
        val usableTokens = (maxToolTokens - annotationReserveTokens).coerceAtLeast(600)
        val headTokenBudget = usableTokens * 0.60
        val tailTokenBudget = usableTokens * 0.40

        var headEnd = 0
        var headCost = 0.0
        while (headEnd < rawOutput.length) {
            val nextCost = headCost + charTokenCost(rawOutput[headEnd])
            if (nextCost > headTokenBudget) break
            headCost = nextCost
            headEnd++
        }

        var tailStart = rawOutput.length
        var tailCost = 0.0
        while (tailStart > headEnd) {
            val nextCost = tailCost + charTokenCost(rawOutput[tailStart - 1])
            if (nextCost > tailTokenBudget) break
            tailCost = nextCost
            tailStart--
        }

        if (headEnd > 0 && rawOutput[headEnd - 1].isHighSurrogate()) headEnd--
        if (tailStart < rawOutput.length && rawOutput[tailStart].isLowSurrogate()) tailStart++
        if (headEnd >= tailStart) return rawOutput

        val omittedChars = (tailStart - headEnd).coerceAtLeast(0)
        val annotation = buildString {
            append("\n\n... [输出已自动精简：原始内容约 ")
            append(formatTokenCount(estimatedTokens))
            append(" tokens（")
            append(rawOutput.length)
            append(" 字符），超出单次工具结果预算（当前上下文窗口 ")
            append(formatTokenCount(window))
            append(" 的 50% = ")
            append(formatTokenCount(maxToolTokens))
            append(" tokens）。已在预算内保留开头与结尾关键内容，省略中间约 ")
            append(omittedChars)
            append(" 字符；如需完整细节请缩小查询范围] ...\n\n")
        }
        return rawOutput.substring(0, headEnd) + annotation + rawOutput.substring(tailStart)
    }

    /**
     * Stage 1 (Micro-compaction): folds large role="tool" outputs from older turns (strictly before
     * the last [keepRecentUserTurns] user messages) without needing an LLM call.
     */
    fun microCompactOldToolResults(
        history: MutableList<JsonObject>,
        keepRecentUserTurns: Int = 2,
    ): Int {
        val userIndices = history.indices.filter { idx ->
            (history[idx]["role"] as? JsonPrimitive)?.contentOrNull == "user"
        }
        if (userIndices.size <= keepRecentUserTurns) return 0
        val cutoffIndex = userIndices[userIndices.size - keepRecentUserTurns]
        return foldToolResultsBefore(history, cutoffIndex)
    }

    /**
     * Fallback micro-compaction for a single long turn with many consecutive tool-calling steps:
     * folds large role="tool" outputs strictly before the most recent assistant(tool_calls) step.
     */
    fun microCompactCurrentTurnToolResults(history: MutableList<JsonObject>): Int {
        val lastToolCallAssistantIdx = history.indexOfLast { msg ->
            (msg["role"] as? JsonPrimitive)?.contentOrNull == "assistant" &&
                (msg["tool_calls"] as? JsonArray)?.isNotEmpty() == true
        }
        if (lastToolCallAssistantIdx <= 1) return 0
        return foldToolResultsBefore(history, lastToolCallAssistantIdx)
    }

    private fun foldToolResultsBefore(
        history: MutableList<JsonObject>,
        exclusiveEndIndex: Int,
    ): Int {
        var savedTokens = 0
        for (i in 0 until exclusiveEndIndex.coerceAtMost(history.size)) {
            val msg = history[i]
            val role = (msg["role"] as? JsonPrimitive)?.contentOrNull
            if (role != "tool") continue
            val content = (msg["content"] as? JsonPrimitive)?.contentOrNull ?: continue
            if (content.length <= OLD_TOOL_FOLD_CHAR_THRESHOLD) continue
            if (content.startsWith(FOLDED_TOOL_PREFIX)) continue

            val beforeTokens = estimateTextTokens(content)
            val folded = buildString {
                append(FOLDED_TOOL_PREFIX)
                append(content.take(OLD_TOOL_FOLD_KEEP_HEAD_CHARS))
                append("\n... [较早步骤工具输出已折叠，原长 ")
                append(content.length)
                append(" 字符] ...\n")
                append(content.takeLast(OLD_TOOL_FOLD_KEEP_TAIL_CHARS))
            }
            val afterTokens = estimateTextTokens(folded)
            if (afterTokens < beforeTokens) {
                history[i] = buildJsonObject {
                    msg.forEach { (k, v) ->
                        if (k == "content") put("content", folded) else put(k, v)
                    }
                }
                savedTokens += (beforeTokens - afterTokens)
            }
        }
        return savedTokens
    }

    fun isSummaryMessage(message: JsonObject): Boolean {
        val role = (message["role"] as? JsonPrimitive)?.contentOrNull
        val content = (message["content"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        return role == "user" && content.trimStart().startsWith(SUMMARY_OPEN_TAG)
    }

    /**
     * Splits history (excluding index 0 system prompt) into:
     * - [first]: older messages to summarize
     * - [second]: recent messages to keep verbatim (aligned to a clean role="user" turn boundary)
     *
     * Returns null if there are not enough real conversation turns to compact (e.g. only an existing
     * summary plus one recent turn).
     */
    fun selectCompactionSplit(
        history: List<JsonObject>,
        keepRecentTokenBudget: Int,
        minRecentUserTurns: Int = 1,
    ): Pair<List<JsonObject>, List<JsonObject>>? {
        if (history.size <= 3) return null
        val startIdx = if ((history.firstOrNull()?.get("role") as? JsonPrimitive)?.contentOrNull == "system") 1 else 0
        val body = history.subList(startIdx, history.size)
        val userPositions = body.indices.filter { idx ->
            (body[idx]["role"] as? JsonPrimitive)?.contentOrNull == "user"
        }
        if (userPositions.size <= minRecentUserTurns) return null

        // Avoid pointlessly re-summarizing [existing_summary + ack] when only minRecentUserTurns real turns remain.
        val realUserPositions = userPositions.filter { idx -> !isSummaryMessage(body[idx]) }
        if (realUserPositions.size <= minRecentUserTurns) return null

        var splitBodyIdx = userPositions[userPositions.size - minRecentUserTurns]
        var keptTokens = 0
        for (i in splitBodyIdx until body.size) {
            keptTokens += estimateMessageTokens(body[i])
        }

        var turnPtr = userPositions.size - minRecentUserTurns - 1
        while (turnPtr >= 1) {
            val candidateStart = userPositions[turnPtr]
            if (isSummaryMessage(body[candidateStart])) break
            var turnTokens = 0
            for (i in candidateStart until splitBodyIdx) {
                turnTokens += estimateMessageTokens(body[i])
            }
            if (keptTokens + turnTokens <= keepRecentTokenBudget) {
                splitBodyIdx = candidateStart
                keptTokens += turnTokens
                turnPtr--
            } else {
                break
            }
        }

        if (splitBodyIdx <= 0) return null
        val toSummarize = body.subList(0, splitBodyIdx).toList()
        val toKeep = body.subList(splitBodyIdx, body.size).toList()
        // Never re-summarize if the slice to summarize contains only a prior summary pair.
        val hasRealContentToSummarize = toSummarize.any { msg ->
            (msg["role"] as? JsonPrimitive)?.contentOrNull == "user" && !isSummaryMessage(msg)
        }
        if (!hasRealContentToSummarize) return null
        return toSummarize to toKeep
    }

    fun renderTranscriptForSummary(
        messages: List<JsonObject>,
        maxChars: Int = 36_000,
    ): String = buildString {
        for (msg in messages) {
            val role = (msg["role"] as? JsonPrimitive)?.contentOrNull ?: "unknown"
            val content = (msg["content"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val snippet = when (role) {
                "tool" -> content.take(800)
                else -> content.take(2_000)
            }
            val line = "[$role] ${snippet.ifBlank { "(tool_calls)" }}\n"
            if (length + line.length > maxChars) {
                append("... [earlier transcript truncated]\n")
                break
            }
            append(line)
        }
    }.trim()

    fun buildFallbackSummary(messages: List<JsonObject>): String = buildString {
        appendLine("较早对话要点（自动降级摘要）：")
        var userCount = 0
        var toolCount = 0
        val recentUserPrompts = mutableListOf<String>()
        for (msg in messages) {
            val role = (msg["role"] as? JsonPrimitive)?.contentOrNull
            val content = (msg["content"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
            when (role) {
                "user" -> {
                    if (!isSummaryMessage(msg)) {
                        userCount++
                        if (content.isNotBlank()) recentUserPrompts.add(content.take(160))
                    }
                }
                "tool" -> toolCount++
            }
        }
        appendLine("- 已压缩 $userCount 轮用户请求与 $toolCount 次工具调用。")
        if (recentUserPrompts.isNotEmpty()) {
            appendLine("- 涉及的主要问题：")
            recentUserPrompts.takeLast(6).forEach { p ->
                appendLine("  - $p")
            }
        }
    }.trim()
}
