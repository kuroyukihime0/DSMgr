package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

const val DEFAULT_AGENT_CONTEXT_WINDOW_TOKENS: Int = 272_000
const val MIN_AGENT_CONTEXT_WINDOW_TOKENS: Int = 8_192
const val MAX_AGENT_CONTEXT_WINDOW_TOKENS: Int = 4_000_000

@Serializable
data class AiProviderConfig(
    val baseUrl: String = "https://api.deepseek.com/v1",
    val apiKey: String = "",
    val model: String = "deepseek-flash",
    val contextWindowTokens: Int = DEFAULT_AGENT_CONTEXT_WINDOW_TOKENS,
) {
    val effectiveContextWindowTokens: Int
        get() = contextWindowTokens.coerceIn(
            MIN_AGENT_CONTEXT_WINDOW_TOKENS,
            MAX_AGENT_CONTEXT_WINDOW_TOKENS,
        )

    val normalizedBaseUrl: String
        get() = baseUrl.trim().trimEnd('/')

    val chatCompletionsUrl: String
        get() = if (normalizedBaseUrl.endsWith("/chat/completions", ignoreCase = true)) {
            normalizedBaseUrl
        } else {
            "$normalizedBaseUrl/chat/completions"
        }

    val isConfigured: Boolean
        get() = normalizedBaseUrl.isNotBlank() && model.trim().isNotBlank() && (
            apiKey.trim().isNotBlank() || isLocalEndpoint
        )

    val isLocalEndpoint: Boolean
        get() {
            val raw = normalizedBaseUrl.lowercase()
            val afterScheme = raw.substringAfter("://", missingDelimiterValue = "")
            if (afterScheme.isEmpty()) return false
            val authority = afterScheme
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
                .substringAfter('@')
            val host = if (authority.startsWith('[')) {
                authority.substringAfter('[').substringBefore(']')
            } else {
                authority.substringBefore(':')
            }
            if (host.isEmpty()) return false
            if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host.endsWith(".local")) {
                return true
            }
            val octets = host.split('.')
            if (octets.size == 4) {
                val a = octets[0].toIntOrNull()
                val b = octets[1].toIntOrNull()
                if (a != null && b != null && octets[2].toIntOrNull() != null && octets[3].toIntOrNull() != null) {
                    if (a == 10) return true
                    if (a == 192 && b == 168) return true
                    if (a == 172 && b in 16..31) return true
                }
            }
            return false
        }
}

data class AiProviderPreset(
    val name: String,
    val baseUrl: String,
    val defaultModel: String,
    val popularModels: List<String> = listOf(defaultModel),
)

val BuiltinAiProviderPresets: List<AiProviderPreset> = listOf(
    AiProviderPreset(
        name = "DeepSeek",
        baseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-flash",
        popularModels = listOf(
            "deepseek-flash",
            "deepseek-v4-pro",
        ),
    ),
    AiProviderPreset(
        name = "OpenAI",
        baseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-6.2-sol",
        popularModels = listOf(
            "gpt-6.3-astra",
            "gpt-6.2-sol",
            "gpt-6.1-terra",
            "gpt-6-luna",
            "o4-mini",
        ),
    ),
    AiProviderPreset(
        name = "Anthropic",
        baseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-sonnet-5-6",
        popularModels = listOf(
            "claude-opus-5-6",
            "claude-sonnet-5-6",
            "claude-haiku-5-5",
            "claude-fable-5-2",
        ),
    ),
    AiProviderPreset(
        name = "Gemini",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        defaultModel = "gemini-4-hydrogen",
        popularModels = listOf(
            "gemini-4-carbon",
            "gemini-4-neon",
            "gemini-4-hydrogen",
            "gemini-helium",
            "gemini-3.8-flash",
        ),
    ),
    AiProviderPreset(
        name = "OpenRouter",
        baseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "deepseek/deepseek-v4.1-flash",
        popularModels = listOf(
            "anthropic/claude-opus-5.6",
            "anthropic/claude-sonnet-5.6",
            "openai/gpt-6.3-astra",
            "openai/gpt-6.2-sol",
            "openai/gpt-6-luna",
            "google/gemini-4-neon",
            "google/gemini-4-hydrogen",
            "deepseek/deepseek-v4.1-flash",
        ),
    ),
    AiProviderPreset(
        name = "Ollama",
        baseUrl = "http://127.0.0.1:11434/v1",
        defaultModel = "qwen4",
        popularModels = listOf(
            "qwen4",
            "qwen3-coder",
            "gemma4:12b",
            "gemma4:26b",
            "llama4:scout",
            "deepseek-r1:14b",
            "gpt-oss:20b",
        ),
    ),
)

val CustomEndpointPopularModels: List<String> = listOf(
    "gpt-6.3-astra",
    "gpt-6.2-sol",
    "claude-opus-5-6",
    "claude-sonnet-5-6",
    "gemini-4-neon",
    "gemini-4-hydrogen",
    "deepseek-flash",
    "deepseek-v4-pro",
)

fun findMatchingAiProviderPreset(baseUrl: String): AiProviderPreset? {
    val trimmed = baseUrl.trim().trimEnd('/')
    if (trimmed.isEmpty()) return null
    val normalized = if (trimmed.endsWith("/chat/completions", ignoreCase = true)) {
        trimmed.dropLast("/chat/completions".length).trimEnd('/')
    } else {
        trimmed
    }
    BuiltinAiProviderPresets.firstOrNull { preset ->
        preset.baseUrl.trimEnd('/').equals(normalized, ignoreCase = true)
    }?.let { return it }
    if (normalized.equals("https://api.deepseek.com", ignoreCase = true)) {
        return BuiltinAiProviderPresets.firstOrNull { it.name == "DeepSeek" }
    }
    val afterScheme = normalized.substringAfter("://", missingDelimiterValue = "")
    val authority = afterScheme
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
        .substringAfter('@')
    val port = if (authority.startsWith('[')) {
        authority.substringAfter("]:", missingDelimiterValue = "")
    } else {
        authority.substringAfter(':', missingDelimiterValue = "")
    }
    if (port == "11434") {
        return BuiltinAiProviderPresets.firstOrNull { it.name == "Ollama" }
    }
    return null
}

fun suggestedModelsForBaseUrl(baseUrl: String): List<String> =
    findMatchingAiProviderPreset(baseUrl)?.popularModels ?: CustomEndpointPopularModels

@Serializable
enum class AgentApprovalMode {
    MANUAL,
    AI_AUTO_REVIEW,
    FULL_AUTO,
}

@Serializable
enum class AgentToolApprovalSource {
    MANUAL,
    AI_AUTO_REVIEW,
    FULL_AUTO,
}

@Serializable
enum class AgentToolRisk {
    READ_ONLY,
    MUTATION,
    DANGEROUS,
}

@Serializable
enum class AgentToolCallStatus {
    REVIEWING,
    PENDING_APPROVAL,
    RUNNING,
    SUCCEEDED,
    REJECTED,
    FAILED,
    CANCELLED,
}

@Serializable
data class AgentToolCallRecord(
    val id: String,
    val toolName: String,
    val displayTitle: String,
    val argumentsSummary: String,
    val argumentsPreview: String,
    val risk: AgentToolRisk,
    val status: AgentToolCallStatus,
    val resultText: String? = null,
    val commandText: String? = null,
    val commandDescription: String? = null,
    val approvalSource: AgentToolApprovalSource? = null,
    val reviewReason: String? = null,
)

@Serializable
enum class AgentRole {
    USER,
    ASSISTANT,
    SYSTEM,
}

@Serializable
data class AgentMessage(
    val id: String,
    val role: AgentRole,
    val text: String = "",
    val toolCalls: List<AgentToolCallRecord> = emptyList(),
    val isRunning: Boolean = false,
    val isInterrupted: Boolean = false,
    val errorText: String? = null,
    val createdAtEpochMs: Long = 0L,
) {
    val hasPartialProgress: Boolean
        get() = text.isNotBlank() || toolCalls.any {
            it.status == AgentToolCallStatus.SUCCEEDED ||
                it.status == AgentToolCallStatus.FAILED ||
                it.status == AgentToolCallStatus.REJECTED
        }
}

data class QueuedAgentPrompt(
    val id: String,
    val text: String,
    val createdAtEpochMs: Long = 0L,
)

@Serializable
data class AgentSessionSummary(
    val id: String,
    val title: String,
    val updatedAtEpochMs: Long,
    val messageCount: Int,
    val estimatedTokens: Int = 0,
    val isActive: Boolean = false,
    val matchedSnippet: String? = null,
    val approvalMode: AgentApprovalMode = AgentApprovalMode.MANUAL,
)

data class AgentContextUsage(
    val estimatedTokens: Int = 0,
    val contextWindowTokens: Int = DEFAULT_AGENT_CONTEXT_WINDOW_TOKENS,
    val compactionCount: Int = 0,
) {
    val usageFraction: Float
        get() = if (contextWindowTokens > 0) {
            (estimatedTokens.toFloat() / contextWindowTokens.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

@Serializable
data class AgentSessionStats(
    val requestRounds: Int = 0,
    val lastInputTokens: Int = 0,
    val lastOutputTokens: Int = 0,
    val lastCachedTokens: Int = 0,
    val totalInputTokens: Long = 0L,
    val totalOutputTokens: Long = 0L,
    val totalCachedTokens: Long = 0L,
    val usageReportedByApi: Boolean = false,
    val lastTokensPerSecond: Float? = null,
    val toolCallCounts: Map<String, Int> = emptyMap(),
) {
    val totalToolCalls: Int
        get() = toolCallCounts.values.sum()

    /**
     * Prompt cache hit ratio (0f..1f), or null if no cached tokens have been reported.
     */
    val cacheHitRate: Float?
        get() = if (totalInputTokens > 0L && totalCachedTokens > 0L) {
            (totalCachedTokens.toFloat() / totalInputTokens.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
}
