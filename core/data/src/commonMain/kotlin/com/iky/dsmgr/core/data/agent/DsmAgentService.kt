package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.model.AgentMessage
import com.iky.dsmgr.core.model.AgentRole
import com.iky.dsmgr.core.model.AgentToolCallRecord
import com.iky.dsmgr.core.model.AgentToolCallStatus
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.AiProviderConfig
import com.iky.dsmgr.core.model.SslPolicy
import com.iky.dsmgr.core.network.DsmJson
import com.iky.dsmgr.core.network.createPlatformHttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

interface DsmAgentService {
    val messages: StateFlow<List<AgentMessage>>
    val isBusy: StateFlow<Boolean>

    fun sendMessage(userPrompt: String)
    fun approveToolCall(callId: String, approved: Boolean)
    fun stop()
    fun clearConversation()
    suspend fun testConnection(config: AiProviderConfig): Result<String>
}

class DefaultDsmAgentService(
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val toolRegistry: DsmToolRegistry,
) : DsmAgentService {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val runMutex = Mutex()
    private val approvalMutex = Mutex()
    private val pendingApprovals = mutableMapOf<String, CompletableDeferred<Boolean>>()
    private val llmHistory = mutableListOf<JsonObject>()

    private val _messages = MutableStateFlow<List<AgentMessage>>(emptyList())
    override val messages: StateFlow<List<AgentMessage>> = _messages.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    override val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var conversationEpoch: Long = 0L

    private var messageSeq = 0L

    init {
        authRepository.addSessionChangeListener { clearConversation() }
    }

    override fun sendMessage(userPrompt: String) {
        val clean = userPrompt.trim()
        if (clean.isEmpty() || _isBusy.value) return

        val config = preferencesRepository.aiConfig.value
        val userMsgId = nextId("u")
        val assistantMsgId = nextId("a")

        _messages.update { prev ->
            prev + AgentMessage(id = userMsgId, role = AgentRole.USER, text = clean) +
                AgentMessage(id = assistantMsgId, role = AgentRole.ASSISTANT, isRunning = true)
        }

        if (!config.isConfigured) {
            updateAssistantMessage(assistantMsgId) {
                it.copy(
                    isRunning = false,
                    errorText = "请先配置 AI 模型地址与 API Key",
                )
            }
            return
        }

        _isBusy.value = true
        val epochAtStart = conversationEpoch
        val launchedJob = serviceScope.launch(start = CoroutineStart.LAZY) {
            val selfJob = coroutineContext[Job]
            try {
                runMutex.withLock {
                    if (conversationEpoch != epochAtStart) return@withLock
                    runAgentLoop(config, clean, assistantMsgId, epochAtStart)
                }
            } catch (t: Throwable) {
                if (conversationEpoch == epochAtStart) {
                    if (t is CancellationException) {
                        updateAssistantMessage(assistantMsgId) { msg ->
                            msg.copy(
                                isRunning = false,
                                text = msg.text.ifBlank { "已停止生成" },
                                toolCalls = finalizeUnfinishedToolCalls(msg.toolCalls, "已停止生成"),
                            )
                        }
                    } else {
                        updateAssistantMessage(assistantMsgId) { msg ->
                            msg.copy(
                                isRunning = false,
                                errorText = t.message ?: "请求失败",
                                toolCalls = finalizeUnfinishedToolCalls(msg.toolCalls, "已中断"),
                            )
                        }
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    cancelAllPendingApprovals()
                    if (activeJob === selfJob) {
                        activeJob = null
                        _isBusy.value = false
                    }
                }
            }
        }
        activeJob = launchedJob
        launchedJob.start()
    }

    override fun approveToolCall(callId: String, approved: Boolean) {
        serviceScope.launch {
            val deferred = approvalMutex.withLock { pendingApprovals.remove(callId) }
            deferred?.complete(approved)
        }
    }

    override fun stop() {
        val jobToCancel = activeJob
        jobToCancel?.cancel()
        serviceScope.launch { cancelAllPendingApprovals() }
    }

    override fun clearConversation() {
        conversationEpoch++
        val jobToCancel = activeJob
        activeJob = null
        jobToCancel?.cancel()
        _messages.value = emptyList()
        _isBusy.value = false
        serviceScope.launch {
            cancelAllPendingApprovals()
            runMutex.withLock {
                llmHistory.clear()
            }
        }
    }

    override suspend fun testConnection(config: AiProviderConfig): Result<String> {
        if (config.normalizedBaseUrl.isBlank() || config.model.trim().isBlank()) {
            return Result.failure(IllegalArgumentException("Base URL and Model are required"))
        }
        val sslPolicy = if (config.isLocalEndpoint) SslPolicy.TRUST_ALL else SslPolicy.STRICT_CA
        val httpClient = createPlatformHttpClient(sslPolicy = sslPolicy)
        return try {
            val payload = buildJsonObject {
                put("model", config.model.trim())
                put("max_tokens", 16)
                put(
                    "messages",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", "user")
                                put("content", "Reply OK")
                            },
                        )
                    },
                )
            }
            val resp = httpClient.post(config.chatCompletionsUrl) {
                timeout {
                    requestTimeoutMillis = 20_000L
                    socketTimeoutMillis = 20_000L
                }
                contentType(ContentType.Application.Json)
                if (config.apiKey.isNotBlank()) {
                    header(HttpHeaders.Authorization, "Bearer ${config.apiKey.trim()}")
                }
                setBody(payload.toString())
            }
            val body = resp.bodyAsText()
            if (!resp.status.isSuccess()) {
                return Result.failure(IllegalStateException("HTTP ${resp.status.value}: ${body.take(240)}"))
            }
            val root = runCatching { DsmJson.parseToJsonElement(body) as? JsonObject }.getOrNull()
            val reply = extractAssistantReply(root)?.first?.takeIf { it.isNotBlank() } ?: "OK"
            Result.success(reply)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            Result.failure(t)
        } finally {
            runCatching { httpClient.close() }
        }
    }

    private suspend fun runAgentLoop(
        config: AiProviderConfig,
        userPrompt: String,
        assistantMsgId: String,
        epochAtStart: Long,
    ) {
        if (llmHistory.isEmpty()) {
            llmHistory.add(
                buildJsonObject {
                    put("role", "system")
                    put("content", buildSystemPrompt())
                },
            )
        }
        llmHistory.add(
            buildJsonObject {
                put("role", "user")
                put("content", userPrompt)
            },
        )
        trimHistoryIfNeeded()

        val sslPolicy = if (config.isLocalEndpoint) SslPolicy.TRUST_ALL else SslPolicy.STRICT_CA
        val httpClient = createPlatformHttpClient(sslPolicy = sslPolicy)
        val toolsJson = toolRegistry.toOpenAiToolsJson()

        try {
            var round = 0
            while (round < MAX_TOOL_ROUNDS) {
                round++
                val requestBody = buildJsonObject {
                    put("model", config.model.trim())
                    put("messages", JsonArray(llmHistory.toList()))
                    put("tools", toolsJson)
                    put("tool_choice", "auto")
                }

                val response = httpClient.post(config.chatCompletionsUrl) {
                    timeout {
                        requestTimeoutMillis = 90_000L
                        socketTimeoutMillis = 90_000L
                    }
                    contentType(ContentType.Application.Json)
                    if (config.apiKey.isNotBlank()) {
                        header(HttpHeaders.Authorization, "Bearer ${config.apiKey.trim()}")
                    }
                    setBody(requestBody.toString())
                }

                val raw = response.bodyAsText()
                if (!response.status.isSuccess()) {
                    val errMsg = extractErrorMessage(raw) ?: "HTTP ${response.status.value}: ${raw.take(280)}"
                    updateAssistantMessage(assistantMsgId) { it.copy(isRunning = false, errorText = errMsg) }
                    return
                }

                val root = runCatching { DsmJson.parseToJsonElement(raw) as? JsonObject }.getOrNull()
                    ?: error("Invalid JSON response from model")
                val parsed = extractAssistantReply(root) ?: error("Empty choices in model response")
                val (contentText, rawToolCalls, rawMessageObj) = parsed

                if (rawToolCalls.isEmpty()) {
                    llmHistory.add(
                        buildJsonObject {
                            put("role", "assistant")
                            put("content", contentText)
                        },
                    )
                    updateAssistantMessage(assistantMsgId) {
                        it.copy(text = contentText, isRunning = false)
                    }
                    return
                }

                // Append assistant message containing tool_calls to LLM history; roll back if interrupted
                // mid-round so llmHistory never retains an unmatched assistant(tool_calls) entry.
                val roundHistoryStart = llmHistory.size
                llmHistory.add(rawMessageObj)
                if (contentText.isNotBlank() && conversationEpoch == epochAtStart) {
                    updateAssistantMessage(assistantMsgId) { it.copy(text = contentText) }
                }

                var completedAllTools = false
                try {
                    for (call in rawToolCalls) {
                        val tool = toolRegistry.find(call.name)
                        if (tool == null) {
                            val notFound = "Unknown tool: ${call.name}"
                            llmHistory.add(buildToolResultMessage(call.id, notFound))
                            continue
                        }

                        val argsObj = runCatching {
                            DsmJson.parseToJsonElement(call.argumentsJson) as? JsonObject
                        }.getOrNull() ?: JsonObject(emptyMap())

                        val risk = tool.riskFor(argsObj)
                        val initialStatus = if (risk == AgentToolRisk.READ_ONLY) {
                            AgentToolCallStatus.RUNNING
                        } else {
                            AgentToolCallStatus.PENDING_APPROVAL
                        }
                        val record = AgentToolCallRecord(
                            id = call.id,
                            toolName = tool.name,
                            displayTitle = tool.displayTitle,
                            argumentsSummary = tool.summaryFor(argsObj),
                            argumentsPreview = tool.previewFor(argsObj),
                            risk = risk,
                            status = initialStatus,
                        )
                        if (conversationEpoch == epochAtStart) {
                            updateAssistantMessage(assistantMsgId) { msg ->
                                msg.copy(toolCalls = msg.toolCalls + record)
                            }
                        }

                        val approved = if (risk == AgentToolRisk.READ_ONLY) {
                            true
                        } else {
                            val deferred = CompletableDeferred<Boolean>()
                            approvalMutex.withLock { pendingApprovals[call.id] = deferred }
                            deferred.await()
                        }

                        if (!approved) {
                            val rejectedMsg = "User declined to execute ${tool.name}."
                            if (conversationEpoch == epochAtStart) {
                                updateToolCall(assistantMsgId, call.id) {
                                    it.copy(status = AgentToolCallStatus.REJECTED, resultText = rejectedMsg)
                                }
                            }
                            llmHistory.add(buildToolResultMessage(call.id, rejectedMsg))
                            continue
                        }

                        if (conversationEpoch == epochAtStart) {
                            updateToolCall(assistantMsgId, call.id) {
                                it.copy(status = AgentToolCallStatus.RUNNING)
                            }
                        }

                        val result = try {
                            tool.execute(argsObj)
                        } catch (t: Throwable) {
                            if (t is CancellationException) throw t
                            DsmToolResult.error("Tool execution error: ${t.message}")
                        }

                        if (conversationEpoch == epochAtStart) {
                            updateToolCall(assistantMsgId, call.id) {
                                it.copy(
                                    status = if (result.isError) AgentToolCallStatus.FAILED else AgentToolCallStatus.SUCCEEDED,
                                    resultText = result.content.take(4_000),
                                )
                            }
                        }
                        llmHistory.add(buildToolResultMessage(call.id, result.content))
                    }
                    completedAllTools = true
                } finally {
                    if (!completedAllTools) {
                        while (llmHistory.size > roundHistoryStart) {
                            llmHistory.removeAt(llmHistory.lastIndex)
                        }
                    }
                }
            }

            updateAssistantMessage(assistantMsgId) {
                it.copy(
                    isRunning = false,
                    text = it.text.ifBlank { "已达到单次对话最大工具调用轮数（$MAX_TOOL_ROUNDS 步），请继续追问。" },
                )
            }
        } finally {
            runCatching { httpClient.close() }
        }
    }

    private fun buildSystemPrompt(): String {
        val session = authRepository.activeSession.value
        val server = session?.serverName ?: "Synology NAS"
        val model = session?.systemInfo?.model.orEmpty()
        val dsmVer = session?.systemInfo?.versionString.orEmpty()
        return buildString {
            appendLine("You are DSMgr AI Ops Assistant, embedded inside a Synology DSM management app.")
            appendLine("Connected NAS: $server $model $dsmVer".trim())
            appendLine("Guidelines:")
            appendLine("- Always respond in the same language the user uses (default Simplified Chinese).")
            appendLine("- Use available tools to inspect live NAS state, containers, logs, files, and container shells instead of guessing.")
            appendLine("- Before calling mutating or dangerous tools (e.g. exec_container_shell, control_container, create_compose_project), explain briefly why it is needed; the app will ask the user to approve.")
            appendLine("- Keep container shell commands strictly non-interactive and concise (avoid top/vi/tail -f).")
            appendLine("- Present findings clearly using concise markdown bullet points and code blocks.")
        }
    }

    private data class ParsedToolCall(
        val id: String,
        val name: String,
        val argumentsJson: String,
    )

    private fun extractAssistantReply(root: JsonObject?): Triple<String, List<ParsedToolCall>, JsonObject>? {
        val choices = root?.get("choices") as? JsonArray ?: return null
        val first = choices.firstOrNull() as? JsonObject ?: return null
        val msg = first["message"] as? JsonObject ?: return null
        val content = (msg["content"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val rawCalls = msg["tool_calls"] as? JsonArray
        val calls = rawCalls?.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = (obj["id"] as? JsonPrimitive)?.contentOrNull ?: nextId("tc")
            val fn = obj["function"] as? JsonObject ?: return@mapNotNull null
            val fnName = (fn["name"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val args = (fn["arguments"] as? JsonPrimitive)?.contentOrNull ?: "{}"
            ParsedToolCall(id = id, name = fnName, argumentsJson = args)
        }.orEmpty()
        return Triple(content, calls, msg)
    }

    private fun extractErrorMessage(raw: String): String? {
        val root = runCatching { DsmJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        val errObj = root["error"] as? JsonObject ?: return null
        return (errObj["message"] as? JsonPrimitive)?.contentOrNull
    }

    private fun buildToolResultMessage(callId: String, content: String): JsonObject = buildJsonObject {
        put("role", "tool")
        put("tool_call_id", callId)
        put("content", content)
    }

    private fun updateAssistantMessage(msgId: String, transform: (AgentMessage) -> AgentMessage) {
        _messages.update { list ->
            list.map { if (it.id == msgId) transform(it) else it }
        }
    }

    private fun updateToolCall(
        msgId: String,
        callId: String,
        transform: (AgentToolCallRecord) -> AgentToolCallRecord,
    ) {
        updateAssistantMessage(msgId) { msg ->
            msg.copy(
                toolCalls = msg.toolCalls.map { if (it.id == callId) transform(it) else it },
            )
        }
    }

    private fun finalizeUnfinishedToolCalls(
        calls: List<AgentToolCallRecord>,
        reason: String,
    ): List<AgentToolCallRecord> = calls.map { rec ->
        when (rec.status) {
            AgentToolCallStatus.PENDING_APPROVAL -> rec.copy(
                status = AgentToolCallStatus.REJECTED,
                resultText = rec.resultText ?: reason,
            )
            AgentToolCallStatus.RUNNING -> rec.copy(
                status = AgentToolCallStatus.FAILED,
                resultText = rec.resultText ?: reason,
            )
            else -> rec
        }
    }

    private suspend fun cancelAllPendingApprovals() {
        val toCancel = approvalMutex.withLock {
            val copy = pendingApprovals.values.toList()
            pendingApprovals.clear()
            copy
        }
        toCancel.forEach { it.complete(false) }
    }

    private fun trimHistoryIfNeeded() {
        if (llmHistory.size <= MAX_HISTORY_MESSAGES) return
        val system = llmHistory.firstOrNull()
        val tail = llmHistory.takeLast(MAX_HISTORY_MESSAGES - 1).toMutableList()
        // Never leave orphaned role="tool" or assistant(tool_calls) at the head of history;
        // always align the trimmed window to a clean role="user" turn boundary.
        while (tail.isNotEmpty() && (tail.first()["role"] as? JsonPrimitive)?.contentOrNull != "user") {
            tail.removeAt(0)
        }
        llmHistory.clear()
        if (system != null) llmHistory.add(system)
        llmHistory.addAll(tail)
    }

    private fun nextId(prefix: String): String = "${prefix}_${++messageSeq}"

    companion object {
        private const val MAX_TOOL_ROUNDS = 8
        private const val MAX_HISTORY_MESSAGES = 40
    }
}
