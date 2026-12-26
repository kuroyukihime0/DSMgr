package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.data.AuthRepository
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.data.currentEpochMillis
import com.iky.dsmgr.core.data.ioDispatcher
import com.iky.dsmgr.core.model.AgentApprovalMode
import com.iky.dsmgr.core.model.AgentContextUsage
import com.iky.dsmgr.core.model.AgentMessage
import com.iky.dsmgr.core.model.AgentRole
import com.iky.dsmgr.core.model.AgentSessionStats
import com.iky.dsmgr.core.model.AgentSessionSummary
import com.iky.dsmgr.core.model.AgentToolApprovalSource
import com.iky.dsmgr.core.model.AgentToolCallRecord
import com.iky.dsmgr.core.model.AgentToolCallStatus
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.AiProviderConfig
import com.iky.dsmgr.core.model.QueuedAgentPrompt
import com.iky.dsmgr.core.model.SslPolicy
import com.iky.dsmgr.core.network.DsmJson
import com.iky.dsmgr.core.network.createPlatformHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.isActive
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
    val isStreaming: StateFlow<Boolean>
    val sessions: StateFlow<List<AgentSessionSummary>>
    val activeSessionId: StateFlow<String?>
    val contextUsage: StateFlow<AgentContextUsage>
    val sessionStats: StateFlow<AgentSessionStats>
    val queuedPrompts: StateFlow<List<QueuedAgentPrompt>>
        get() = EmptyQueuedPromptsFlow
    val approvalMode: StateFlow<AgentApprovalMode>
        get() = DefaultApprovalModeFlow

    fun sendMessage(userPrompt: String)
    fun enqueuePrompt(userPrompt: String) {}
    fun updateQueuedPrompt(id: String, newText: String) {}
    fun removeQueuedPrompt(id: String) {}
    fun clearQueuedPrompts() {}
    fun setEditingQueuedPrompt(id: String?) {}
    fun sendQueuedPromptNow(id: String) {}
    fun setApprovalMode(mode: AgentApprovalMode) {}
    fun retryLastTurn()
    fun continueInterruptedTurn()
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

private val EmptyQueuedPromptsFlow: StateFlow<List<QueuedAgentPrompt>> = MutableStateFlow(emptyList())
private val DefaultApprovalModeFlow: StateFlow<AgentApprovalMode> = MutableStateFlow(AgentApprovalMode.MANUAL)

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
    private sealed interface PendingApprovalSignal {
        data class Decided(
            val approved: Boolean,
            val source: AgentToolApprovalSource,
        ) : PendingApprovalSignal

        data object ReEvaluateWithAi : PendingApprovalSignal
    }

    private val stateMutex = Mutex()
    private val approvalMutex = Mutex()
    private val pendingApprovals = mutableMapOf<String, CompletableDeferred<PendingApprovalSignal>>()
    private var activeReviewJob: Job? = null

    // Guarded by stateMutex
    private val llmHistory = mutableListOf<JsonObject>()
    private val indexById = LinkedHashMap<String, PersistedAgentSessionIndexEntry>()
    private var currentNamespace: String = resolveNamespace()
    private var currentCompactionCount: Int = 0
    private var currentStats: AgentSessionStats = AgentSessionStats()
    private var currentApprovalMode: AgentApprovalMode = AgentApprovalMode.MANUAL
    private var namespaceInitialized: Boolean = false

    private val toolsSchemaOverheadTokens: Int by lazy {
        AgentContextManager.estimateTextTokens(toolRegistry.toOpenAiToolsJson().toString())
    }

    private val _messages = MutableStateFlow<List<AgentMessage>>(emptyList())
    override val messages: StateFlow<List<AgentMessage>> = _messages.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    override val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isStreaming = MutableStateFlow(false)
    override val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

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

    private val _sessionStats = MutableStateFlow(AgentSessionStats())
    override val sessionStats: StateFlow<AgentSessionStats> = _sessionStats.asStateFlow()

    private data class QueueState(
        val items: List<QueuedAgentPrompt> = emptyList(),
        val editingId: String? = null,
        val resumeDrainEpoch: Long? = null,
        val autoDrainPaused: Boolean = false,
    )

    private val queueState = MutableStateFlow(QueueState())
    private val _queuedPrompts = MutableStateFlow<List<QueuedAgentPrompt>>(emptyList())
    override val queuedPrompts: StateFlow<List<QueuedAgentPrompt>> = _queuedPrompts.asStateFlow()

    private val _approvalMode = MutableStateFlow(AgentApprovalMode.MANUAL)
    override val approvalMode: StateFlow<AgentApprovalMode> = _approvalMode.asStateFlow()

    // Lock-free pending approval mode handoff so rapid setApprovalMode -> selectSession/init never loses writes
    private val pendingModeBySession = MutableStateFlow<Map<String, AgentApprovalMode>>(emptyMap())
    private val pendingPreInitMode = MutableStateFlow<AgentApprovalMode?>(null)

    // Lock-free atomic counters (CAS via MutableStateFlow.updateAndGet)
    private val epochCounter = MutableStateFlow(0L)
    private val idCounter = MutableStateFlow(0L)
    private val approvalModeSeq = MutableStateFlow(0L)

    @Volatile
    private var activeJob: Job? = null

    private inline fun updateQueueState(transform: (QueueState) -> QueueState): QueueState {
        val next = queueState.updateAndGet(transform)
        _queuedPrompts.value = next.items
        return next
    }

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
        approvalModeSeq.updateAndGet { it + 1L }
        val jobToCancel = activeJob
        activeJob = null
        jobToCancel?.cancel()
        _isStreaming.value = false
        _isBusy.value = false
        updateQueueState { QueueState() }
        return nextEpoch
    }

    private suspend fun ensureNamespaceSyncedLocked() {
        val nextNs = resolveNamespace()
        if (!namespaceInitialized || nextNs != currentNamespace) {
            if (namespaceInitialized) {
                persistCurrentSessionLocked()
            }
            loadNamespaceLocked(nextNs)
            namespaceInitialized = true
        }
    }

    private fun onNasSessionChanged() {
        bumpEpochAndCancelActive()
        pendingModeBySession.value = emptyMap()
        pendingPreInitMode.value = null
        serviceScope.launch {
            cancelAllPendingApprovals()
            stateMutex.withLock {
                ensureNamespaceSyncedLocked()
            }
        }
    }

    override fun sendMessage(userPrompt: String) {
        val clean = userPrompt.trim()
        if (clean.isEmpty()) return
        startTurnWithPrompt(
            clean = clean,
            enqueueOnBusy = true,
            reinsertFrontOnBusy = null,
            expectedEpoch = null,
            clearAutoDrainPause = false,
        )
    }

    override fun enqueuePrompt(userPrompt: String) {
        val clean = userPrompt.trim()
        if (clean.isEmpty()) return
        val qs = queueState.value
        if (!_isBusy.value && qs.items.isEmpty() && qs.editingId == null) {
            startTurnWithPrompt(
                clean = clean,
                enqueueOnBusy = true,
                reinsertFrontOnBusy = null,
                expectedEpoch = null,
                clearAutoDrainPause = true,
            )
            return
        }
        val epoch = epochCounter.value
        val item = QueuedAgentPrompt(
            id = nextId("q"),
            text = clean,
            createdAtEpochMs = currentEpochMillis(),
        )
        val after = updateQueueState { s -> s.copy(items = s.items + item) }
        // Close TOCTOU window if the active turn finished just as we appended.
        if (!_isBusy.value && !after.autoDrainPaused) {
            tryDrainNextQueuedPrompt(epoch)
        }
    }

    override fun updateQueuedPrompt(id: String, newText: String) {
        val clean = newText.trim()
        if (clean.isEmpty()) {
            removeQueuedPrompt(id)
            return
        }
        val epoch = epochCounter.value
        var shouldTryDrain = false
        updateQueueState { s ->
            shouldTryDrain = false
            val updatedItems = s.items.map { if (it.id == id) it.copy(text = clean) else it }
            val nextEditing = if (s.editingId == id) null else s.editingId
            val head = updatedItems.firstOrNull()
            if (s.resumeDrainEpoch == epoch && !s.autoDrainPaused && head != null && head.id != nextEditing) {
                shouldTryDrain = true
                s.copy(items = updatedItems, editingId = nextEditing, resumeDrainEpoch = null)
            } else {
                s.copy(items = updatedItems, editingId = nextEditing)
            }
        }
        if (shouldTryDrain && !_isBusy.value) {
            tryDrainNextQueuedPrompt(epoch)
        }
    }

    override fun removeQueuedPrompt(id: String) {
        val epoch = epochCounter.value
        var shouldTryDrain = false
        updateQueueState { s ->
            shouldTryDrain = false
            val updatedItems = s.items.filterNot { it.id == id }
            val nextEditing = if (s.editingId == id) null else s.editingId
            val head = updatedItems.firstOrNull()
            if (s.resumeDrainEpoch == epoch && !s.autoDrainPaused && head != null && head.id != nextEditing) {
                shouldTryDrain = true
                s.copy(items = updatedItems, editingId = nextEditing, resumeDrainEpoch = null)
            } else {
                s.copy(
                    items = updatedItems,
                    editingId = nextEditing,
                    resumeDrainEpoch = if (updatedItems.isEmpty()) null else s.resumeDrainEpoch,
                )
            }
        }
        if (shouldTryDrain && !_isBusy.value) {
            tryDrainNextQueuedPrompt(epoch)
        }
    }

    override fun clearQueuedPrompts() {
        updateQueueState { s ->
            s.copy(
                items = emptyList(),
                editingId = null,
                resumeDrainEpoch = null,
                autoDrainPaused = false,
            )
        }
    }

    override fun setEditingQueuedPrompt(id: String?) {
        val epoch = epochCounter.value
        var shouldTryDrain = false
        updateQueueState { s ->
            shouldTryDrain = false
            val head = s.items.firstOrNull()
            if (s.resumeDrainEpoch == epoch && !s.autoDrainPaused && head != null && head.id != id) {
                shouldTryDrain = true
                s.copy(editingId = id, resumeDrainEpoch = null)
            } else {
                s.copy(editingId = id)
            }
        }
        if (shouldTryDrain && !_isBusy.value) {
            tryDrainNextQueuedPrompt(epoch)
        }
    }

    override fun sendQueuedPromptNow(id: String) {
        val epoch = epochCounter.value
        var popped: QueuedAgentPrompt? = null
        updateQueueState { s ->
            popped = null
            val found = s.items.firstOrNull { it.id == id }
            if (found != null) {
                popped = found
                s.copy(
                    items = s.items.filterNot { it.id == id },
                    editingId = if (s.editingId == id) null else s.editingId,
                    resumeDrainEpoch = null,
                    autoDrainPaused = false,
                )
            } else {
                s
            }
        }
        val target = popped ?: return
        startTurnWithPrompt(
            clean = target.text,
            enqueueOnBusy = false,
            reinsertFrontOnBusy = target,
            expectedEpoch = epoch,
            clearAutoDrainPause = true,
        )
    }

    private fun tryDrainNextQueuedPrompt(expectedEpoch: Long) {
        if (epochCounter.value != expectedEpoch || _isBusy.value) return
        var popped: QueuedAgentPrompt? = null
        updateQueueState { s ->
            popped = null
            if (epochCounter.value != expectedEpoch || s.autoDrainPaused) {
                s
            } else {
                val head = s.items.firstOrNull()
                when {
                    head == null -> s.copy(resumeDrainEpoch = null)
                    head.id == s.editingId -> s.copy(resumeDrainEpoch = expectedEpoch)
                    else -> {
                        popped = head
                        s.copy(items = s.items.drop(1), resumeDrainEpoch = null)
                    }
                }
            }
        }
        val next = popped ?: return
        startTurnWithPrompt(
            clean = next.text,
            enqueueOnBusy = false,
            reinsertFrontOnBusy = next,
            expectedEpoch = expectedEpoch,
            clearAutoDrainPause = true,
        )
    }

    private fun startTurnWithPrompt(
        clean: String,
        enqueueOnBusy: Boolean,
        reinsertFrontOnBusy: QueuedAgentPrompt?,
        expectedEpoch: Long?,
        clearAutoDrainPause: Boolean,
    ) {
        if (expectedEpoch != null && epochCounter.value != expectedEpoch) return
        if (!_isBusy.compareAndSet(expect = false, update = true)) {
            if (reinsertFrontOnBusy != null) {
                if (expectedEpoch == null || epochCounter.value == expectedEpoch) {
                    updateQueueState { s ->
                        if (expectedEpoch != null && epochCounter.value != expectedEpoch) s
                        else s.copy(items = listOf(reinsertFrontOnBusy) + s.items)
                    }
                }
            } else if (enqueueOnBusy) {
                val epoch = epochCounter.value
                val item = QueuedAgentPrompt(
                    id = nextId("q"),
                    text = clean,
                    createdAtEpochMs = currentEpochMillis(),
                )
                val after = updateQueueState { s -> s.copy(items = s.items + item) }
                if (!_isBusy.value && !after.autoDrainPaused) {
                    tryDrainNextQueuedPrompt(epoch)
                }
            }
            return
        }

        val epochAtStart = epochCounter.value
        if (expectedEpoch != null && epochAtStart != expectedEpoch) {
            _isBusy.value = false
            return
        }

        // Only clear autoDrainPaused if explicitly requested (e.g. queue-initiated turn) or no paused items remain.
        // Preserves user's explicit Stop pause when they manually send an ad-hoc prompt while stopped items wait.
        updateQueueState { s ->
            val nextPaused = if (clearAutoDrainPause || s.items.isEmpty()) false else s.autoDrainPaused
            s.copy(autoDrainPaused = nextPaused, resumeDrainEpoch = null)
        }
        val config = preferencesRepository.aiConfig.value

        val launchedJob = serviceScope.launch(start = CoroutineStart.LAZY) {
            val selfJob = coroutineContext[Job]
            var assistantMsgId: String? = null
            var turnCompletedCleanly = false
            try {
                val createdAssistantId = stateMutex.withLock {
                    if (epochCounter.value != epochAtStart) return@withLock null
                    ensureNamespaceSyncedLocked()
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

                runAgentLoop(
                    config = config,
                    userPrompt = clean,
                    assistantMsgId = createdAssistantId,
                    epochAtStart = epochAtStart,
                    onCompletedCleanly = { turnCompletedCleanly = true },
                )
            } catch (t: Throwable) {
                val asstId = assistantMsgId
                if (asstId != null && epochCounter.value == epochAtStart) {
                    val rt = runtimeStrings()
                    if (t is CancellationException) {
                        updateAssistantMessage(asstId) { msg ->
                            msg.copy(
                                isRunning = false,
                                isInterrupted = true,
                                errorText = msg.errorText ?: rt.stoppedGeneration,
                                toolCalls = finalizeUnfinishedToolCalls(msg.toolCalls, rt.stoppedGeneration),
                            )
                        }
                    } else {
                        updateAssistantMessage(asstId) { msg ->
                            msg.copy(
                                isRunning = false,
                                isInterrupted = true,
                                errorText = t.message ?: rt.requestFailed,
                                toolCalls = finalizeUnfinishedToolCalls(msg.toolCalls, rt.interrupted),
                            )
                        }
                    }
                }
            } finally {
                var shouldDrainNext = false
                withContext(NonCancellable) {
                    cancelAllPendingApprovals()
                    if (epochCounter.value == epochAtStart) {
                        stateMutex.withLock {
                            if (epochCounter.value == epochAtStart) {
                                _sessionStats.value = currentStats
                                persistCurrentSessionLocked()
                                refreshContextUsageLocked()
                            }
                        }
                    }
                    if (activeJob === selfJob) {
                        activeJob = null
                        _isStreaming.value = false
                        val qs = if (!turnCompletedCleanly) {
                            updateQueueState { it.copy(autoDrainPaused = true, resumeDrainEpoch = null) }
                        } else {
                            queueState.value
                        }
                        _isBusy.value = false
                        shouldDrainNext = turnCompletedCleanly &&
                            epochCounter.value == epochAtStart &&
                            !qs.autoDrainPaused
                    }
                }
                if (shouldDrainNext) {
                    tryDrainNextQueuedPrompt(epochAtStart)
                }
            }
        }
        activeJob = launchedJob
        launchedJob.start()
    }

    override fun retryLastTurn() {
        val epochAtStart = epochCounter.value
        val snapshot = _messages.value
        val lastNonSystemIdx = snapshot.indexOfLast { it.role != AgentRole.SYSTEM }
        if (lastNonSystemIdx < 0) return
        val lastAsst = snapshot[lastNonSystemIdx]
            .takeIf { it.role == AgentRole.ASSISTANT && !it.isRunning && (it.errorText != null || it.isInterrupted) }
            ?: return
        if (lastAsst.hasPartialProgress) {
            continueInterruptedTurn()
            return
        }
        val lastUser = snapshot.subList(0, lastNonSystemIdx).lastOrNull { it.role == AgentRole.USER } ?: return
        val prompt = lastUser.text.trim()
        if (prompt.isEmpty()) return
        if (!_isBusy.compareAndSet(expect = false, update = true)) return

        updateQueueState { s ->
            val nextPaused = if (s.items.isEmpty()) false else s.autoDrainPaused
            s.copy(autoDrainPaused = nextPaused, resumeDrainEpoch = null)
        }
        val config = preferencesRepository.aiConfig.value
        val targetAsstId = lastAsst.id

        val launchedJob = serviceScope.launch(start = CoroutineStart.LAZY) {
            val selfJob = coroutineContext[Job]
            var turnCompletedCleanly = false
            try {
                val ready = stateMutex.withLock {
                    if (epochCounter.value != epochAtStart) return@withLock false
                    if (!namespaceInitialized) {
                        loadNamespaceLocked(resolveNamespace())
                        namespaceInitialized = true
                    }
                    val currentLastNonSystem = _messages.value.lastOrNull { it.role != AgentRole.SYSTEM }
                    if (currentLastNonSystem?.id != targetAsstId || currentLastNonSystem.isRunning) {
                        return@withLock false
                    }
                    updateAssistantMessage(targetAsstId) {
                        it.copy(
                            text = "",
                            toolCalls = emptyList(),
                            isRunning = config.isConfigured,
                            isInterrupted = false,
                            errorText = if (config.isConfigured) null else runtimeStrings().notConfiguredError,
                            createdAtEpochMs = currentEpochMillis(),
                        )
                    }
                    if (!config.isConfigured) {
                        persistCurrentSessionLocked()
                        return@withLock false
                    }
                    true
                }
                if (!ready) return@launch

                runAgentLoop(
                    config = config,
                    userPrompt = prompt,
                    assistantMsgId = targetAsstId,
                    epochAtStart = epochAtStart,
                    onCompletedCleanly = { turnCompletedCleanly = true },
                )
            } catch (t: Throwable) {
                if (epochCounter.value == epochAtStart) {
                    val rt = runtimeStrings()
                    val errText = if (t is CancellationException) rt.stoppedGeneration else (t.message ?: rt.requestFailed)
                    val toolReason = if (t is CancellationException) rt.stoppedGeneration else rt.interrupted
                    updateAssistantMessage(targetAsstId) { msg ->
                        msg.copy(
                            isRunning = false,
                            isInterrupted = true,
                            errorText = msg.errorText ?: errText,
                            toolCalls = finalizeUnfinishedToolCalls(msg.toolCalls, toolReason),
                        )
                    }
                }
            } finally {
                var shouldDrainNext = false
                withContext(NonCancellable) {
                    cancelAllPendingApprovals()
                    if (epochCounter.value == epochAtStart) {
                        stateMutex.withLock {
                            if (epochCounter.value == epochAtStart) {
                                _sessionStats.value = currentStats
                                persistCurrentSessionLocked()
                                refreshContextUsageLocked()
                            }
                        }
                    }
                    if (activeJob === selfJob) {
                        activeJob = null
                        _isStreaming.value = false
                        val qs = if (!turnCompletedCleanly) {
                            updateQueueState { it.copy(autoDrainPaused = true, resumeDrainEpoch = null) }
                        } else {
                            queueState.value
                        }
                        _isBusy.value = false
                        shouldDrainNext = turnCompletedCleanly &&
                            epochCounter.value == epochAtStart &&
                            !qs.autoDrainPaused
                    }
                }
                if (shouldDrainNext) {
                    tryDrainNextQueuedPrompt(epochAtStart)
                }
            }
        }
        activeJob = launchedJob
        launchedJob.start()
    }

    override fun continueInterruptedTurn() {
        sendMessage(runtimeStrings().continuePrompt)
    }

    override fun approveToolCall(callId: String, approved: Boolean) {
        serviceScope.launch {
            val deferred = approvalMutex.withLock { pendingApprovals.remove(callId) }
            deferred?.complete(
                PendingApprovalSignal.Decided(
                    approved = approved,
                    source = AgentToolApprovalSource.MANUAL,
                ),
            )
        }
    }

    override fun setApprovalMode(mode: AgentApprovalMode) {
        val targetSessionId = _activeSessionId.value
        val previous = _approvalMode.value
        val seq = approvalModeSeq.updateAndGet { it + 1L }
        _approvalMode.value = mode
        if (targetSessionId != null) {
            pendingModeBySession.update { it + (targetSessionId to mode) }
        } else {
            pendingPreInitMode.value = mode
        }
        serviceScope.launch {
            if (approvalModeSeq.value == seq) {
                when (mode) {
                    AgentApprovalMode.FULL_AUTO -> {
                        val (waiting, reviewJob) = approvalMutex.withLock {
                            if (approvalModeSeq.value != seq) {
                                emptyList<CompletableDeferred<PendingApprovalSignal>>() to null
                            } else {
                                val copy = pendingApprovals.values.toList()
                                pendingApprovals.clear()
                                val job = activeReviewJob
                                activeReviewJob = null
                                copy to job
                            }
                        }
                        reviewJob?.cancel()
                        waiting.forEach {
                            it.complete(
                                PendingApprovalSignal.Decided(
                                    approved = true,
                                    source = AgentToolApprovalSource.FULL_AUTO,
                                ),
                            )
                        }
                    }
                    AgentApprovalMode.AI_AUTO_REVIEW -> {
                        if (previous != AgentApprovalMode.AI_AUTO_REVIEW) {
                            val waiting = approvalMutex.withLock {
                                if (approvalModeSeq.value != seq) {
                                    emptyList()
                                } else {
                                    val copy = pendingApprovals.values.toList()
                                    pendingApprovals.clear()
                                    copy
                                }
                            }
                            waiting.forEach { it.complete(PendingApprovalSignal.ReEvaluateWithAi) }
                        }
                    }
                    AgentApprovalMode.MANUAL -> {
                        val reviewJob = approvalMutex.withLock {
                            if (approvalModeSeq.value != seq) {
                                null
                            } else {
                                val job = activeReviewJob
                                activeReviewJob = null
                                job
                            }
                        }
                        reviewJob?.cancel()
                    }
                }
            }
            stateMutex.withLock {
                ensureNamespaceSyncedLocked()
                val resolvedTargetId = targetSessionId ?: _activeSessionId.value ?: return@withLock
                var pending: AgentApprovalMode? = null
                pendingModeBySession.update { map ->
                    pending = map[resolvedTargetId]
                    if (pending != null) map - resolvedTargetId else map
                }
                val modeToApply = pending
                    ?: if (resolvedTargetId == _activeSessionId.value && approvalModeSeq.value == seq) mode else null
                if (modeToApply != null) {
                    if (resolvedTargetId == _activeSessionId.value) {
                        currentApprovalMode = modeToApply
                        _approvalMode.value = modeToApply
                        persistCurrentSessionLocked()
                    } else {
                        val existing = indexById[resolvedTargetId]
                        if (existing != null && existing.approvalMode != modeToApply) {
                            val loaded = sessionStore.loadSession(currentNamespace, resolvedTargetId)
                                ?: PersistedAgentSession(
                                    id = existing.id,
                                    title = existing.title,
                                    createdAtEpochMs = existing.createdAtEpochMs,
                                    updatedAtEpochMs = existing.updatedAtEpochMs,
                                    compactionCount = existing.compactionCount,
                                    approvalMode = existing.approvalMode,
                                )
                            val updated = loaded.copy(approvalMode = modeToApply)
                            indexById[resolvedTargetId] = existing.copy(approvalMode = modeToApply)
                            sessionStore.saveSession(
                                currentNamespace,
                                updated,
                                existing.estimatedTokens,
                                markAsActive = false,
                            )
                            publishSessionsLocked()
                        }
                    }
                }
            }
        }
    }

    override fun stop() {
        updateQueueState { it.copy(autoDrainPaused = true, resumeDrainEpoch = null) }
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
                currentStats = AgentSessionStats()
                _sessionStats.value = currentStats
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
                        approvalMode = currentApprovalMode,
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
                            approvalMode = entry.approvalMode,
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
                pendingModeBySession.update { it - sessionId }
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
                                approvalMode = fallbackEntry.approvalMode,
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
                approvalMode = entry.approvalMode,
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
            val preferCompletionTokens = AgentRiskReviewer.prefersMaxCompletionTokens(config.model)
            executeTestConnectionRequest(
                httpClient = httpClient,
                config = config,
                useMaxCompletionTokens = preferCompletionTokens,
                allowTokenParamFallback = true,
            )
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            Result.failure(t)
        } finally {
            runCatching { httpClient.close() }
        }
    }

    private suspend fun executeTestConnectionRequest(
        httpClient: HttpClient,
        config: AiProviderConfig,
        useMaxCompletionTokens: Boolean,
        allowTokenParamFallback: Boolean,
    ): Result<String> {
        val payload = buildJsonObject {
            put("model", config.model.trim())
            if (useMaxCompletionTokens) {
                put("max_completion_tokens", 16)
            } else {
                put("max_tokens", 16)
            }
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
            if (allowTokenParamFallback && AgentRiskReviewer.isTokenLimitParamError(resp.status.value, body)) {
                return executeTestConnectionRequest(
                    httpClient = httpClient,
                    config = config,
                    useMaxCompletionTokens = !useMaxCompletionTokens,
                    allowTokenParamFallback = false,
                )
            }
            return Result.failure(IllegalStateException("HTTP ${resp.status.value}: ${body.take(240)}"))
        }
        val root = runCatching { DsmJson.parseToJsonElement(body) as? JsonObject }.getOrNull()
        val reply = extractAssistantReply(root)?.first?.takeIf { it.isNotBlank() }
            ?: AgentRiskReviewer.extractCompletionContent(body)?.takeIf { it.isNotBlank() }
            ?: "OK"
        return Result.success(reply)
    }

    private suspend fun runAgentLoop(
        config: AiProviderConfig,
        userPrompt: String,
        assistantMsgId: String,
        epochAtStart: Long,
        onCompletedCleanly: () -> Unit = {},
    ) {
        val turnUserMessage = buildJsonObject {
            put("role", "user")
            put("content", userPrompt)
        }
        val addedSystemPrompt = stateMutex.withLock {
            if (epochCounter.value != epochAtStart) return
            val insertedSystem = if (llmHistory.isEmpty()) {
                llmHistory.add(
                    buildJsonObject {
                        put("role", "system")
                        put("content", buildSystemPrompt())
                    },
                )
                true
            } else {
                false
            }
            llmHistory.add(turnUserMessage)
            refreshContextUsageLocked()
            insertedSystem
        }

        val sslPolicy = if (config.isLocalEndpoint) SslPolicy.TRUST_ALL else SslPolicy.STRICT_CA
        val httpClient = createPlatformHttpClient(sslPolicy = sslPolicy)
        val toolsJson = toolRegistry.toOpenAiToolsJson()
        var producedAssistantTurn = false
        var completedCleanly = false
        var textBeforeCurrentRound = ""
        var round = 0
        val pendingImages = mutableListOf<AgentImageAttachment>()

        try {
            while (round < MAX_TOOL_ROUNDS) {
                round++
                textBeforeCurrentRound = _messages.value
                    .firstOrNull { it.id == assistantMsgId }
                    ?.text
                    .orEmpty()

                ensureContextWithinBudget(httpClient, config, epochAtStart)
                if (epochCounter.value != epochAtStart) return

                val imagesForRound = pendingImages.toList()
                pendingImages.clear()

                val (messagesSnapshot, initialEstimatedInput) = stateMutex.withLock {
                    if (epochCounter.value != epochAtStart) return
                    val base = llmHistory.toMutableList()
                    if (imagesForRound.isNotEmpty()) {
                        base.add(buildImageAttachmentUserMessage(imagesForRound))
                    }
                    JsonArray(base) to (estimateCurrentTokensLocked() + imagesForRound.size * ESTIMATED_TOKENS_PER_IMAGE)
                }
                var estimatedInputForRound = initialEstimatedInput

                var streamedReply = executeChatCompletionStreaming(
                    httpClient = httpClient,
                    config = config,
                    messagesSnapshot = messagesSnapshot,
                    toolsJson = toolsJson,
                    assistantMsgId = assistantMsgId,
                    epochAtStart = epochAtStart,
                    includeUsageOption = true,
                )

                if (epochCounter.value != epochAtStart) return

                // Graceful fallback when a text-only model rejects multimodal image_url blocks
                if (streamedReply.errorMessage != null &&
                    imagesForRound.isNotEmpty() &&
                    isMultimodalUnsupportedError(streamedReply.errorMessage!!, streamedReply.httpStatusCode)
                ) {
                    updateAssistantMessage(assistantMsgId) {
                        it.copy(text = textBeforeCurrentRound)
                    }
                    val (fallbackSnapshot, fallbackEstimate) = stateMutex.withLock {
                        if (epochCounter.value != epochAtStart) return
                        val base = llmHistory.toMutableList()
                        base.add(buildMultimodalFallbackUserMessage(imagesForRound))
                        JsonArray(base) to estimateCurrentTokensLocked()
                    }
                    estimatedInputForRound = fallbackEstimate
                    streamedReply = executeChatCompletionStreaming(
                        httpClient = httpClient,
                        config = config,
                        messagesSnapshot = fallbackSnapshot,
                        toolsJson = toolsJson,
                        assistantMsgId = assistantMsgId,
                        epochAtStart = epochAtStart,
                        includeUsageOption = true,
                    )
                    if (epochCounter.value != epochAtStart) return
                }

                if (streamedReply.errorMessage != null) {
                    updateAssistantMessage(assistantMsgId) {
                        it.copy(isRunning = false, isInterrupted = true, errorText = streamedReply.errorMessage)
                    }
                    return
                }

                val reply = streamedReply.reply ?: error("Empty response from model")
                val contentText = reply.content
                val rawToolCalls = reply.toolCalls
                val rawMessageObj = reply.assistantMessageJson

                if (contentText.isBlank() && rawToolCalls.isEmpty()) {
                    updateAssistantMessage(assistantMsgId) {
                        it.copy(isRunning = false, isInterrupted = true, errorText = runtimeStrings().requestFailed)
                    }
                    return
                }

                // Record round usage, cache statistics, and final output speed (tok/s)
                stateMutex.withLock {
                    if (epochCounter.value != epochAtStart) return
                    val apiUsage = reply.usage
                    val inTokens = apiUsage?.promptTokens ?: estimatedInputForRound
                    val outTokens = apiUsage?.completionTokens ?: AgentContextManager.estimateTextTokens(
                        contentText + rawToolCalls.joinToString("") { it.name + it.argumentsJson },
                    )
                    val cachedTokens = apiUsage?.cachedTokens ?: 0
                    val durationMs = streamedReply.generationDurationMs
                    val computedSpeed = if (outTokens > 0 && durationMs != null && durationMs >= 50L) {
                        ((outTokens.toFloat() * 1000f) / durationMs.toFloat()).takeIf { it.isFinite() && it > 0f }
                    } else {
                        null
                    }
                    currentStats = currentStats.copy(
                        requestRounds = currentStats.requestRounds + 1,
                        lastInputTokens = inTokens,
                        lastOutputTokens = outTokens,
                        lastCachedTokens = cachedTokens,
                        totalInputTokens = currentStats.totalInputTokens + inTokens.toLong(),
                        totalOutputTokens = currentStats.totalOutputTokens + outTokens.toLong(),
                        totalCachedTokens = currentStats.totalCachedTokens + cachedTokens.toLong(),
                        usageReportedByApi = currentStats.usageReportedByApi || (apiUsage != null),
                        lastTokensPerSecond = computedSpeed ?: currentStats.lastTokensPerSecond,
                    )
                    _sessionStats.value = currentStats
                }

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
                        completedCleanly = true
                        refreshContextUsageLocked()
                    }
                    updateAssistantMessage(assistantMsgId) {
                        it.copy(text = contentText, isRunning = false, isInterrupted = false)
                    }
                    onCompletedCleanly()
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
                val completedToolIdsInRound = mutableSetOf<String>()
                try {
                    for (call in rawToolCalls) {
                        if (epochCounter.value != epochAtStart) return
                        val tool = toolRegistry.find(call.name)
                        if (tool == null) {
                            val notFound = "Unknown tool: ${call.name}"
                            stateMutex.withLock {
                                if (epochCounter.value != epochAtStart) return
                                llmHistory.add(buildToolResultMessage(call.id, notFound))
                                completedToolIdsInRound.add(call.id)
                            }
                            continue
                        }

                        val rawArgs = call.argumentsJson.trim()
                        val argsObj = if (rawArgs.isEmpty()) {
                            JsonObject(emptyMap())
                        } else {
                            runCatching {
                                DsmJson.parseToJsonElement(rawArgs) as? JsonObject
                            }.getOrNull()
                        }
                        if (argsObj == null) {
                            val parseErr = "Invalid JSON arguments for tool '${tool.name}'. Please retry with valid JSON object arguments."
                            stateMutex.withLock {
                                if (epochCounter.value != epochAtStart) return
                                llmHistory.add(buildToolResultMessage(call.id, parseErr))
                                completedToolIdsInRound.add(call.id)
                            }
                            continue
                        }

                        val risk = tool.riskFor(argsObj)
                        val modeAtToolStart = _approvalMode.value
                        val initialStatus = when {
                            risk == AgentToolRisk.READ_ONLY -> AgentToolCallStatus.RUNNING
                            modeAtToolStart == AgentApprovalMode.FULL_AUTO -> AgentToolCallStatus.RUNNING
                            modeAtToolStart == AgentApprovalMode.AI_AUTO_REVIEW -> AgentToolCallStatus.REVIEWING
                            else -> AgentToolCallStatus.PENDING_APPROVAL
                        }
                        val lang = preferencesRepository.language.value
                        val isShellTool = tool.name == "exec_container_shell" || tool.name == "exec_host_shell"
                        val shellCommand = if (isShellTool) {
                            (argsObj["command"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                        } else {
                            null
                        }
                        val shellDescription = if (isShellTool) {
                            (argsObj["description"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                        } else {
                            null
                        }
                        val record = AgentToolCallRecord(
                            id = call.id,
                            toolName = tool.name,
                            displayTitle = AgentToolLocalizer.titleFor(tool, lang),
                            argumentsSummary = AgentToolLocalizer.summaryFor(tool, argsObj, lang),
                            argumentsPreview = tool.previewFor(argsObj),
                            risk = risk,
                            status = initialStatus,
                            commandText = shellCommand,
                            commandDescription = shellDescription,
                            approvalSource = if (risk != AgentToolRisk.READ_ONLY && modeAtToolStart == AgentApprovalMode.FULL_AUTO) {
                                AgentToolApprovalSource.FULL_AUTO
                            } else {
                                null
                            },
                        )
                        if (epochCounter.value == epochAtStart) {
                            updateAssistantMessage(assistantMsgId) { msg ->
                                msg.copy(toolCalls = msg.toolCalls + record)
                            }
                        }

                        var approved = false
                        var resolvedApprovalSource: AgentToolApprovalSource? = null
                        var resolvedReviewReason: String? = null

                        if (risk == AgentToolRisk.READ_ONLY) {
                            approved = true
                        } else {
                            var reviewedByAi = false
                            approvalLoop@ while (epochCounter.value == epochAtStart) {
                                when (_approvalMode.value) {
                                    AgentApprovalMode.FULL_AUTO -> {
                                        approved = true
                                        resolvedApprovalSource = AgentToolApprovalSource.FULL_AUTO
                                        break@approvalLoop
                                    }
                                    AgentApprovalMode.AI_AUTO_REVIEW -> {
                                        if (!reviewedByAi) {
                                            updateToolCall(assistantMsgId, call.id) {
                                                it.copy(status = AgentToolCallStatus.REVIEWING)
                                            }
                                            val effectiveGoal = resolveReviewUserGoal(userPrompt)
                                            val outcome = runInterruptibleAiReview(
                                                httpClient = httpClient,
                                                config = config,
                                                request = AgentRiskReviewRequest(
                                                    userGoal = effectiveGoal,
                                                    toolName = tool.name,
                                                    displayTitle = record.displayTitle,
                                                    risk = risk,
                                                    argumentsSummary = record.argumentsSummary,
                                                    argumentsPreview = record.argumentsPreview,
                                                    rawArgumentsJson = rawArgs.ifEmpty { "{}" },
                                                    commandText = shellCommand,
                                                    commandDescription = shellDescription,
                                                    language = lang,
                                                ),
                                            )
                                            if (epochCounter.value != epochAtStart) return
                                            if (outcome == null) {
                                                // Mode was switched away from AI_AUTO_REVIEW mid-flight; re-evaluate immediately.
                                                continue@approvalLoop
                                            }
                                            reviewedByAi = true
                                            resolvedReviewReason = outcome.reason

                                            when (_approvalMode.value) {
                                                AgentApprovalMode.FULL_AUTO -> {
                                                    approved = true
                                                    resolvedApprovalSource = AgentToolApprovalSource.FULL_AUTO
                                                    break@approvalLoop
                                                }
                                                AgentApprovalMode.AI_AUTO_REVIEW -> {
                                                    if (outcome.decision == AgentRiskReviewDecision.ALLOW) {
                                                        approved = true
                                                        resolvedApprovalSource = AgentToolApprovalSource.AI_AUTO_REVIEW
                                                        break@approvalLoop
                                                    }
                                                    updateToolCall(assistantMsgId, call.id) {
                                                        it.copy(
                                                            status = AgentToolCallStatus.PENDING_APPROVAL,
                                                            reviewReason = outcome.reason,
                                                        )
                                                    }
                                                }
                                                AgentApprovalMode.MANUAL -> {
                                                    updateToolCall(assistantMsgId, call.id) {
                                                        it.copy(
                                                            status = AgentToolCallStatus.PENDING_APPROVAL,
                                                            reviewReason = outcome.reason,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        val signal = awaitPendingApprovalSignal(
                                            callId = call.id,
                                            allowAiReEvaluate = !reviewedByAi,
                                        )
                                        if (epochCounter.value != epochAtStart) return
                                        when (signal) {
                                            is PendingApprovalSignal.Decided -> {
                                                approved = signal.approved
                                                resolvedApprovalSource = signal.source
                                                break@approvalLoop
                                            }
                                            PendingApprovalSignal.ReEvaluateWithAi -> continue@approvalLoop
                                        }
                                    }
                                    AgentApprovalMode.MANUAL -> {
                                        updateToolCall(assistantMsgId, call.id) {
                                            it.copy(status = AgentToolCallStatus.PENDING_APPROVAL)
                                        }
                                        val signal = awaitPendingApprovalSignal(
                                            callId = call.id,
                                            allowAiReEvaluate = !reviewedByAi,
                                        )
                                        if (epochCounter.value != epochAtStart) return
                                        when (signal) {
                                            is PendingApprovalSignal.Decided -> {
                                                approved = signal.approved
                                                resolvedApprovalSource = signal.source
                                                break@approvalLoop
                                            }
                                            PendingApprovalSignal.ReEvaluateWithAi -> continue@approvalLoop
                                        }
                                    }
                                }
                            }
                        }

                        if (epochCounter.value != epochAtStart) return

                        if (!approved) {
                            val rejectedMsg = "User declined to execute ${tool.name}."
                            updateToolCall(assistantMsgId, call.id) {
                                it.copy(
                                    status = AgentToolCallStatus.REJECTED,
                                    resultText = rejectedMsg,
                                    approvalSource = resolvedApprovalSource ?: AgentToolApprovalSource.MANUAL,
                                    reviewReason = resolvedReviewReason ?: it.reviewReason,
                                )
                            }
                            stateMutex.withLock {
                                if (epochCounter.value != epochAtStart) return
                                llmHistory.add(buildToolResultMessage(call.id, rejectedMsg))
                                completedToolIdsInRound.add(call.id)
                            }
                            continue
                        }

                        updateToolCall(assistantMsgId, call.id) {
                            it.copy(
                                status = AgentToolCallStatus.RUNNING,
                                approvalSource = resolvedApprovalSource ?: it.approvalSource,
                                reviewReason = resolvedReviewReason ?: it.reviewReason,
                            )
                        }

                        currentCoroutineContext().ensureActive()
                        if (epochCounter.value != epochAtStart) return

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

                        var finalToolContent = trimmedContent
                        if (!result.isError && result.attachedImages.isNotEmpty()) {
                            val remainingSlots = (MAX_ATTACHED_IMAGES_PER_ROUND - pendingImages.size).coerceAtLeast(0)
                            val attached = result.attachedImages.take(remainingSlots)
                            if (attached.isNotEmpty()) {
                                pendingImages.addAll(attached)
                            }
                            if (attached.size < result.attachedImages.size) {
                                finalToolContent += "\n[Note: Per-round image limit ($MAX_ATTACHED_IMAGES_PER_ROUND) reached; this image was not attached. Call ${tool.name} again in the next turn if needed.]"
                            }
                        }

                        updateToolCall(assistantMsgId, call.id) {
                            it.copy(
                                status = if (result.isError) AgentToolCallStatus.FAILED else AgentToolCallStatus.SUCCEEDED,
                                resultText = finalToolContent.take(6_000),
                            )
                        }
                        stateMutex.withLock {
                            if (epochCounter.value != epochAtStart) return
                            llmHistory.add(buildToolResultMessage(call.id, finalToolContent))
                            completedToolIdsInRound.add(call.id)
                            val updatedCounts = currentStats.toolCallCounts.toMutableMap()
                            updatedCounts[tool.name] = (updatedCounts[tool.name] ?: 0) + 1
                            currentStats = currentStats.copy(toolCallCounts = updatedCounts)
                            _sessionStats.value = currentStats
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
                                    if (completedToolIdsInRound.isNotEmpty()) {
                                        // Preserve already-completed tool results in this round and pad
                                        // remaining unexecuted tool_calls so OpenAI tool_calls protocol stays valid.
                                        for (call in rawToolCalls) {
                                            if (call.id !in completedToolIdsInRound) {
                                                llmHistory.add(
                                                    buildToolResultMessage(
                                                        call.id,
                                                        "Tool execution cancelled before running.",
                                                    ),
                                                )
                                            }
                                        }
                                        producedAssistantTurn = true
                                    } else {
                                        while (llmHistory.size > roundHistoryStart) {
                                            llmHistory.removeAt(llmHistory.lastIndex)
                                        }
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
                        isInterrupted = true,
                        text = it.text.ifBlank { runtimeStrings().maxRoundsReached(MAX_TOOL_ROUNDS) },
                    )
                }
            }
        } finally {
            // Reconcile llmHistory on failure / stream drop / user stop / max rounds:
            // - Zero progress (no completed tool rounds and no partial streamed text):
            //   roll back ONLY this turn's dangling user message so retries or next user prompts never send duplicate user turns.
            // - Partial progress (completed tool rounds and/or partial streamed text):
            //   preserve progress and append a clean closing assistant message (without raw network error noise)
            //   so both "Continue" and any next user message stay valid and context-aware.
            if (!completedCleanly) {
                withContext(NonCancellable) {
                    stateMutex.withLock {
                        if (epochCounter.value == epochAtStart) {
                            val currentUiText = _messages.value
                                .firstOrNull { it.id == assistantMsgId }
                                ?.text
                                .orEmpty()
                            val newRoundPartialText = if (round <= 1 || currentUiText != textBeforeCurrentRound) {
                                currentUiText.trim()
                            } else {
                                ""
                            }
                            if (!producedAssistantTurn && newRoundPartialText.isEmpty()) {
                                if (llmHistory.lastOrNull() == turnUserMessage) {
                                    llmHistory.removeAt(llmHistory.lastIndex)
                                    if (addedSystemPrompt &&
                                        llmHistory.size == 1 &&
                                        (llmHistory.first()["role"] as? JsonPrimitive)?.contentOrNull == "system"
                                    ) {
                                        llmHistory.clear()
                                    }
                                }
                            } else {
                                val lastRole = (llmHistory.lastOrNull()?.get("role") as? JsonPrimitive)?.contentOrNull
                                if (lastRole != "assistant") {
                                    val closingContent = if (newRoundPartialText.isNotEmpty()) {
                                        "$newRoundPartialText\n\n[Response interrupted before completion]"
                                    } else {
                                        "[Response interrupted after tool execution before final reply]"
                                    }
                                    llmHistory.add(
                                        buildJsonObject {
                                            put("role", "assistant")
                                            put("content", closingContent)
                                        },
                                    )
                                }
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
                                    "You are a concise NAS operations context compactor. Summarize the earlier conversation into structured bullet points in the same language as the user's conversation, preserving: (1) user goals, (2) confirmed NAS/container/disk/log facts & metrics, (3) actions already executed or declined, and (4) unresolved issues or next steps. Keep it under 600 words.",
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
                        approvalMode = entry.approvalMode,
                    )
                }
        } else {
            null
        } ?: createEmptySessionLocked()

        val preInitOverride = pendingPreInitMode.getAndUpdate { null }
        val effectiveActive = if (preInitOverride != null) {
            active.copy(approvalMode = preInitOverride)
        } else {
            active
        }

        activateSessionLocked(effectiveActive)
        if (preInitOverride != null) {
            persistCurrentSessionLocked()
        }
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
        currentStats = clean.stats
        _sessionStats.value = clean.stats
        currentApprovalMode = clean.approvalMode
        _approvalMode.value = clean.approvalMode
        indexById[clean.id] = AgentSessionStore.toIndexEntry(clean, estimateCurrentTokensLocked())
    }

    private suspend fun persistCurrentSessionLocked() {
        val activeId = _activeSessionId.value ?: return
        val existingEntry = indexById[activeId] ?: return
        var pendingMode: AgentApprovalMode? = null
        pendingModeBySession.update { map ->
            pendingMode = map[activeId]
            if (pendingMode != null) map - activeId else map
        }
        if (pendingMode != null) {
            currentApprovalMode = pendingMode!!
            _approvalMode.value = currentApprovalMode
        }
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
                stats = currentStats,
                approvalMode = currentApprovalMode,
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
                    approvalMode = if (isActive) currentApprovalMode else entry.approvalMode,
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
            appendLine("- Use available tools to inspect live NAS state instead of guessing: system overview & processes (list_system_processes), wait_seconds (to pause 1-120s after starting/restarting containers, packages, or VMs before checking logs/health), storage pools & per-disk temperatures/SMART (get_storage_health), Docker containers/images/OCI update checks & upgrades/Compose/shell, File Station files (browse, recursive search, view NAS images, read text files with optional start_line/end_line, partial edit_text_file, full write_text_file, copy/move, compress/extract archives, folders, rename/delete, empty recycle bin) & sharing links, Synology Photos (albums, create/add album items, system albums/categories, folders, search/list photos & videos, EXIF details, view_photo to visually inspect a photo/video preview, delete), DSM packages (including upgrade), Log Center system logs, Task Scheduler & Control Panel (shared folders, users, SSH, system notifications), VMM virtual machines, and Download Station tasks.")
            appendLine("- When modifying an existing text/config file, always call read_text_file first and prefer edit_text_file for targeted partial replacements instead of rewriting the whole file with write_text_file.")
            appendLine("- Before calling mutating or dangerous tools (e.g. exec_container_shell, create_container, control_container, create_compose_project, update_compose_project, control_compose_project, update_docker_image, manage_docker_image, edit_text_file, write_text_file, copy_or_move_files, manage_archive, delete_file, empty_recycle_bin, delete_photo, control_package, clear_dsm_notifications, update_ssh_settings, control_vmm_guest), explain briefly why it is needed; the app will ask the user to approve.")
            appendLine("- Keep container/host shell commands strictly non-interactive and concise (avoid top/vi/tail -f), and always provide a brief 1-sentence `description` (in the user's language) explaining what the command does when calling `exec_container_shell` or `exec_host_shell`.")
            appendLine("- Present findings clearly using concise Markdown (headings, bullet lists, tables, and fenced code blocks).")
        }
    }

    private data class ChatCompletionOutcome(
        val reply: StreamedAssistantReply? = null,
        val errorMessage: String? = null,
        val httpStatusCode: Int? = null,
        val generationDurationMs: Long? = null,
    )

    private suspend fun executeChatCompletionStreaming(
        httpClient: HttpClient,
        config: AiProviderConfig,
        messagesSnapshot: JsonArray,
        toolsJson: JsonArray,
        assistantMsgId: String,
        epochAtStart: Long,
        includeUsageOption: Boolean,
    ): ChatCompletionOutcome {
        val requestBody = buildJsonObject {
            put("model", config.model.trim())
            put("messages", messagesSnapshot)
            put("tools", toolsJson)
            put("tool_choice", "auto")
            put("stream", true)
            if (includeUsageOption) {
                put(
                    "stream_options",
                    buildJsonObject {
                        put("include_usage", true)
                    },
                )
            }
        }

        val requestStartMs = currentEpochMillis()
        var retryWithoutStreamOptions = false
        val outcome = httpClient.preparePost(config.chatCompletionsUrl) {
            timeout {
                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                socketTimeoutMillis = 90_000L
            }
            contentType(ContentType.Application.Json)
            // Explicitly disable transparent gzip (OkHttp auto-injects `Accept-Encoding: gzip` otherwise,
            // causing reverse proxies / gateways to gzip-buffer SSE chunks until `[DONE]`).
            header(HttpHeaders.Accept, "text/event-stream, application/json;q=0.9, */*;q=0.1")
            header(HttpHeaders.AcceptEncoding, "identity")
            header(HttpHeaders.CacheControl, "no-cache")
            if (config.apiKey.isNotBlank()) {
                header(HttpHeaders.Authorization, "Bearer ${config.apiKey.trim()}")
            }
            setBody(requestBody.toString())
        }.execute { response ->
            if (!response.status.isSuccess()) {
                val errRaw = response.bodyAsText()
                val isStreamOptionsUnsupported = includeUsageOption &&
                    response.status.value in setOf(400, 422) &&
                    (
                        errRaw.contains("stream_options", ignoreCase = true) ||
                            errRaw.contains("include_usage", ignoreCase = true) ||
                            errRaw.contains("extra_forbidden", ignoreCase = true)
                        )
                if (isStreamOptionsUnsupported) {
                    retryWithoutStreamOptions = true
                    return@execute ChatCompletionOutcome()
                }
                val errMsg = extractErrorMessage(errRaw) ?: "HTTP ${response.status.value}: ${errRaw.take(280)}"
                return@execute ChatCompletionOutcome(
                    errorMessage = errMsg,
                    httpStatusCode = response.status.value,
                )
            }

            val respContentType = response.contentType()?.toString().orEmpty()
            val declaredSse = respContentType.contains("text/event-stream", ignoreCase = true)
            val channel = response.bodyAsChannel()

            // Always sniff the first non-empty line incrementally:
            // - Proxies returning SSE under `text/plain` / `application/octet-stream` still stream live;
            // - Proxies returning raw JSON errors (`{"error":...}`) under `text/event-stream` are caught cleanly.
            var prefetchedLine: String? = null
            while (!channel.isClosedForRead) {
                if (epochCounter.value != epochAtStart) {
                    return@execute ChatCompletionOutcome()
                }
                val line = channel.readUTF8Line(MAX_SSE_LINE_CHARS) ?: break
                val cleaned = line.trimStart('\uFEFF').trim()
                if (cleaned.isNotEmpty()) {
                    prefetchedLine = cleaned
                    break
                }
            }
            if (prefetchedLine == null) {
                return@execute ChatCompletionOutcome(errorMessage = "Empty response from model")
            }
            val treatAsSse = !prefetchedLine.startsWith("{") && (declaredSse || looksLikeSseLine(prefetchedLine))

            if (!treatAsSse) {
                // Genuine non-streaming JSON response (read remaining lines from the same channel)
                val rawBuf = StringBuilder(prefetchedLine!!)
                while (!channel.isClosedForRead) {
                    if (epochCounter.value != epochAtStart) {
                        return@execute ChatCompletionOutcome()
                    }
                    val nextLine = channel.readUTF8Line(MAX_SSE_LINE_CHARS) ?: break
                    rawBuf.append('\n').append(nextLine)
                }
                val raw = rawBuf.toString()
                val elapsedMs = (currentEpochMillis() - requestStartMs).coerceAtLeast(50L)
                if (raw.lineSequence().any { it.trimStart('\uFEFF').trimStart().startsWith("data:") }) {
                    val acc = OpenAiSseAccumulator()
                    raw.lineSequence().forEach { line ->
                        val trimmed = line.trimStart('\uFEFF').trim()
                        if (trimmed.startsWith("data:")) {
                            acc.acceptDataPayload(trimmed.removePrefix("data:").trim())
                        }
                    }
                    acc.streamErrorMessage?.let { return@execute ChatCompletionOutcome(errorMessage = it) }
                    return@execute ChatCompletionOutcome(
                        reply = acc.buildResult(::nextId),
                        generationDurationMs = elapsedMs,
                    )
                }
                val root = runCatching { DsmJson.parseToJsonElement(raw) as? JsonObject }.getOrNull()
                    ?: return@execute ChatCompletionOutcome(errorMessage = "Invalid JSON response from model")
                extractErrorMessage(root)?.let { errMsg ->
                    return@execute ChatCompletionOutcome(errorMessage = errMsg)
                }
                val parsed = extractAssistantReply(root)
                    ?: return@execute ChatCompletionOutcome(errorMessage = "Empty choices in model response")
                val (content, toolCalls, rawMsg) = parsed
                val mappedTools = toolCalls.map { StreamedToolCall(it.id, it.name, it.argumentsJson) }
                return@execute ChatCompletionOutcome(
                    reply = StreamedAssistantReply(
                        content = content,
                        toolCalls = mappedTools,
                        assistantMessageJson = rawMsg,
                        usage = OpenAiSseAccumulator.extractUsageInfo(root),
                    ),
                    generationDurationMs = elapsedMs,
                )
            }

            val accumulator = OpenAiSseAccumulator()
            var firstOutputEpochMs: Long? = null
            var lastUiEmitMs = 0L
            var lastSpeedEmitMs = 0L
            var hasPendingUiDelta = false

            if (epochCounter.value == epochAtStart) {
                _isStreaming.value = true
            }
            try {
                while (prefetchedLine != null || !channel.isClosedForRead) {
                    if (epochCounter.value != epochAtStart) break
                    val line = if (prefetchedLine != null) {
                        val first = prefetchedLine!!
                        prefetchedLine = null
                        first
                    } else {
                        channel.readUTF8Line(MAX_SSE_LINE_CHARS) ?: break
                    }
                    val trimmed = line.trimStart('\uFEFF').trim()
                    if (trimmed.isEmpty() || trimmed.startsWith(":")) continue
                    if (!trimmed.startsWith("data:")) continue
                    val payload = trimmed.removePrefix("data:").trim()
                    if (payload == "[DONE]") break

                    val chunk = accumulator.acceptDataPayload(payload)
                    if (accumulator.streamErrorMessage != null) {
                        return@execute ChatCompletionOutcome(errorMessage = accumulator.streamErrorMessage)
                    }
                    if (chunk.hasAnyOutput) {
                        val now = currentEpochMillis()
                        if (firstOutputEpochMs == null) firstOutputEpochMs = now

                        if (!chunk.textDelta.isNullOrEmpty()) {
                            hasPendingUiDelta = true
                            if (now - lastUiEmitMs >= STREAM_UI_THROTTLE_MS) {
                                val snapshotText = accumulator.currentContent
                                if (epochCounter.value == epochAtStart) {
                                    updateAssistantMessage(assistantMsgId) { it.copy(text = snapshotText) }
                                }
                                lastUiEmitMs = now
                                hasPendingUiDelta = false
                            }
                        }

                        val startMs = firstOutputEpochMs
                        if (now - startMs >= 150L && now - lastSpeedEmitMs >= STREAM_SPEED_THROTTLE_MS) {
                            val estOutTokens = AgentContextManager.estimateTextTokens(accumulator.currentOutputForSpeedEstimate)
                            val liveSpeed = ((estOutTokens.toFloat() * 1000f) / (now - startMs).toFloat())
                                .takeIf { it.isFinite() && it > 0f }
                            if (liveSpeed != null) {
                                stateMutex.withLock {
                                    if (epochCounter.value == epochAtStart) {
                                        currentStats = currentStats.copy(lastTokensPerSecond = liveSpeed)
                                        _sessionStats.value = currentStats
                                    }
                                }
                            }
                            lastSpeedEmitMs = now
                        }
                    }
                }
            } finally {
                if (epochCounter.value == epochAtStart) {
                    _isStreaming.value = false
                }
                if (hasPendingUiDelta && epochCounter.value == epochAtStart) {
                    val snapshotText = accumulator.currentContent
                    if (snapshotText.isNotEmpty()) {
                        updateAssistantMessage(assistantMsgId) { it.copy(text = snapshotText) }
                    }
                    hasPendingUiDelta = false
                }
            }

            val endMs = currentEpochMillis()
            val genDuration = firstOutputEpochMs?.let { (endMs - it).coerceAtLeast(50L) }
                ?: (endMs - requestStartMs).coerceAtLeast(50L)

            ChatCompletionOutcome(
                reply = accumulator.buildResult(::nextId),
                generationDurationMs = genDuration,
            )
        }

        if (retryWithoutStreamOptions) {
            return executeChatCompletionStreaming(
                httpClient = httpClient,
                config = config,
                messagesSnapshot = messagesSnapshot,
                toolsJson = toolsJson,
                assistantMsgId = assistantMsgId,
                epochAtStart = epochAtStart,
                includeUsageOption = false,
            )
        }
        return outcome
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

    private fun looksLikeSseLine(trimmedLine: String): Boolean =
        trimmedLine.startsWith("data:") ||
            trimmedLine.startsWith("event:") ||
            trimmedLine.startsWith(":") ||
            trimmedLine.startsWith("id:") ||
            trimmedLine.startsWith("retry:")

    private fun extractErrorMessage(raw: String): String? {
        val root = runCatching { DsmJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        return extractErrorMessage(root)
    }

    private fun extractErrorMessage(root: JsonObject): String? {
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
            AgentToolCallStatus.REVIEWING,
            AgentToolCallStatus.PENDING_APPROVAL,
            AgentToolCallStatus.RUNNING,
            -> rec.copy(
                status = AgentToolCallStatus.CANCELLED,
                resultText = rec.resultText ?: reason,
            )
            else -> rec
        }
    }

    private suspend fun awaitPendingApprovalSignal(
        callId: String,
        allowAiReEvaluate: Boolean,
    ): PendingApprovalSignal {
        val deferred = CompletableDeferred<PendingApprovalSignal>()
        val immediate: PendingApprovalSignal? = approvalMutex.withLock {
            val liveMode = _approvalMode.value
            when {
                liveMode == AgentApprovalMode.FULL_AUTO ->
                    PendingApprovalSignal.Decided(
                        approved = true,
                        source = AgentToolApprovalSource.FULL_AUTO,
                    )
                allowAiReEvaluate && liveMode == AgentApprovalMode.AI_AUTO_REVIEW ->
                    PendingApprovalSignal.ReEvaluateWithAi
                else -> {
                    pendingApprovals[callId] = deferred
                    null
                }
            }
        }
        if (immediate != null) return immediate
        return try {
            deferred.await()
        } finally {
            withContext(NonCancellable) {
                approvalMutex.withLock {
                    if (pendingApprovals[callId] === deferred) {
                        pendingApprovals.remove(callId)
                    }
                }
            }
        }
    }

    private fun resolveReviewUserGoal(currentUserPrompt: String): String {
        val rt = runtimeStrings()
        if (currentUserPrompt != rt.continuePrompt) return currentUserPrompt
        val previousUserGoal = _messages.value
            .asReversed()
            .firstOrNull { it.role == AgentRole.USER && it.text.isNotBlank() && it.text.trim() != rt.continuePrompt }
            ?.text
            ?.trim()
        return if (!previousUserGoal.isNullOrBlank()) {
            "$previousUserGoal\n(Continue interrupted turn)"
        } else {
            currentUserPrompt
        }
    }

    private suspend fun runInterruptibleAiReview(
        httpClient: HttpClient,
        config: AiProviderConfig,
        request: AgentRiskReviewRequest,
    ): AgentRiskReviewOutcome? {
        val parentCtx = currentCoroutineContext()
        return coroutineScope {
            val deferred = async {
                AgentRiskReviewer.review(httpClient, config, request)
            }
            val skippedBecauseModeChanged = approvalMutex.withLock {
                if (_approvalMode.value != AgentApprovalMode.AI_AUTO_REVIEW) {
                    true
                } else {
                    activeReviewJob = deferred
                    false
                }
            }
            if (skippedBecauseModeChanged) {
                deferred.cancel()
                return@coroutineScope null
            }
            try {
                deferred.await()
            } catch (ce: CancellationException) {
                if (parentCtx.isActive) {
                    null
                } else {
                    throw ce
                }
            } finally {
                withContext(NonCancellable) {
                    approvalMutex.withLock {
                        if (activeReviewJob === deferred) {
                            activeReviewJob = null
                        }
                    }
                }
            }
        }
    }

    private suspend fun cancelAllPendingApprovals() {
        val (toCancel, reviewJob) = approvalMutex.withLock {
            val copy = pendingApprovals.values.toList()
            pendingApprovals.clear()
            val job = activeReviewJob
            activeReviewJob = null
            copy to job
        }
        reviewJob?.cancel()
        toCancel.forEach {
            it.complete(
                PendingApprovalSignal.Decided(
                    approved = false,
                    source = AgentToolApprovalSource.MANUAL,
                ),
            )
        }
    }

    private fun buildImageAttachmentUserMessage(images: List<AgentImageAttachment>): JsonObject = buildJsonObject {
        put("role", "user")
        put(
            "content",
            buildJsonArray {
                val labels = images.joinToString("; ") { it.label }
                add(
                    buildJsonObject {
                        put("type", "text")
                        put("text", "[Attached image(s) from tool call: $labels]")
                    },
                )
                images.forEach { img ->
                    add(
                        buildJsonObject {
                            put("type", "image_url")
                            put(
                                "image_url",
                                buildJsonObject {
                                    put("url", "data:${img.mimeType};base64,${img.base64Data}")
                                    put("detail", img.detail)
                                },
                            )
                        },
                    )
                }
            },
        )
    }

    private fun buildMultimodalFallbackUserMessage(images: List<AgentImageAttachment>): JsonObject = buildJsonObject {
        val labels = images.joinToString("; ") { it.label }
        put("role", "user")
        put(
            "content",
            "[System notice: The configured model rejected image_url inputs (it does not support vision/multimodal input). Image(s) omitted: $labels. Please inform the user to switch to a vision-capable model (e.g. GPT-4o, Gemini, Claude, or Qwen-VL) to inspect image contents, and answer using available metadata if helpful.]",
        )
    }

    private fun isMultimodalUnsupportedError(errorMessage: String, httpStatusCode: Int?): Boolean =
        isMultimodalRejectionError(errorMessage, httpStatusCode)

    private fun nextId(prefix: String): String {
        val seq = idCounter.updateAndGet { it + 1L }
        return "${prefix}_${currentEpochMillis()}_$seq"
    }

    companion object {
        private const val MAX_TOOL_ROUNDS = 12
        private const val MAX_ATTACHED_IMAGES_PER_ROUND = 2
        private const val ESTIMATED_TOKENS_PER_IMAGE = 800
        private const val STREAM_UI_THROTTLE_MS = 45L
        private const val STREAM_SPEED_THROTTLE_MS = 160L
        private const val MAX_SSE_LINE_CHARS = 1_048_576
        private val DefaultSessionTitles = setOf("新对话", "新對話", "New Chat", "Nuevo chat", "Neuer Chat")
    }
}

internal fun isMultimodalRejectionError(errorMessage: String, httpStatusCode: Int? = null): Boolean {
    if (httpStatusCode != null && httpStatusCode !in setOf(400, 422)) return false
    val lower = errorMessage.lowercase()
    val mentionsVisionOrContent = lower.contains("image_url") ||
        lower.contains("image") ||
        lower.contains("vision") ||
        lower.contains("multimodal") ||
        lower.contains("unknown variant") ||
        lower.contains("content_part") ||
        lower.contains("expected a string") ||
        lower.contains("must be a string") ||
        lower.contains("unsupported content")
    if (!mentionsVisionOrContent) return false
    return httpStatusCode in setOf(400, 422) ||
        lower.contains("400") ||
        lower.contains("422") ||
        lower.contains("invalid") ||
        lower.contains("unsupported") ||
        lower.contains("does not support") ||
        lower.contains("not support") ||
        lower.contains("unknown variant") ||
        lower.contains("expected a string") ||
        lower.contains("must be a string")
}
