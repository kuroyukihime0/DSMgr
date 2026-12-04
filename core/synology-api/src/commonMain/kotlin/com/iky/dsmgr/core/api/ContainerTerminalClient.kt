package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.network.DsmJson
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    val outputChunks: SharedFlow<String>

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

    private val _outputChunks = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.SUSPEND,
    )
    override val outputChunks: SharedFlow<String> = _outputChunks.asSharedFlow()

    private val sendMutex = Mutex()
    private val closeMutex = Mutex()
    private var monitorWs: DefaultClientWebSocketSession? = null
    private var terminalWs: DefaultClientWebSocketSession? = null
    private var createdTtyId: String? = null
    private var activeTtyId: String? = null
    private var closed = false
    private var lastRows = initialRows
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

    private suspend fun openDockerWebSocket(): DefaultClientWebSocketSession {
        val sid = client.sid
        val wsUrl = buildWsUrl()
        return client.rawHttpClient.webSocketSession(wsUrl) {
            header(HttpHeaders.Origin, client.originUrl)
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
            terminalWs = ws

            // 1. Enter terminal role
            sendFrame(ws, buildJsonArray {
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
                            sendFrame(ws, buildJsonArray {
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
                                sendFrame(ws, buildJsonArray {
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
                            _outputChunks.emit(chunk)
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
            if (t is CancellationException) {
                if (!closed) {
                    _state.value = TerminalConnectionState.Closed(reason = "Cancelled")
                }
                throw t
            }
            if (!closed) {
                _state.value = TerminalConnectionState.Error(t.message ?: "WebSocket connection failed")
            }
        }
    }

    private suspend fun createCustomTty(command: String): String {
        val mws = openDockerWebSocket()
        monitorWs = mws

        val enterResult = CompletableDeferred<Boolean>()
        val initialListReady = CompletableDeferred<Set<String>>()
        val createdIdDeferred = CompletableDeferred<String>()

        var knownIds: Set<String>? = null

        val monitorReaderJob = scope.launch {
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
                            if (knownIds == null) {
                                knownIds = ids
                                initialListReady.complete(ids)
                            } else if (!createdIdDeferred.isCompleted) {
                                val baseline = knownIds.orEmpty()
                                val diff = ids.firstOrNull { it !in baseline && it != containerName }
                                    ?: ids.firstOrNull { it !in baseline }
                                if (diff != null) {
                                    createdIdDeferred.complete(diff)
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
                if (!initialListReady.isCompleted) initialListReady.complete(emptySet())
                if (!createdIdDeferred.isCompleted) {
                    createdIdDeferred.completeExceptionally(IllegalStateException("Monitor socket closed before TTY was created"))
                }
            }
        }

        sendFrame(mws, buildJsonArray {
            add(JsonPrimitive("enter"))
            add(JsonPrimitive(containerName))
            add(JsonPrimitive("monitor"))
        })

        val entered = withTimeout(10_000L) { enterResult.await() }
        if (!entered) {
            monitorReaderJob.cancel()
            error("Failed to enter container monitor channel")
        }

        // Wait briefly for initial list snapshot so we can accurately detect the newly created tty_id.
        val baseline = withTimeoutOrNull(1_200L) { initialListReady.await() }
        if (baseline == null && knownIds == null) {
            knownIds = setOf(containerName)
        }

        sendFrame(mws, buildJsonArray {
            add(JsonPrimitive("create"))
            add(JsonPrimitive(command))
        })

        val newId = withTimeout(10_000L) { createdIdDeferred.await() }
        createdTtyId = newId
        return newId
    }

    override suspend fun sendInput(text: String) {
        val ws = terminalWs ?: return
        if (closed || !ws.isActive) return
        sendFrame(ws, buildJsonArray {
            add(JsonPrimitive("data"))
            add(JsonPrimitive(text))
        })
    }

    override suspend fun resize(rows: Int, cols: Int) {
        lastRows = rows.coerceIn(10, 200)
        lastCols = cols.coerceIn(20, 300)
        val ws = terminalWs ?: return
        if (closed || !ws.isActive || _state.value != TerminalConnectionState.Connected) return
        sendFrame(ws, buildJsonArray {
            add(JsonPrimitive("resize"))
            add(JsonPrimitive(lastRows))
            add(JsonPrimitive(lastCols))
        })
    }

    override suspend fun forceAttach() {
        val ws = terminalWs ?: return
        val ttyId = activeTtyId ?: return
        if (closed || !ws.isActive) return
        _state.value = TerminalConnectionState.Connecting
        sendFrame(ws, buildJsonArray {
            add(JsonPrimitive("attach"))
            add(JsonPrimitive(ttyId))
            add(JsonPrimitive(true))
        })
    }

    override suspend fun close() {
        closeMutex.withLock {
            if (closed) return
            closed = true
            val ttyToDelete = createdTtyId
            createdTtyId = null
            val mws = monitorWs
            val tws = terminalWs
            monitorWs = null
            terminalWs = null

            if (ttyToDelete != null && mws != null && mws.isActive) {
                runCatching {
                    sendFrame(mws, buildJsonArray {
                        add(JsonPrimitive("delete"))
                        add(JsonPrimitive(ttyToDelete))
                    })
                }
            }
            runCatching { tws?.close(CloseReason(CloseReason.Codes.NORMAL, "User closed terminal")) }
            runCatching { mws?.close(CloseReason(CloseReason.Codes.NORMAL, "User closed terminal")) }
            sessionJob.cancel()
            if (_state.value !is TerminalConnectionState.Closed && _state.value !is TerminalConnectionState.Error) {
                _state.value = TerminalConnectionState.Closed(reason = "Closed")
            }
        }
    }

    private suspend fun sendFrame(ws: DefaultClientWebSocketSession, payload: JsonArray) {
        sendMutex.withLock {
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
