package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.data.currentEpochMillis
import com.iky.dsmgr.core.data.ioDispatcher
import com.iky.dsmgr.core.model.AgentContextUsage
import com.iky.dsmgr.core.model.AgentMessage
import com.iky.dsmgr.core.model.AgentRole
import com.iky.dsmgr.core.model.AgentSessionSummary
import com.iky.dsmgr.core.model.AgentToolCallRecord
import com.iky.dsmgr.core.model.AgentToolCallStatus
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.AiProviderConfig
import com.iky.dsmgr.core.model.SslPolicy
import com.iky.dsmgr.core.network.DsmJson
import com.iky.dsmgr.core.network.createPlatformHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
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
    val sessions: StateFlow<List<AgentSessionSummary>>
    val activeSessionId: StateFlow<String?>
    val contextUsage: StateFlow<AgentContextUsage>

    fun sendMessage(userPrompt: String)
    fun approveToolCall(callId: String, approved: Boolean)
    fun stop()
    fun clearConversation()
    fun createNewSession()
    fun selectSession(sessionId: String)
    fun deleteSession(sessionId: String)
    fun compactConversation()
    suspend fun searchSessions(query: String): List<AgentSessionSummary>
    suspend fun testConnection(config: AiProviderConfig): Result<String>
}

class DefaultDsmAgentService internal constructor(
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val toolRegistry: DsmToolRegistry,
    private val sessionStore: AgentSessionStore,
) : DsmAgentService {

    constructor(
        authRepository: AuthRepository,
        preferencesRepository: PreferencesRepository,
        toolRegistry: DsmToolRegistry,
    ) : this(authRepository, preferencesRepository, toolRegistry, AgentSessionStore())

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Short-lived lock protecting session index, activeSessionId, llmHistory, and disk index updates.
    // Never held across network calls or tool approval waits, so unrelated actions (like deleting
    // an inactive session) never block behind a running agent loop.
    private val stateMutex = Mutex()
    private val approvalMutex = Mutex()
    private val pendingApprovals = mutableMapOf<String, CompletableDeferred<Boolean>>()

    // Guarded by stateMutex
    private val llmHistory = mutableListOf<JsonObject>()
    private val indexById = LinkedHashMap<String, PersistedAgentSessionIndexEntry>()
    private var currentNamespace: String = resolveNamespace()
    private var currentCompactionCount: Int = 0
    private var namespaceInitialized: Boolean = false

    private val toolsSchemaOverheadTokens: Int by lazy {
        AgentContextManager.estimateTextTokens(toolRegistry.toOpenAiToolsJson().toString())
    }

    private val _messages = MutableStateFlow<List<AgentMessage>>(emptyList())
    override val messages: StateFlow<List<AgentMessage>> = _messages.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    override val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _sessions = MutableStateFlow<List<AgentSessionSummary>>(emptyList())
    override val sessions: StateFlow<List<AgentSessionSummary>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    override val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _contextUsage = MutableStateFlow(
        AgentContextUsage(
            estimatedTokens = 0,
            contextWindowTokens = preferencesRepository.aiConfig.value.effectiveContextWindowTokens,
            compactionCount = 0,
        ),
    )
    override val contextUsage: StateFlow<AgentContextUsage> = _contextUsage.asStateFlow()

    // Lock-free atomic counters (CAS via MutableStateFlow.updateAndGet)
    private val epochCounter = MutableStateFlow(0L)
    private val idCounter = MutableStateFlow(0L)

    @Volatile
    private var activeJob: Job? = null

    init {
        serviceScope.launch {
            stateMutex.withLock {
                if (!namespaceInitialized) {
                    loadNamespaceLocked(resolveNamespace())
                    namespaceInitialized = true
                }
            }
        }
        authRepository.addSessionChangeListener {
            onNasSessionChanged()
        }
        serviceScope.launch {
            preferencesRepository.aiConfig.collectLatest { cfg ->
                _contextUsage.update { prev ->
                    prev.copy(contextWindowTokens = cfg.effectiveContextWindowTokens)
                }
            }
        }
    }

    private fun runtimeStrings(): AgentRuntimeStrings =
        AgentRuntimeStrings.forLanguage(preferencesRepository.language.value)

    private fun isDefaultSessionTitle(title: String): Boolean =
        title.isBlank() || title in DefaultSessionTitles

    private fun resolveNamespace(): String {
        val profileId = authRepository.activeSession.value?.profile?.id
        return profileId?.takeIf { it.isNotBlank() } ?: "default"
    }

    private fun bumpEpochAndCancelActive(): Long {
        val nextEpoch = epochCounter.updateAndGet { it + 1L }
        val jobToCancel = activeJob
        activeJob = null
        jobToCancel?.cancel()
        _isBusy.value = false
        return nextEpoch
    }

    private fun onNasSessionChanged() {
        val targetEpoch = bumpEpochAndCancelActive()
        serviceScope.launch {
            cancelAllPendingApprovals()
            stateMutex.withLock {
                if (epochCounter.value != targetEpoch) return@withLock
                val nextNs = resolveNamespace()
                if (!namespaceInitialized || nextNs != currentNamespace) {
                    if (namespaceInitialized) {
                        persistCurrentSessionLocked()
                    }
                    loadNamespaceLocked(nextNs)
                    namespaceInitialized = true
                }
            }
        }
    }

    override fun sendMessage(userPrompt: String) {
        val clean = userPrompt.trim()
        if (clean.isEmpty()) return
        if (!_isBusy.compareAndSet(expect = false, update = true)) return

        val config = preferencesRepository.aiConfig.value
        val epochAtStart = epochCounter.value

        val launchedJob = serviceScope.launch(start = CoroutineStart.LAZY) {
            val selfJob = coroutineContext[Job]
            var assistantMsgId: String? = null
            try {
                val createdAssistantId = stateMutex.withLock {
                    if (epochCounter.value != epochAtStart) return@withLock null
                    if (!namespaceInitialized) {
                        loadNamespaceLocked(resolveNamespace())
                        namespaceInitialized = true
                    }
                    ensureActiveSessionLocked(initialTitleHint = clean)
                    val now = currentEpochMillis()
                    val userId = nextId("u")
                    val asstId = nextId("a")
                    assistantMsgId = asstId
                    _messages.update { prev ->
                        prev + AgentMessage(
                            id = userId,
                            role = AgentRole.USER,
                            text = clean,
                            createdAtEpochMs = now,
                        ) + AgentMessage(
                            id = asstId,
                            role = AgentRole.ASSISTANT,
                            isRunning = config.isConfigured,
                            errorText = if (config.isConfigured) null else runtimeStrings().notConfiguredError,
                            createdAtEpochMs = now,
                        )
                    }
                    if (!config.isConfigured) {
                        persistCurrentSessionLocked()
                        return@withLock null
                    }
                    asstId
                } ?: return@launch

                runAgentLoop(config, clean, createdAssistantId, epochAtStart)
            } catch (t: Throwable) {
                val asstId = assistantMsgId
                if (asstId != null && epochCounter.value == epochAtStart) {
                    val rt = runtimeStrings()
                    if (t is CancellationException) {
                        updateAssistantMessage(asstId) { msg ->
                            msg.copy(
                                isRunning = false,
                                text = msg.text.ifBlank { rt.stoppedGeneration },
                                toolCalls = finalizeUnfinishedToolCalls(msg.toolCalls, rt.stoppedGeneration),
                            )
                        }
                    } else {
                        updateAssistantMessage(asstId) { msg ->
                            msg.copy(
                                isRunning = false,
                                errorText = t.message ?: rt.requestFailed,
                                toolCalls = finalizeUnfinishedToolCalls(msg.toolCalls, rt.interrupted),
                            )
                        }
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    cancelAllPendingApprovals()
                    if (epochCounter.value == epochAtStart) {
                        stateMutex.withLock {
                            if (epochCounter.value == epochAtStart) {
                                persistCurrentSessionLocked()
                                refreshContextUsageLocked()
                            }
                        }
                    }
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
        val targetEpoch = bumpEpochAndCancelActive()
        _messages.value = emptyList()
        serviceScope.launch {
            cancelAllPendingApprovals()
            stateMutex.withLock {
                if (epochCounter.value != targetEpoch) return@withLock
                if (!namespaceInitialized) {
                    loadNamespaceLocked(resolveNamespace())
                    namespaceInitialized = true
                }
                llmHistory.clear()
                currentCompactionCount = 0
                _messages.value = emptyList()
                val activeId = _activeSessionId.value
                if (activeId != null) {
                    val now = currentEpochMillis()
                    val existing = indexById[activeId]
                    val cleared = PersistedAgentSession(
                        id = activeId,
                        title = runtimeStrings().defaultSessionTitle,
                        createdAtEpochMs = existing?.createdAtEpochMs ?: now,
                        updatedAtEpochMs = now,
                        compactionCount = 0,
                        uiMessages = emptyList(),
                        llmHistory = emptyList(),
                    )
                    indexById[activeId] = AgentSessionStore.toIndexEntry(cleared, 0)
                    sessionStore.saveSession(currentNamespace, cleared, 0, markAsActive = true)
                }
                publishSessionsLocked()
                refreshContextUsageLocked()
            }
        }
    }

    override fun createNewSession() {
        val targetEpoch = bumpEpochAndCancelActive()
        serviceScope.launch {
            cancelAllPendingApprovals()
            stateMutex.withLock {
                if (epochCounter.value != targetEpoch) return@withLock
                if (!namespaceInitialized) {
                    loadNamespaceLocked(resolveNamespace())
                    namespaceInitialized = true
                }
                persistCurrentSessionLocked()
                val newSession = createEmptySessionLocked()
                activateSessionLocked(newSession)
                sessionStore.saveSession(currentNamespace, newSession, 0, markAsActive = true)
                publishSessionsLocked()
                refreshContextUsageLocked()
            }
        }
    }

    override fun selectSession(sessionId: String) {
        if (sessionId == _activeSessionId.value) return
        val targetEpoch = bumpEpochAndCancelActive()
        serviceScope.launch {
            cancelAllPendingApprovals()
            stateMutex.withLock {
                if (epochCounter.value != targetEpoch) return@withLock
                if (!namespaceInitialized) {
                    loadNamespaceLocked(resolveNamespace())
                    namespaceInitialized = true
                }
                if (sessionId == _activeSessionId.value) return@withLock
                if (!indexById.containsKey(sessionId)) return@withLock
                persistCurrentSessionLocked()
                val loaded = sessionStore.loadSession(currentNamespace, sessionId)
                    ?: indexById[sessionId]?.let { entry ->
                        PersistedAgentSession(
                            id = entry.id,
                            title = entry.title,
                            createdAtEpochMs = entry.createdAtEpochMs,
                            updatedAtEpochMs = entry.updatedAtEpochMs,
                            compactionCount = entry.compactionCount,
                        )
                    } ?: return@withLock
                activateSessionLocked(loaded)
                sessionStore.setActiveSessionId(currentNamespace, loaded.id)
                publishSessionsLocked()
                refreshContextUsageLocked()
            }
        }
    }

    override fun deleteSession(sessionId: String) {
        val deletingActive = sessionId == _activeSessionId.value
        val targetEpoch = if (deletingActive) bumpEpochAndCancelActive() else null
        serviceScope.launch {
            if (deletingActive) cancelAllPendingApprovals()
            var needExtraApprovalCancel = false
            stateMutex.withLock {
                if (targetEpoch != null && epochCounter.value != targetEpoch) return@withLock
                if (!namespaceInitialized) {
                    loadNamespaceLocked(resolveNamespace())
                    namespaceInitialized = true
                }
                val isActuallyActive = sessionId == _activeSessionId.value
                if (!deletingActive && isActuallyActive) {
                    bumpEpochAndCancelActive()
                    needExtraApprovalCancel = true
                }
                indexById.remove(sessionId)
                sessionStore.deleteSession(currentNamespace, sessionId)
                if (isActuallyActive) {
                    val fallbackEntry = indexById.values.maxByOrNull { it.updatedAtEpochMs }
                    val nextSession = if (fallbackEntry != null) {
                        sessionStore.loadSession(currentNamespace, fallbackEntry.id)
                            ?: PersistedAgentSession(
                                id = fallbackEntry.id,
                                title = fallbackEntry.title,
                                createdAtEpochMs = fallbackEntry.createdAtEpochMs,
                                updatedAtEpochMs = fallbackEntry.updatedAtEpochMs,
                                compactionCount = fallbackEntry.compactionCount,
                            )
                    } else {
                        createEmptySessionLocked().also {
                            sessionStore.saveSession(currentNamespace, it, 0, markAsActive = true)
                        }
                    }
                    activateSessionLocked(nextSession)
                    sessionStore.setActiveSessionId(currentNamespace, nextSession.id)
                }
                publishSessionsLocked()
                refreshContextUsageLocked()
            }
            if (needExtraApprovalCancel) {
                cancelAllPendingApprovals()
            }
        }
    }

    override fun compactConversation() {
        if (!_isBusy.compareAndSet(expect = false, update = true)) return
        val config = preferencesRepository.aiConfig.value
        val epochAtStart = epochCounter.value

        val launchedJob = serviceScope.launch(start = CoroutineStart.LAZY) {
            val selfJob = coroutineContext[Job]
            val sslPolicy = if (config.isLocalEndpoint) SslPolicy.TRUST_ALL else SslPolicy.STRICT_CA
            val httpClient = createPlatformHttpClient(sslPolicy = sslPolicy)
            try {
                val (beforeTokens, foldedTokens, split) = stateMutex.withLock {
                    if (epochCounter.value != epochAtStart) return@launch
                    if (!namespaceInitialized) {
                        loadNamespaceLocked(resolveNamespace())
                        namespaceInitialized = true
                    }
                    val before = estimateCurrentTokensLocked()
                    val folded = AgentContextManager.microCompactOldToolResults(llmHistory, keepRecentUserTurns = 1)
                    val window = config.effectiveContextWindowTokens
                    val keepRecentBudget = (window * AgentContextManager.KEEP_RECENT_BUDGET_RATIO)
                        .toInt()
                        .coerceAtLeast(2_048)
                    val s = AgentContextManager.selectCompactionSplit(
                        history = llmHistory,
                        keepRecentTokenBudget = keepRecentBudget,
                        minRecentUserTurns = 1,
                    )
                    Triple(before, folded, s)
                }

                var compacted = false
                if (split != null) {
                    val (toSummarize, toKeep) = split
                    val transcript = AgentContextManager.renderTranscriptForSummary(toSummarize)
                    val summaryText = requestCompactionSummary(httpClient, config, transcript)
                        ?: AgentContextManager.buildFallbackSummary(toSummarize)
                    stateMutex.withLock {
                        if (epochCounter.value != epochAtStart) return@launch
                        applyCompactedHistoryLocked(summaryText, toKeep)
                        compacted = true
                    }
                }

                stateMutex.withLock {
                    if (epochCounter.value != epochAtStart) return@launch
                    val rt = runtimeStrings()
                    val afterTokens = estimateCurrentTokensLocked()
                    val notice = when {
                        compacted -> rt.manualCompactDone(
                            AgentContextManager.formatTokenCount(beforeTokens),
                            AgentContextManager.formatTokenCount(afterTokens),
                        )
                        foldedTokens > 0 -> rt.manualCompactFolded(
                            AgentContextManager.formatTokenCount(foldedTokens),
                        )
                        else -> rt.manualCompactNotNeeded(
                            AgentContextManager.formatTokenCount(afterTokens),
                        )
                    }
                    appendSystemNotice(notice)
                    persistCurrentSessionLocked()
                    refreshContextUsageLocked()
                }
            } catch (t: Throwable) {
                if (t !is CancellationException && epochCounter.value == epochAtStart) {
                    val rt = runtimeStrings()
                    appendSystemNotice(rt.manualCompactFailed(t.message ?: rt.requestFailed))
                }
            } finally {
                withContext(NonCancellable) {
                    runCatching { httpClient.close() }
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

    override suspend fun searchSessions(query: String): List<AgentSessionSummary> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return _sessions.value
        val (ns, activeId) = stateMutex.withLock {
            if (!namespaceInitialized) {
                loadNamespaceLocked(resolveNamespace())
                namespaceInitialized = true
            }
            currentNamespace to _activeSessionId.value
        }
        val hits = sessionStore.searchSessions(ns, trimmed)
        return hits.map { entry ->
            AgentSessionSummary(
                id = entry.id,
                title = entry.title,
                updatedAtEpochMs = entry.updatedAtEpochMs,
                messageCount = entry.messageCount,
                estimatedTokens = if (entry.messageCount == 0) 0 else entry.estimatedTokens,
                isActive = entry.id == activeId,
                matchedSnippet = entry.matchedSnippet,
            )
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
        val turnHistoryStart = stateMutex.withLock {
            if (epochCounter.value != epochAtStart) return
            val start = llmHistory.size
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
            refreshContextUsageLocked()
            start
        }

        val sslPolicy = if (config.isLocalEndpoint) SslPolicy.TRUST_ALL else SslPolicy.STRICT_CA
        val httpClient = createPlatformHttpClient(sslPolicy = sslPolicy)
        val toolsJson = toolRegistry.toOpenAiToolsJson()
        var producedAssistantTurn = false

        try {
            var round = 0
            while (round < MAX_TOOL_ROUNDS) {
                round++

                ensureContextWithinBudget(httpClient, config, epochAtStart)
                if (epochCounter.value != epochAtStart) return

                val messagesSnapshot = stateMutex.withLock {
                    if (epochCounter.value != epochAtStart) return
                    JsonArray(llmHistory.toList())
                }

                val requestBody = buildJsonObject {
                    put("model", config.model.trim())
                    put("messages", messagesSnapshot)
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

                if (epochCounter.value != epochAtStart) return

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
                    stateMutex.withLock {
                        if (epochCounter.value != epochAtStart) return
                        llmHistory.add(
                            buildJsonObject {
                                put("role", "assistant")
                                put("content", contentText)
                            },
                        )
                        producedAssistantTurn = true
                        refreshContextUsageLocked()
                    }
                    updateAssistantMessage(assistantMsgId) {
                        it.copy(text = contentText, isRunning = false)
                    }
                    return
                }

                val roundHistoryStart = stateMutex.withLock {
                    if (epochCounter.value != epochAtStart) return
                    val pos = llmHistory.size
                    llmHistory.add(rawMessageObj)
                    pos
                }

                if (contentText.isNotBlank() && epochCounter.value == epochAtStart) {
                    updateAssistantMessage(assistantMsgId) { it.copy(text = contentText) }
                }

                var completedAllTools = false
                try {
                    for (call in rawToolCalls) {
                        if (epochCounter.value != epochAtStart) return
                        val tool = toolRegistry.find(call.name)
                        if (tool == null) {
                            val notFound = "Unknown tool: ${call.name}"
                            stateMutex.withLock {
                                if (epochCounter.value != epochAtStart) return
                                llmHistory.add(buildToolResultMessage(call.id, notFound))
                            }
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
                        val lang = preferencesRepository.language.value
                        val record = AgentToolCallRecord(
                            id = call.id,
                            toolName = tool.name,
                            displayTitle = AgentToolLocalizer.titleFor(tool, lang),
                            argumentsSummary = AgentToolLocalizer.summaryFor(tool, argsObj, lang),
                            argumentsPreview = tool.previewFor(argsObj),
                            risk = risk,
                            status = initialStatus,
                        )
                        if (epochCounter.value == epochAtStart) {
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

                        if (epochCounter.value != epochAtStart) return

                        if (!approved) {
                            val rejectedMsg = "User declined to execute ${tool.name}."
                            updateToolCall(assistantMsgId, call.id) {
                                it.copy(status = AgentToolCallStatus.REJECTED, resultText = rejectedMsg)
                            }
                            stateMutex.withLock {
                                if (epochCounter.value != epochAtStart) return
                                llmHistory.add(buildToolResultMessage(call.id, rejectedMsg))
                            }
                            continue
                        }

                        updateToolCall(assistantMsgId, call.id) {
                            it.copy(status = AgentToolCallStatus.RUNNING)
                        }

                        val result = try {
                            tool.execute(argsObj)
                        } catch (t: Throwable) {
                            if (t is CancellationException) throw t
                            DsmToolResult.error("Tool execution error: ${t.message}")
                        }

                        val trimmedContent = AgentContextManager.trimSingleToolOutput(
                            rawOutput = result.content,
                            contextWindowTokens = config.effectiveContextWindowTokens,
                        )

                        if (epochCounter.value != epochAtStart) return

                        updateToolCall(assistantMsgId, call.id) {
                            it.copy(
                                status = if (result.isError) AgentToolCallStatus.FAILED else AgentToolCallStatus.SUCCEEDED,
                                resultText = trimmedContent.take(6_000),
                            )
                        }
                        stateMutex.withLock {
                            if (epochCounter.value != epochAtStart) return
                            llmHistory.add(buildToolResultMessage(call.id, trimmedContent))
                            refreshContextUsageLocked()
                        }
                    }
                    completedAllTools = true
                    producedAssistantTurn = true
                } finally {
                    if (!completedAllTools) {
                        withContext(NonCancellable) {
                            stateMutex.withLock {
                                if (epochCounter.value == epochAtStart) {
                                    while (llmHistory.size > roundHistoryStart) {
                                        llmHistory.removeAt(llmHistory.lastIndex)
                                    }
                                    refreshContextUsageLocked()
                                }
                            }
                        }
                    }
                }
            }

            if (epochCounter.value == epochAtStart) {
                updateAssistantMessage(assistantMsgId) {
                    it.copy(
                        isRunning = false,
                        text = it.text.ifBlank { runtimeStrings().maxRoundsReached(MAX_TOOL_ROUNDS) },
                    )
                }
            }
        } finally {
            // If the very first request failed before any assistant response was recorded,
            // roll back the dangling user message so retries never produce duplicate user turns.
            if (!producedAssistantTurn) {
                withContext(NonCancellable) {
                    stateMutex.withLock {
                        if (epochCounter.value == epochAtStart) {
                            while (llmHistory.size > turnHistoryStart) {
                                llmHistory.removeAt(llmHistory.lastIndex)
                            }
                            refreshContextUsageLocked()
                        }
                    }
                }
            }
            runCatching { httpClient.close() }
        }
    }

    private suspend fun ensureContextWithinBudget(
        httpClient: HttpClient,
        config: AiProviderConfig,
        epochAtStart: Long,
    ) {
        val window = config.effectiveContextWindowTokens
        val threshold = (window * AgentContextManager.AUTO_COMPACT_THRESHOLD_RATIO).toInt()

        val (beforeTokens, needStage2, splitForStage2) = stateMutex.withLock {
            if (epochCounter.value != epochAtStart) return
            val before = estimateCurrentTokensLocked()
            if (before <= threshold) return

            // Stage 1: zero-cost folding of older turns' large tool outputs
            AgentContextManager.microCompactOldToolResults(llmHistory, keepRecentUserTurns = 2)
            val afterMicro = estimateCurrentTokensLocked()
            if (afterMicro <= threshold) {
                appendSystemNotice(
                    runtimeStrings().autoMicroCompacted(
                        AgentContextManager.formatTokenCount(before),
                        AgentContextManager.formatTokenCount(afterMicro),
                    ),
                )
                refreshContextUsageLocked()
                return
            }

            val keepRecentBudget = (window * AgentContextManager.KEEP_RECENT_BUDGET_RATIO)
                .toInt()
                .coerceAtLeast(2_048)
            val split = AgentContextManager.selectCompactionSplit(
                history = llmHistory,
                keepRecentTokenBudget = keepRecentBudget,
                minRecentUserTurns = 1,
            )
            Triple(before, true, split)
        }

        if (!needStage2) return

        // Stage 2: LLM summarization of earlier turns (network call performed outside stateMutex)
        if (splitForStage2 != null) {
            val (toSummarize, toKeep) = splitForStage2
            val transcript = AgentContextManager.renderTranscriptForSummary(toSummarize)
            val summaryText = requestCompactionSummary(httpClient, config, transcript)
                ?: AgentContextManager.buildFallbackSummary(toSummarize)

            stateMutex.withLock {
                if (epochCounter.value != epochAtStart) return
                applyCompactedHistoryLocked(summaryText, toKeep)
                val afterCompaction = estimateCurrentTokensLocked()
                appendSystemNotice(
                    runtimeStrings().autoLlmCompacted(
                        AgentContextManager.formatTokenCount(window),
                        AgentContextManager.formatTokenCount(beforeTokens),
                        AgentContextManager.formatTokenCount(afterCompaction),
                    ),
                )
                refreshContextUsageLocked()
            }
            return
        }

        // Stage 3 fallback: single very long turn with many consecutive tool calls
        stateMutex.withLock {
            if (epochCounter.value != epochAtStart) return
            val saved = AgentContextManager.microCompactCurrentTurnToolResults(llmHistory)
            if (saved > 0) {
                val afterFallback = estimateCurrentTokensLocked()
                appendSystemNotice(
                    runtimeStrings().autoSingleTurnFolded(
                        AgentContextManager.formatTokenCount(window),
                        AgentContextManager.formatTokenCount(beforeTokens),
                        AgentContextManager.formatTokenCount(afterFallback),
                    ),
                )
                refreshContextUsageLocked()
            }
        }
    }

    private fun applyCompactedHistoryLocked(
        summaryText: String,
        toKeep: List<JsonObject>,
    ) {
        val systemPrompt = llmHistory.firstOrNull()?.takeIf {
            (it["role"] as? JsonPrimitive)?.contentOrNull == "system"
        } ?: buildJsonObject {
            put("role", "system")
            put("content", buildSystemPrompt())
        }

        llmHistory.clear()
        llmHistory.add(systemPrompt)
        llmHistory.add(
            buildJsonObject {
                put("role", "user")
                put(
                    "content",
                    "${AgentContextManager.SUMMARY_OPEN_TAG}\n$summaryText\n</conversation_summary>\n以上是本次会话早期对话的压缩摘要，请基于此背景继续协助后续运维任务。",
                )
            },
        )
        llmHistory.add(
            buildJsonObject {
                put("role", "assistant")
                put("content", "收到，我已掌握上述历史运维上下文，可以继续处理后续问题。")
            },
        )
        llmHistory.addAll(toKeep)
        currentCompactionCount++
    }

    private suspend fun requestCompactionSummary(
        httpClient: HttpClient,
        config: AiProviderConfig,
        transcript: String,
    ): String? {
        if (!config.isConfigured || transcript.isBlank()) return null
        return try {
            val payload = buildJsonObject {
                put("model", config.model.trim())
                put("max_tokens", 1_200)
                put(
                    "messages",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", "system")
                                put(
                                    "content",
                                    "You are a concise NAS operations context compactor. Summarize the earlier conversation into structured bullet points in Simplified Chinese, preserving: (1) user goals, (2) confirmed NAS/container/disk/log facts & metrics, (3) actions already executed or declined, and (4) unresolved issues or next steps. Keep it under 600 words.",
                                )
                            },
                        )
                        add(
                            buildJsonObject {
                                put("role", "user")
                                put("content", transcript)
                            },
                        )
                    },
                )
            }
            val resp = httpClient.post(config.chatCompletionsUrl) {
                timeout {
                    requestTimeoutMillis = 45_000L
                    socketTimeoutMillis = 45_000L
                }
                contentType(ContentType.Application.Json)
                if (config.apiKey.isNotBlank()) {
                    header(HttpHeaders.Authorization, "Bearer ${config.apiKey.trim()}")
                }
                setBody(payload.toString())
            }
            if (!resp.status.isSuccess()) return null
            val body = resp.bodyAsText()
            val root = runCatching { DsmJson.parseToJsonElement(body) as? JsonObject }.getOrNull()
            extractAssistantReply(root)?.first?.trim()?.takeIf { it.isNotBlank() }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            null
        }
    }

    // -----------------------------------------------------------------------
    // Multi-session persistence helpers (always called under stateMutex)
    // -----------------------------------------------------------------------

    private suspend fun loadNamespaceLocked(namespaceKey: String) {
        currentNamespace = namespaceKey
        val index = sessionStore.loadIndex(namespaceKey)
        indexById.clear()
        index.sessions.forEach { entry -> indexById[entry.id] = entry }

        val targetId = index.activeSessionId?.takeIf { indexById.containsKey(it) }
            ?: indexById.values.maxByOrNull { it.updatedAtEpochMs }?.id

        val active = if (targetId != null) {
            sessionStore.loadSession(namespaceKey, targetId)
                ?: indexById[targetId]?.let { entry ->
                    PersistedAgentSession(
                        id = entry.id,
                        title = entry.title,
                        createdAtEpochMs = entry.createdAtEpochMs,
                        updatedAtEpochMs = entry.updatedAtEpochMs,
                        compactionCount = entry.compactionCount,
                    )
                }
        } else {
            null
        } ?: createEmptySessionLocked()

        activateSessionLocked(active)
        publishSessionsLocked()
        refreshContextUsageLocked()
    }

    private fun createEmptySessionLocked(): PersistedAgentSession {
        val now = currentEpochMillis()
        val id = nextId("sess")
        val session = PersistedAgentSession(
            id = id,
            title = runtimeStrings().defaultSessionTitle,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
        )
        indexById[id] = AgentSessionStore.toIndexEntry(session, 0)
        return session
    }

    private fun ensureActiveSessionLocked(initialTitleHint: String) {
        val activeId = _activeSessionId.value
        val entry = activeId?.let { indexById[it] } ?: createEmptySessionLocked().let {
            _activeSessionId.value = it.id
            indexById[it.id]!!
        }
        if (isDefaultSessionTitle(entry.title) && initialTitleHint.isNotBlank()) {
            val generatedTitle = initialTitleHint
                .replace('\n', ' ')
                .trim()
                .take(28)
            indexById[entry.id] = entry.copy(
                title = generatedTitle.ifBlank { runtimeStrings().defaultSessionTitle },
                updatedAtEpochMs = currentEpochMillis(),
            )
            publishSessionsLocked()
        }
    }

    private fun activateSessionLocked(session: PersistedAgentSession) {
        val clean = AgentSessionStore.sanitizeSessionForStorage(session)
        _activeSessionId.value = clean.id
        _messages.value = clean.uiMessages
        llmHistory.clear()
        llmHistory.addAll(clean.llmHistory)
        currentCompactionCount = clean.compactionCount
        indexById[clean.id] = AgentSessionStore.toIndexEntry(clean, estimateCurrentTokensLocked())
    }

    private suspend fun persistCurrentSessionLocked() {
        val activeId = _activeSessionId.value ?: return
        val existingEntry = indexById[activeId] ?: return
        val sanitizedUi = AgentSessionStore.sanitizeMessagesForStorage(_messages.value)
        val title = if (isDefaultSessionTitle(existingEntry.title)) {
            sanitizedUi.firstOrNull { it.role == AgentRole.USER }?.text
                ?.replace('\n', ' ')?.trim()?.take(28)?.ifBlank { runtimeStrings().defaultSessionTitle }
                ?: runtimeStrings().defaultSessionTitle
        } else {
            existingEntry.title
        }
        val updatedAt = if (sanitizedUi.isEmpty() && existingEntry.messageCount == 0) {
            existingEntry.updatedAtEpochMs
        } else {
            currentEpochMillis()
        }
        val session = AgentSessionStore.sanitizeSessionForStorage(
            PersistedAgentSession(
                id = activeId,
                title = title,
                createdAtEpochMs = existingEntry.createdAtEpochMs,
                updatedAtEpochMs = updatedAt,
                compactionCount = currentCompactionCount,
                uiMessages = sanitizedUi,
                llmHistory = llmHistory.toList(),
            ),
        )
        val estTokens = estimateCurrentTokensLocked()
        indexById[activeId] = AgentSessionStore.toIndexEntry(session, estTokens)
        sessionStore.saveSession(currentNamespace, session, estTokens, markAsActive = true)
        publishSessionsLocked()
    }

    private fun publishSessionsLocked() {
        val activeId = _activeSessionId.value
        val list = indexById.values
            .sortedByDescending { it.updatedAtEpochMs }
            .map { entry ->
                val isActive = entry.id == activeId
                val estTokens = if (isActive) estimateCurrentTokensLocked() else entry.estimatedTokens
                val msgCount = if (isActive) {
                    _messages.value.count { it.role != AgentRole.SYSTEM }
                } else {
                    entry.messageCount
                }
                AgentSessionSummary(
                    id = entry.id,
                    title = entry.title,
                    updatedAtEpochMs = entry.updatedAtEpochMs,
                    messageCount = msgCount,
                    estimatedTokens = if (msgCount == 0) 0 else estTokens,
                    isActive = isActive,
                )
            }
        _sessions.value = list
    }

    private fun estimateCurrentTokensLocked(): Int =
        if (llmHistory.isEmpty()) 0
        else AgentContextManager.estimateHistoryTokens(llmHistory, toolsSchemaOverheadTokens)

    private fun refreshContextUsageLocked() {
        val est = estimateCurrentTokensLocked()
        val window = preferencesRepository.aiConfig.value.effectiveContextWindowTokens
        _contextUsage.value = AgentContextUsage(
            estimatedTokens = est,
            contextWindowTokens = window,
            compactionCount = currentCompactionCount,
        )
    }

    private fun appendSystemNotice(text: String) {
        val msg = AgentMessage(
            id = nextId("sys"),
            role = AgentRole.SYSTEM,
            text = text,
            createdAtEpochMs = currentEpochMillis(),
        )
        _messages.update { it + msg }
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
            appendLine("- Use available tools to inspect live NAS state instead of guessing: system overview, storage pools & per-disk temperatures/SMART (get_storage_health), Docker containers/images/Compose/shell, File Station files & sharing links, DSM packages, Log Center system logs, Task Scheduler & Control Panel (shared folders, users, SSH), VMM virtual machines, and Download Station tasks.")
            appendLine("- Before calling mutating or dangerous tools (e.g. exec_container_shell, control_container, update_compose_project, delete_file, update_ssh_settings, control_vmm_guest), explain briefly why it is needed; the app will ask the user to approve.")
            appendLine("- Keep container shell commands strictly non-interactive and concise (avoid top/vi/tail -f).")
            appendLine("- Present findings clearly using concise Markdown (headings, bullet lists, tables, and fenced code blocks).")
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
        val message = first["message"] as? JsonObject ?: return null
        val content = (message["content"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val toolCallsArr = message["tool_calls"] as? JsonArray
        val toolCalls = buildList {
            toolCallsArr?.forEach { elem ->
                val obj = elem as? JsonObject ?: return@forEach
                val id = (obj["id"] as? JsonPrimitive)?.contentOrNull ?: nextId("tc")
                val fn = obj["function"] as? JsonObject ?: return@forEach
                val name = (fn["name"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
                val args = (fn["arguments"] as? JsonPrimitive)?.contentOrNull ?: "{}"
                add(ParsedToolCall(id = id, name = name, argumentsJson = args))
            }
        }
        return Triple(content, toolCalls, message)
    }

    private fun extractErrorMessage(raw: String): String? {
        val root = runCatching { DsmJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        val err = root["error"] as? JsonObject ?: return null
        return (err["message"] as? JsonPrimitive)?.contentOrNull
    }

    private fun buildToolResultMessage(callId: String, content: String): JsonObject = buildJsonObject {
        put("role", "tool")
        put("tool_call_id", callId)
        put("content", content)
    }

    private fun updateAssistantMessage(
        messageId: String,
        transform: (AgentMessage) -> AgentMessage,
    ) {
        _messages.update { list ->
            list.map { if (it.id == messageId) transform(it) else it }
        }
    }

    private fun updateToolCall(
        messageId: String,
        callId: String,
        transform: (AgentToolCallRecord) -> AgentToolCallRecord,
    ) {
        updateAssistantMessage(messageId) { msg ->
            msg.copy(
                toolCalls = msg.toolCalls.map { tc ->
                    if (tc.id == callId) transform(tc) else tc
                },
            )
        }
    }

    private fun finalizeUnfinishedToolCalls(
        toolCalls: List<AgentToolCallRecord>,
        reason: String,
    ): List<AgentToolCallRecord> = toolCalls.map { rec ->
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

    private fun nextId(prefix: String): String {
        val seq = idCounter.updateAndGet { it + 1L }
        return "${prefix}_${currentEpochMillis()}_$seq"
    }

    companion object {
        private const val MAX_TOOL_ROUNDS = 12
        private val DefaultSessionTitles = setOf("新对话", "新對話", "New Chat", "Nuevo chat", "Neuer Chat")
    }
}
