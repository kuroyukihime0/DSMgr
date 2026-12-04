package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
data class AiProviderConfig(
    val baseUrl: String = "https://api.deepseek.com/v1",
    val apiKey: String = "",
    val model: String = "deepseek-chat",
) {
    val normalizedBaseUrl: String
        get() = baseUrl.trim().trimEnd('/')

    val isConfigured: Boolean
        get() = normalizedBaseUrl.isNotBlank() && model.trim().isNotBlank() && (
            apiKey.trim().isNotBlank() || isLocalEndpoint
        )

    val isLocalEndpoint: Boolean
        get() {
            val lower = normalizedBaseUrl.lowercase()
            return lower.contains("://localhost") ||
                lower.contains("://127.0.0.1") ||
                lower.contains("://192.168.") ||
                lower.contains("://10.") ||
                lower.contains("://172.")
        }
}

data class AiProviderPreset(
    val name: String,
    val baseUrl: String,
    val defaultModel: String,
)

val BuiltinAiProviderPresets: List<AiProviderPreset> = listOf(
    AiProviderPreset("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
    AiProviderPreset("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
    AiProviderPreset("OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
    AiProviderPreset("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash"),
    AiProviderPreset("Ollama", "http://127.0.0.1:11434/v1", "qwen2.5:14b"),
)

enum class AgentToolRisk {
    READ_ONLY,
    MUTATION,
    DANGEROUS,
}

enum class AgentToolCallStatus {
    PENDING_APPROVAL,
    RUNNING,
    SUCCEEDED,
    REJECTED,
    FAILED,
}

data class AgentToolCallRecord(
    val id: String,
    val toolName: String,
    val displayTitle: String,
    val argumentsSummary: String,
    val argumentsPreview: String,
    val risk: AgentToolRisk,
    val status: AgentToolCallStatus,
    val resultText: String? = null,
)

enum class AgentRole {
    USER,
    ASSISTANT,
}

data class AgentMessage(
    val id: String,
    val role: AgentRole,
    val text: String = "",
    val toolCalls: List<AgentToolCallRecord> = emptyList(),
    val isRunning: Boolean = false,
    val errorText: String? = null,
)
