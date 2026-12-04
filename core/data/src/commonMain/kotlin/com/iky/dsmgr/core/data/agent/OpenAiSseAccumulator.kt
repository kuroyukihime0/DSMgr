package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.network.DsmJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

internal data class OpenAiUsageInfo(
    val promptTokens: Int,
    val completionTokens: Int,
    val cachedTokens: Int = 0,
)

internal data class StreamedToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
)

internal data class StreamedAssistantReply(
    val content: String,
    val toolCalls: List<StreamedToolCall>,
    val assistantMessageJson: JsonObject,
    val usage: OpenAiUsageInfo?,
)

internal data class SseChunkDelta(
    val textDelta: String? = null,
    val hasAnyOutput: Boolean = false,
)

/**
 * Incrementally parses OpenAI-compatible Server-Sent Events (`data: {...}`) chunks,
 * accumulating streamed text deltas, fragmented tool calls, mid-stream errors, and final token/cache usage.
 */
internal class OpenAiSseAccumulator {
    private val contentBuf = StringBuilder()
    private val outputSampleBuf = StringBuilder()

    private class PartialToolCall {
        var id: String = ""
        val nameBuf = StringBuilder()
        val argsBuf = StringBuilder()
    }

    private val toolCallsByIndex = LinkedHashMap<Int, PartialToolCall>()
    var latestUsage: OpenAiUsageInfo? = null
        private set
    var streamErrorMessage: String? = null
        private set

    val currentContent: String
        get() = contentBuf.toString()

    /**
     * Combined generated output text (content + reasoning + streamed tool_calls fragments)
     * used for live tok/s estimation during streaming.
     */
    val currentOutputForSpeedEstimate: String
        get() = outputSampleBuf.toString()

    /**
     * Feeds a single SSE payload (after stripping the leading `data:`).
     */
    fun acceptDataPayload(rawPayload: String): SseChunkDelta {
        val payload = rawPayload.trim()
        if (payload.isEmpty() || payload == "[DONE]") return SseChunkDelta()
        val root = runCatching { DsmJson.parseToJsonElement(payload) as? JsonObject }.getOrNull()
            ?: return SseChunkDelta()

        // Mid-stream provider error (e.g. OpenRouter / proxy error inside HTTP 200 SSE stream)
        val errObj = root["error"] as? JsonObject
        if (errObj != null) {
            val msg = (errObj["message"] as? JsonPrimitive)?.contentOrNull
                ?: errObj.toString().take(240)
            streamErrorMessage = msg
            return SseChunkDelta()
        }

        extractUsageInfo(root)?.let { latestUsage = it }

        val choices = root["choices"] as? JsonArray ?: return SseChunkDelta()
        val first = choices.firstOrNull() as? JsonObject ?: return SseChunkDelta()
        val delta = (first["delta"] as? JsonObject) ?: (first["message"] as? JsonObject) ?: return SseChunkDelta()

        var appendedText: String? = null
        var anyOutput = false

        val textDelta = (delta["content"] as? JsonPrimitive)?.contentOrNull
        if (!textDelta.isNullOrEmpty()) {
            contentBuf.append(textDelta)
            outputSampleBuf.append(textDelta)
            appendedText = textDelta
            anyOutput = true
        }

        val reasoningDelta = (delta["reasoning_content"] as? JsonPrimitive)?.contentOrNull
        if (!reasoningDelta.isNullOrEmpty()) {
            outputSampleBuf.append(reasoningDelta)
            anyOutput = true
        }

        val tcArray = delta["tool_calls"] as? JsonArray
        if (tcArray != null && tcArray.isNotEmpty()) {
            for (elem in tcArray) {
                val obj = elem as? JsonObject ?: continue
                val explicitIdx = (obj["index"] as? JsonPrimitive)?.intOrNull
                val chunkId = (obj["id"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

                val idx = explicitIdx ?: run {
                    if (chunkId != null) {
                        toolCallsByIndex.entries.firstOrNull { it.value.id == chunkId }?.key
                            ?: toolCallsByIndex.size
                    } else if (toolCallsByIndex.isNotEmpty()) {
                        toolCallsByIndex.keys.last()
                    } else {
                        0
                    }
                }

                val slot = toolCallsByIndex.getOrPut(idx) { PartialToolCall() }
                if (chunkId != null) {
                    slot.id = chunkId
                }
                val fn = obj["function"] as? JsonObject
                if (fn != null) {
                    (fn["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }?.let {
                        slot.nameBuf.append(it)
                        outputSampleBuf.append(it)
                        anyOutput = true
                    }
                    (fn["arguments"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }?.let {
                        slot.argsBuf.append(it)
                        outputSampleBuf.append(it)
                        anyOutput = true
                    }
                }
            }
        }
        return SseChunkDelta(textDelta = appendedText, hasAnyOutput = anyOutput)
    }

    fun buildResult(nextId: (String) -> String): StreamedAssistantReply {
        val finalContent = contentBuf.toString()
        val finalTools = toolCallsByIndex.entries
            .sortedBy { it.key }
            .mapNotNull { (_, slot) ->
                val name = slot.nameBuf.toString().trim()
                if (name.isEmpty()) return@mapNotNull null
                val id = slot.id.ifBlank { nextId("tc") }
                val args = slot.argsBuf.toString().ifBlank { "{}" }
                StreamedToolCall(id = id, name = name, argumentsJson = args)
            }

        val messageObj = buildJsonObject {
            put("role", "assistant")
            put("content", finalContent)
            if (finalTools.isNotEmpty()) {
                put(
                    "tool_calls",
                    buildJsonArray {
                        finalTools.forEach { tc ->
                            add(
                                buildJsonObject {
                                    put("id", tc.id)
                                    put("type", "function")
                                    put(
                                        "function",
                                        buildJsonObject {
                                            put("name", tc.name)
                                            put("arguments", tc.argumentsJson)
                                        },
                                    )
                                },
                            )
                        }
                    },
                )
            }
        }

        return StreamedAssistantReply(
            content = finalContent,
            toolCalls = finalTools,
            assistantMessageJson = messageObj,
            usage = latestUsage,
        )
    }

    companion object {
        /**
         * Extracts prompt/completion/cached token counts from OpenAI, DeepSeek, or Anthropic-compatible usage blocks.
         */
        fun extractUsageInfo(root: JsonObject?): OpenAiUsageInfo? {
            val usage = root?.get("usage") as? JsonObject ?: return null
            val prompt = (usage["prompt_tokens"] as? JsonPrimitive)?.intOrNull
                ?: (usage["input_tokens"] as? JsonPrimitive)?.intOrNull
                ?: return null
            val completion = (usage["completion_tokens"] as? JsonPrimitive)?.intOrNull
                ?: (usage["output_tokens"] as? JsonPrimitive)?.intOrNull
                ?: 0

            val promptDetails = usage["prompt_tokens_details"] as? JsonObject
            val cached = (promptDetails?.get("cached_tokens") as? JsonPrimitive)?.intOrNull
                ?: (usage["prompt_cache_hit_tokens"] as? JsonPrimitive)?.intOrNull
                ?: (usage["cache_read_input_tokens"] as? JsonPrimitive)?.intOrNull
                ?: 0

            return OpenAiUsageInfo(
                promptTokens = prompt.coerceAtLeast(0),
                completionTokens = completion.coerceAtLeast(0),
                cachedTokens = cached.coerceAtLeast(0),
            )
        }
    }
}
