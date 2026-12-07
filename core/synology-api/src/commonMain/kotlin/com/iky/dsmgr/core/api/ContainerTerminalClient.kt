package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.network.DsmJson
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

sealed interface TerminalConnectionState {
    data object Connecting : TerminalConnectionState
    data object Connected : TerminalConnectionState
    data object OccupiedByOtherClient : TerminalConnectionState
    data class Closed(val code: Int? = null, val reason: String? = null) : TerminalConnectionState
    data class Error(val message: String) : TerminalConnectionState
}

interface ContainerTerminalSession {
    val containerName: String
    val entryCommand: String?
    val state: StateFlow<TerminalConnectionState>
    val outputChunks: Flow<String>

    suspend fun sendInput(text: String)
    suspend fun resize(rows: Int, cols: Int)
    suspend fun forceAttach()
    suspend fun close()
}

/**
 * Native Synology DSM Container Manager WebSocket terminal client (`/docker/ws`).
 *
 * Protocol:
 * - Monitor role (`["enter", container, "monitor"]`): receives `["list", ...]` and creates/deletes custom exec TTYs
 *   via `["create", command]` and `["delete", ttyId]`.
 * - Terminal role (`["enter", container, "terminal"]`): attaches to `ttyId` via `["attach", ttyId, force]`,
 *   resizes via `["resize", rows, cols]`, and streams bidirectional I/O via `["data", chunk]`.
 */
class SynologyContainerTerminalSession(
    private val client: SynologyApiClient,
    override val containerName: String,
    override val entryCommand: String?,
    parentScope: CoroutineScope,
    private val initialRows: Int = 30,
    private val initialCols: Int = 80,
) : ContainerTerminalSession {

    private val sessionJob = SupervisorJob(parentScope.coroutineContext[Job])
    private val scope = CoroutineScope(parentScope.coroutineContext + sessionJob + Dispatchers.Default)

    private val _state = MutableStateFlow<TerminalConnectionState>(TerminalConnectionState.Connecting)
    override val state: StateFlow<TerminalConnectionState> = _state.asStateFlow()

    // Buffered channel ensures early initial shell prompt chunks are preserved before UI begins collecting,
    // and DROP_OLDEST prevents high-volume terminal output from stalling the WebSocket reader loop.
    private val outputChannel = Channel<String>(
        capacity = 512,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val outputChunks: Flow<String> = outputChannel.receiveAsFlow()

    private val monitorSendMutex = Mutex()
    private val terminalSendMutex = Mutex()
    private val closeMutex = Mutex()

    @Volatile
    private var monitorWs: DefaultClientWebSocketSession? = null

    @Volatile
    private var monitorReaderJob: Job? = null

    @Volatile
    private var terminalWs: DefaultClientWebSocketSession? = null

    @Volatile
    private var createdTtyId: String? = null

    @Volatile
    private var activeTtyId: String? = null

    @Volatile
    private var closed = false

    @Volatile
    private var lastRows = initialRows

    @Volatile
    private var lastCols = initialCols

    init {
        scope.launch { connectAndRun() }
    }

    private fun buildWsUrl(): String {
        val origin = client.originUrl
        val wsBase = when {
            origin.startsWith("https://", ignoreCase = true) -> "wss://" + origin.substring(8)
            origin.startsWith("http://", ignoreCase = true) -> "ws://" + origin.substring(7)
            else -> "wss://$origin"
        }
        return "$wsBase/docker/ws"
    }

    private fun buildOriginHeader(): String {
        val raw = client.originUrl
        val schemeIdx = raw.indexOf("://")
        if (schemeIdx <= 0) return raw
        val slashAfterHost = raw.indexOf('/', startIndex = schemeIdx + 3)
        return if (slashAfterHost > 0) raw.substring(0, slashAfterHost) else raw
    }

    private suspend fun openDockerWebSocket(): DefaultClientWebSocketSession {
        val sid = client.sid
        val wsUrl = buildWsUrl()
        val originHeader = buildOriginHeader()
        return client.rawHttpClient.webSocketSession(wsUrl) {
            timeout {
                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                socketTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
            }
            header(HttpHeaders.Origin, originHeader)
            if (!sid.isNullOrBlank()) {
                header(HttpHeaders.Cookie, "id=$sid")
            }
        }
    }

    private suspend fun connectAndRun() {
        try {
            val trimmedCmd = entryCommand?.trim()?.takeIf { it.isNotEmpty() }
            val targetTtyId = if (trimmedCmd != null) {
                createCustomTty(trimmedCmd)
            } else {
                containerName
            }
            activeTtyId = targetTtyId

            val ws = openDockerWebSocket()
            val alreadyClosed = closeMutex.withLock {
                if (closed) {
                    true
                } else {
                    terminalWs = ws
                    false
                }
            }
            if (alreadyClosed) {
                withContext(NonCancellable) {
                    withTimeoutOrNull(2_000L) {
                        runCatching { ws.close(CloseReason(CloseReason.Codes.NORMAL, "Closed")) }
                    }
                }
                return
            }

            // 1. Enter terminal role
            sendTerminalFrame(ws, buildJsonArray {
                add(JsonPrimitive("enter"))
                add(JsonPrimitive(containerName))
                add(JsonPrimitive("terminal"))
            })

            var entered = false
            for (frame in ws.incoming) {
                if (frame !is Frame.Text) continue
                val arr = parseArrayFrame(frame.readText()) ?: continue
                val event = (arr.getOrNull(0) as? JsonPrimitive)?.contentOrNull ?: continue
                when (event) {
                    "enter" -> {
                        val ok = (arr.getOrNull(1) as? JsonPrimitive)?.booleanOrNull == true
                        if (!ok) {
                            _state.value = TerminalConnectionState.Error("Failed to enter container terminal")
                            return
                        }
                        if (!entered) {
                            entered = true
                            sendTerminalFrame(ws, buildJsonArray {
                                add(JsonPrimitive("attach"))
                                add(JsonPrimitive(targetTtyId))
                                add(JsonPrimitive(false))
                            })
                        }
                    }

                    "attach" -> {
                        val code = (arr.getOrNull(1) as? JsonPrimitive)?.intOrNull
                        when (code) {
                            WS_ATTACH_SUCC -> {
                                _state.value = TerminalConnectionState.Connected
                                sendTerminalFrame(ws, buildJsonArray {
                                    add(JsonPrimitive("resize"))
                                    add(JsonPrimitive(lastRows))
                                    add(JsonPrimitive(lastCols))
                                })
                            }
                            WS_ATTACH_CLIENT -> {
                                _state.value = TerminalConnectionState.OccupiedByOtherClient
                            }
                            WS_ATTACH_FAIL_TTY -> {
                                _state.value = TerminalConnectionState.Error("Failed to attach to terminal TTY ($code)")
                                return
                            }
                            else -> {
                                _state.value = TerminalConnectionState.Error("Terminal attach error ($code)")
                                return
                            }
                        }
                    }

                    "data" -> {
                        val chunk = (arr.getOrNull(1) as? JsonPrimitive)?.contentOrNull
                        if (!chunk.isNullOrEmpty()) {
                            outputChannel.trySend(chunk)
                        }
                    }

                    "close" -> {
                        val code = (arr.getOrNull(1) as? JsonPrimitive)?.intOrNull
                        _state.value = TerminalConnectionState.Closed(code = code)
                        return
                    }
                }
            }

            if (!closed && _state.value !is TerminalConnectionState.Closed && _state.value !is TerminalConnectionState.Error) {
                _state.value = TerminalConnectionState.Closed(reason = "Disconnected")
            }
        } catch (t: Throwable) {
            if (t is TimeoutCancellationException) {
                if (!closed) {
                    _state.value = TerminalConnectionState.Error(t.message ?: "Timed out waiting for container terminal")
                }
                return
            }
            if (t is CancellationException) {
                if (!closed) {
                    _state.value = TerminalConnectionState.Closed(reason = "Cancelled")
                }
                throw t
            }
            if (!closed) {
                _state.value = TerminalConnectionState.Error(t.message ?: "WebSocket connection failed")
            }
        } finally {
            withContext(NonCancellable) {
                cleanupResources()
                sessionJob.cancel()
            }
        }
    }

    private suspend fun createCustomTty(command: String): String {
        val mws = openDockerWebSocket()
        val alreadyClosed = closeMutex.withLock {
            if (closed) {
                true
            } else {
                monitorWs = mws
                false
            }
        }
        if (alreadyClosed) {
            withContext(NonCancellable) {
                withTimeoutOrNull(2_000L) {
                    runCatching { mws.close(CloseReason(CloseReason.Codes.NORMAL, "Closed")) }
                }
            }
            throw CancellationException("Terminal session closed before monitor connected")
        }

        val enterResult = CompletableDeferred<Boolean>()
        val initialListReady = CompletableDeferred<Unit>()
        val createdIdDeferred = CompletableDeferred<String>()
        val listMutex = Mutex()
        var baselineIds: Set<String> = setOf(containerName)
        var createSent = false

        val readerJob = scope.launch {
            try {
                for (frame in mws.incoming) {
                    if (frame !is Frame.Text) continue
                    val arr = parseArrayFrame(frame.readText()) ?: continue
                    val event = (arr.getOrNull(0) as? JsonPrimitive)?.contentOrNull ?: continue
                    when (event) {
                        "enter" -> {
                            val ok = (arr.getOrNull(1) as? JsonPrimitive)?.booleanOrNull == true
                            enterResult.complete(ok)
                        }
                        "list" -> {
                            val ids = extractTtyIds(arr)
                            listMutex.withLock {
                                if (!createSent) {
                                    baselineIds = ids
                                    if (!initialListReady.isCompleted) {
                                        initialListReady.complete(Unit)
                                    }
                                } else if (!createdIdDeferred.isCompleted) {
                                    val diff = ids.firstOrNull { it !in baselineIds && it != containerName }
                                        ?: ids.firstOrNull { it !in baselineIds }
                                    if (diff != null) {
                                        createdIdDeferred.complete(diff)
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                enterResult.completeExceptionally(t)
                createdIdDeferred.completeExceptionally(t)
            } finally {
                if (!enterResult.isCompleted) enterResult.complete(false)
                if (!initialListReady.isCompleted) initialListReady.complete(Unit)
                if (!createdIdDeferred.isCompleted) {
                    createdIdDeferred.completeExceptionally(IllegalStateException("Monitor socket closed before TTY was created"))
                }
            }
        }
        val cancelledBeforeMonitorReader = closeMutex.withLock {
            if (closed) {
                true
            } else {
                monitorReaderJob = readerJob
                false
            }
        }
        if (cancelledBeforeMonitorReader) {
            readerJob.cancel()
            throw CancellationException("Terminal session closed before monitor reader registered")
        }

        sendMonitorFrame(mws, buildJsonArray {
            add(JsonPrimitive("enter"))
            add(JsonPrimitive(containerName))
            add(JsonPrimitive("monitor"))
        })

        val entered = withTimeout(10_000L) { enterResult.await() }
        if (!entered) {
            error("Failed to enter container monitor channel")
        }

        // Wait briefly for initial list snapshot so baselineIds captures any pre-existing sessions.
        withTimeoutOrNull(1_500L) { initialListReady.await() }

        listMutex.withLock {
            createSent = true
        }
        sendMonitorFrame(mws, buildJsonArray {
            add(JsonPrimitive("create"))
            add(JsonPrimitive(command))
        })

        val newId = withTimeout(10_000L) { createdIdDeferred.await() }
        val closedBeforeRecord = closeMutex.withLock {
            if (closed) {
                true
            } else {
                createdTtyId = newId
                false
            }
        }
        if (closedBeforeRecord) {
            withContext(NonCancellable) {
                withTimeoutOrNull(2_000L) {
                    runCatching {
                        sendMonitorFrame(mws, buildJsonArray {
                            add(JsonPrimitive("delete"))
                            add(JsonPrimitive(newId))
                        })
                    }
                }
            }
            throw CancellationException("Terminal session closed while creating TTY")
        }
        return newId
    }

    override suspend fun sendInput(text: String) {
        val ws = terminalWs ?: return
        if (closed || !ws.isActive) return
        try {
            sendTerminalFrame(ws, buildJsonArray {
                add(JsonPrimitive("data"))
                add(JsonPrimitive(text))
            })
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
        }
    }

    override suspend fun resize(rows: Int, cols: Int) {
        lastRows = rows.coerceIn(10, 200)
        lastCols = cols.coerceIn(20, 300)
        val ws = terminalWs ?: return
        if (closed || !ws.isActive || _state.value != TerminalConnectionState.Connected) return
        try {
            sendTerminalFrame(ws, buildJsonArray {
                add(JsonPrimitive("resize"))
                add(JsonPrimitive(lastRows))
                add(JsonPrimitive(lastCols))
            })
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
        }
    }

    override suspend fun forceAttach() {
        val ws = terminalWs ?: return
        val ttyId = activeTtyId ?: return
        if (closed || !ws.isActive) return
        _state.value = TerminalConnectionState.Connecting
        try {
            sendTerminalFrame(ws, buildJsonArray {
                add(JsonPrimitive("attach"))
                add(JsonPrimitive(ttyId))
                add(JsonPrimitive(true))
            })
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (!closed) {
                _state.value = TerminalConnectionState.Error(t.message ?: "Failed to attach terminal")
            }
        }
    }

    override suspend fun close() {
        withContext(NonCancellable) {
            cleanupResources()
            sessionJob.cancel()
            if (_state.value !is TerminalConnectionState.Closed && _state.value !is TerminalConnectionState.Error) {
                _state.value = TerminalConnectionState.Closed(reason = "Closed")
            }
        }
    }

    private suspend fun cleanupResources() {
        val (ttyToDelete, mws, tws, reader) = closeMutex.withLock {
            closed = true
            val snapshot = CleanupSnapshot(
                ttyToDelete = createdTtyId,
                monitorWs = monitorWs,
                terminalWs = terminalWs,
                monitorReader = monitorReaderJob,
            )
            createdTtyId = null
            monitorWs = null
            terminalWs = null
            monitorReaderJob = null
            snapshot
        }

        if (ttyToDelete != null && mws != null && mws.isActive) {
            withTimeoutOrNull(2_000L) {
                runCatching {
                    sendMonitorFrame(mws, buildJsonArray {
                        add(JsonPrimitive("delete"))
                        add(JsonPrimitive(ttyToDelete))
                    })
                }
            }
        }
        reader?.cancel()
        withTimeoutOrNull(2_000L) {
            runCatching { tws?.close(CloseReason(CloseReason.Codes.NORMAL, "User closed terminal")) }
        }
        withTimeoutOrNull(2_000L) {
            runCatching { mws?.close(CloseReason(CloseReason.Codes.NORMAL, "User closed terminal")) }
        }
        outputChannel.close()
    }

    private data class CleanupSnapshot(
        val ttyToDelete: String?,
        val monitorWs: DefaultClientWebSocketSession?,
        val terminalWs: DefaultClientWebSocketSession?,
        val monitorReader: Job?,
    )

    private suspend fun sendMonitorFrame(ws: DefaultClientWebSocketSession, payload: JsonArray) {
        monitorSendMutex.withLock {
            ws.send(Frame.Text(payload.toString()))
        }
    }

    private suspend fun sendTerminalFrame(ws: DefaultClientWebSocketSession, payload: JsonArray) {
        terminalSendMutex.withLock {
            ws.send(Frame.Text(payload.toString()))
        }
    }

    private fun parseArrayFrame(raw: String): JsonArray? =
        runCatching { DsmJson.parseToJsonElement(raw) as? JsonArray }.getOrNull()

    private fun extractTtyIds(arr: JsonArray): Set<String> {
        val payload = arr.getOrNull(1)
        val elements = if (payload is JsonArray) {
            payload
        } else {
            JsonArray(arr.drop(1))
        }
        val result = linkedSetOf<String>()
        var i = 0
        while (i < elements.size) {
            val id = (elements[i] as? JsonPrimitive)?.contentOrNull
            if (!id.isNullOrBlank()) {
                result.add(id)
            }
            i += 2
        }
        return result
    }

    companion object {
        const val WS_ERR_CLIENT_ATTACH = 1500
        const val WS_ERR_EXEC_END = 1501
        const val WS_ERR_UNKNOWN = 1502
        const val WS_ATTACH_SUCC = 1503
        const val WS_ATTACH_CLIENT = 1504
        const val WS_ATTACH_FAIL_TTY = 1505
    }
}
