package com.iky.dsmgr.feature.docker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iky.dsmgr.core.api.ContainerTerminalSession
import com.iky.dsmgr.core.api.SynologyContainerTerminalSession
import com.iky.dsmgr.core.api.TerminalConnectionState
import com.iky.dsmgr.core.data.ContainerRepository
import com.iky.dsmgr.core.ui.components.PlatformDarkSystemBarsEffect
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val TerminalCanvasBg = Color(0xFF0B1020)
private val TerminalBarBg = Color(0xFF111827)
private val TerminalBorderColor = Color(0xFF243044)
private val TerminalDefaultFg = Color(0xFFE5EDF9)
private val TerminalSubFg = Color(0xFF94A3B8)

private val TerminalPresets = listOf(
    "/bin/sh",
    "/bin/bash",
    "ash",
    "",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContainerTerminalEntryDialog(
    containerName: String,
    initialCommand: String,
    s: DsmgrStrings,
    onDismiss: () -> Unit,
    onConnect: (String?) -> Unit,
) {
    var command by remember(containerName) { mutableStateOf(initialCommand) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.dockerTerminalEntryTitle(containerName)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = s.dockerTerminalEntryHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TerminalPresets.forEach { preset ->
                        val label = preset.ifEmpty { s.dockerTerminalDefaultEntry }
                        FilterChip(
                            selected = command.trim() == preset,
                            onClick = { command = preset },
                            label = { Text(label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it },
                    label = { Text(s.dockerTerminalCommandLabel) },
                    placeholder = { Text(s.dockerTerminalCommandPlaceholder) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { onConnect(command.trim().ifEmpty { null }) },
                    ),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConnect(command.trim().ifEmpty { null }) }) {
                Text(s.dockerTerminalConnect)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(s.commonCancel)
            }
        },
    )
}

@Composable
fun ContainerTerminalOverlay(
    containerName: String,
    entryCommand: String?,
    containerRepository: ContainerRepository,
    s: DsmgrStrings,
    onDismiss: () -> Unit,
    displayTitle: String? = null,
    displaySubtitle: String? = null,
    initialBootstrapCommand: String? = null,
) {
    val scope = rememberCoroutineScope()
    var reconnectGeneration by remember { mutableIntStateOf(0) }
    val terminalBuffer = remember(containerName, entryCommand, reconnectGeneration) { TerminalLineBuffer() }
    var bufferVersion by remember(containerName, entryCommand, reconnectGeneration) { mutableIntStateOf(0) }
    var commandInput by remember { mutableStateOf("") }
    var activeSession by remember { mutableStateOf<ContainerTerminalSession?>(null) }
    var isReconnecting by remember { mutableStateOf(false) }
    var autoFollowBottom by remember(containerName, entryCommand, reconnectGeneration) { mutableStateOf(true) }
    var openError by remember(containerName, entryCommand, reconnectGeneration) { mutableStateOf<String?>(null) }

    LaunchedEffect(containerName, entryCommand, reconnectGeneration) {
        openError = null
        val created = containerRepository.openTerminal(
            containerName = containerName,
            command = entryCommand,
            scope = this,
        )
        if (created == null) {
            openError = s.dockerTerminalClosed
            return@LaunchedEffect
        }
        activeSession = created
        try {
            created.outputChunks.collect { chunk ->
                terminalBuffer.append(chunk)
                bufferVersion++
            }
        } finally {
            withContext(NonCancellable) {
                created.close()
            }
            if (activeSession === created) {
                activeSession = null
            }
        }
    }

    val fallbackState = remember(openError) {
        mutableStateOf<TerminalConnectionState>(
            openError?.let { TerminalConnectionState.Error(it) } ?: TerminalConnectionState.Connecting,
        )
    }
    val connState by (activeSession?.state?.collectAsState() ?: fallbackState)
    var bootstrappedSession by remember { mutableStateOf<ContainerTerminalSession?>(null) }

    LaunchedEffect(activeSession, connState, initialBootstrapCommand) {
        val session = activeSession
        val bootstrap = initialBootstrapCommand?.takeIf { it.isNotBlank() }
        if (session != null &&
            bootstrap != null &&
            connState == TerminalConnectionState.Connected &&
            bootstrappedSession !== session
        ) {
            delay(250L)
            bootstrappedSession = session
            session.sendInput("$bootstrap\r")
        }
    }

    val listState = rememberLazyListState()
    val renderedLines = remember(terminalBuffer, bufferVersion) { terminalBuffer.snapshot() }

    LaunchedEffect(listState.isScrollInProgress) {
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        val total = listState.layoutInfo.totalItemsCount
        val nearBottom = total == 0 || lastVisible >= (total - 3).coerceAtLeast(0)
        if (listState.isScrollInProgress) {
            if (!nearBottom) autoFollowBottom = false
        } else {
            autoFollowBottom = nearBottom
        }
    }

    LaunchedEffect(renderedLines.size, bufferVersion) {
        if (renderedLines.isNotEmpty() && autoFollowBottom && !listState.isScrollInProgress) {
            listState.scrollToItem(renderedLines.lastIndex)
        }
    }

    PlatformDarkSystemBarsEffect(darkBackground = true)

    fun sendCurrentInput() {
        val session = activeSession ?: return
        val toSend = commandInput + "\r"
        commandInput = ""
        scope.launch { session.sendInput(toSend) }
    }

    fun sendRaw(raw: String) {
        val session = activeSession ?: return
        scope.launch { session.sendInput(raw) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TerminalCanvasBg),
    ) {
        // Top header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TerminalBarBg)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                onClick = onDismiss,
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.10f),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = DsmgrIcons.ArrowBack,
                        contentDescription = s.commonClose,
                        tint = TerminalDefaultFg,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val dotColor = when (connState) {
                        TerminalConnectionState.Connected -> Color(0xFF22C55E)
                        TerminalConnectionState.Connecting,
                        TerminalConnectionState.OccupiedByOtherClient,
                        -> Color(0xFFF59E0B)
                        is TerminalConnectionState.Closed,
                        is TerminalConnectionState.Error,
                        -> Color(0xFFEF4444)
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Text(
                        text = displayTitle?.takeIf { it.isNotBlank() } ?: containerName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TerminalDefaultFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val entryLabel = displaySubtitle?.takeIf { it.isNotBlank() }
                    ?: entryCommand?.takeIf { it.isNotBlank() }
                    ?: s.dockerTerminalDefaultEntry
                val statusLabel = when (val st = connState) {
                    TerminalConnectionState.Connecting -> s.dockerTerminalConnecting
                    TerminalConnectionState.Connected -> s.dockerTerminalConnected
                    TerminalConnectionState.OccupiedByOtherClient -> s.dockerTerminalOccupiedTitle
                    is TerminalConnectionState.Closed -> when (st.code) {
                        SynologyContainerTerminalSession.WS_ERR_EXEC_END -> s.dockerTerminalExited
                        SynologyContainerTerminalSession.WS_ERR_CLIENT_ATTACH -> s.dockerTerminalDetached
                        else -> s.dockerTerminalClosed
                    }
                    is TerminalConnectionState.Error -> st.message
                }
                Text(
                    text = "$entryLabel · $statusLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = TerminalSubFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Surface(
                onClick = {
                    terminalBuffer.clear()
                    autoFollowBottom = true
                    bufferVersion++
                },
                shape = RoundedCornerShape(8.dp),
                color = Color.White.copy(alpha = 0.08f),
            ) {
                Text(
                    text = s.dockerTerminalClear,
                    style = MaterialTheme.typography.labelSmall,
                    color = TerminalDefaultFg,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }

            Surface(
                onClick = {
                    if (isReconnecting) return@Surface
                    scope.launch {
                        isReconnecting = true
                        try {
                            runCatching { activeSession?.close() }
                            reconnectGeneration++
                        } finally {
                            isReconnecting = false
                        }
                    }
                },
                enabled = !isReconnecting,
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.10f),
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = DsmgrIcons.Refresh,
                        contentDescription = s.dockerTerminalReconnect,
                        tint = TerminalDefaultFg,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }

        // Terminal output viewport
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(TerminalCanvasBg),
        ) {
            val estimatedCols = ((maxWidth.value - 24f) / 7.8f).toInt().coerceIn(36, 160)
            val estimatedRows = ((maxHeight.value - 16f) / 18f).toInt().coerceIn(16, 80)

            LaunchedEffect(activeSession, connState, estimatedRows, estimatedCols) {
                if (connState == TerminalConnectionState.Connected) {
                    activeSession?.resize(estimatedRows, estimatedCols)
                }
            }

            if (connState == TerminalConnectionState.Connecting && renderedLines.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFF38BDF8),
                        strokeWidth = 2.4.dp,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = s.dockerTerminalConnecting,
                        style = MaterialTheme.typography.bodySmall,
                        color = TerminalSubFg,
                    )
                }
            } else {
                SelectionContainer {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        itemsIndexed(renderedLines, key = { _, line -> line.id }) { _, line ->
                            Text(
                                text = line.text.ifEmpty { AnnotatedString(" ") },
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = TerminalDefaultFg,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        // Bottom shortcut keys + input bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(TerminalBarBg)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val canSend = connState == TerminalConnectionState.Connected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TerminalKeyChip("Ctrl+C", enabled = canSend) { sendRaw("\u0003") }
                TerminalKeyChip("Ctrl+D", enabled = canSend) { sendRaw("\u0004") }
                TerminalKeyChip("Tab", enabled = canSend) { sendRaw("\t") }
                TerminalKeyChip("Esc", enabled = canSend) { sendRaw("\u001b") }
                TerminalKeyChip("↑", enabled = canSend) { sendRaw("\u001b[A") }
                TerminalKeyChip("↓", enabled = canSend) { sendRaw("\u001b[B") }
                TerminalKeyChip("ls -la", enabled = canSend) { sendRaw("ls -la\r") }
                TerminalKeyChip("clear", enabled = canSend) { sendRaw("clear\r") }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    placeholder = {
                        Text(
                            text = s.dockerTerminalInputPlaceholder,
                            color = TerminalSubFg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                        )
                    },
                    singleLine = true,
                    enabled = canSend,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = TerminalDefaultFg,
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = TerminalBorderColor,
                        cursorColor = Color(0xFF38BDF8),
                        focusedContainerColor = TerminalCanvasBg,
                        unfocusedContainerColor = TerminalCanvasBg,
                        disabledContainerColor = TerminalCanvasBg.copy(alpha = 0.6f),
                    ),
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendCurrentInput() }),
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { event ->
                            if (
                                canSend &&
                                event.type == KeyEventType.KeyDown &&
                                (event.key == Key.Enter || event.key == Key.NumPadEnter)
                            ) {
                                sendCurrentInput()
                                true
                            } else {
                                false
                            }
                        },
                )

                Surface(
                    onClick = { sendCurrentInput() },
                    enabled = canSend,
                    shape = RoundedCornerShape(10.dp),
                    color = if (canSend) Color(0xFF2563EB) else Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.height(48.dp),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = s.dockerTerminalSend,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (canSend) Color.White else TerminalSubFg,
                        )
                    }
                }
            }
        }
    }

    if (connState == TerminalConnectionState.OccupiedByOtherClient) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(s.dockerTerminalOccupiedTitle) },
            text = { Text(s.dockerTerminalOccupiedMessage) },
            confirmButton = {
                Button(onClick = { scope.launch { activeSession?.forceAttach() } }) {
                    Text(s.dockerTerminalForceAttach)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(s.commonCancel)
                }
            },
        )
    }
}

@Composable
private fun TerminalKeyChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(7.dp),
        color = Color.White.copy(alpha = if (enabled) 0.09f else 0.04f),
        border = BorderStroke(0.8.dp, TerminalBorderColor),
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            color = if (enabled) TerminalDefaultFg else TerminalSubFg.copy(alpha = 0.5f),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

internal data class RenderedTerminalLine(
    val id: Long,
    val text: AnnotatedString,
)

/**
 * Lightweight ANSI-aware line buffer supporting SGR colors (with 256-color/RGB skipping),
 * CR overwrite, backspace, CSI erase/clear, OSC title stripping, per-line cached rendering,
 * stable line IDs, and bounded scrollback / column width.
 */
internal class TerminalLineBuffer(
    private val maxLines: Int = 600,
    private val maxCols: Int = 1024,
) {
    private data class StyledChar(val ch: Char, val fg: Color?, val bold: Boolean)

    private class LineEntry(val id: Long) {
        val cells = ArrayList<StyledChar>()
        var cached: AnnotatedString? = null

        fun invalidate() {
            cached = null
        }

        fun render(): AnnotatedString {
            cached?.let { return it }
            val result = if (cells.isEmpty()) {
                AnnotatedString("")
            } else {
                val builder = AnnotatedString.Builder(cells.size)
                var i = 0
                while (i < cells.size) {
                    val fg = cells[i].fg
                    val bold = cells[i].bold
                    val start = i
                    while (i < cells.size && cells[i].fg == fg && cells[i].bold == bold) {
                        builder.append(cells[i].ch)
                        i++
                    }
                    if (fg != null || bold) {
                        builder.addStyle(
                            style = SpanStyle(
                                color = fg ?: Color.Unspecified,
                                fontWeight = if (bold) FontWeight.Bold else null,
                            ),
                            start = start,
                            end = i,
                        )
                    }
                }
                builder.toAnnotatedString()
            }
            cached = result
            return result
        }
    }

    private var nextLineId = 1L
    private val lines = ArrayList<LineEntry>().apply { add(LineEntry(nextLineId++)) }
    private var cursorCol = 0
    private var currentFg: Color? = null
    private var currentBold = false
    private val pendingEsc = StringBuilder()
    private var inEsc = false

    fun clear() {
        lines.clear()
        lines.add(LineEntry(nextLineId++))
        cursorCol = 0
        pendingEsc.clear()
        inEsc = false
    }

    fun append(chunk: String) {
        for (ch in chunk) {
            if (inEsc) {
                pendingEsc.append(ch)
                if (handleEscapeIfComplete()) {
                    inEsc = false
                    pendingEsc.clear()
                }
                continue
            }
            when (ch) {
                '\u001b' -> {
                    inEsc = true
                    pendingEsc.clear()
                }
                '\r' -> {
                    cursorCol = 0
                }
                '\n' -> {
                    lines.add(LineEntry(nextLineId++))
                    cursorCol = 0
                    trimToMaxLines()
                }
                '\b', '\u007f' -> {
                    if (cursorCol > 0) {
                        cursorCol--
                    }
                }
                '\u0007' -> Unit // BEL
                '\t' -> {
                    val spaces = 4 - (cursorCol % 4)
                    repeat(spaces) { writeChar(' ') }
                }
                else -> {
                    if (ch.code >= 0x20) {
                        writeChar(ch)
                    }
                }
            }
        }
    }

    private fun writeChar(ch: Char) {
        if (cursorCol >= maxCols) return
        val entry = lines.last()
        val cells = entry.cells
        while (cells.size < cursorCol) {
            cells.add(StyledChar(' ', null, false))
        }
        val cell = StyledChar(ch, currentFg, currentBold)
        if (cursorCol < cells.size) {
            cells[cursorCol] = cell
        } else {
            cells.add(cell)
        }
        entry.invalidate()
        cursorCol = (cursorCol + 1).coerceAtMost(maxCols)
    }

    private fun handleEscapeIfComplete(): Boolean {
        val seq = pendingEsc
        if (seq.isEmpty()) return false
        return when (seq[0]) {
            '[' -> {
                val last = seq[seq.lastIndex]
                if (seq.length >= 2 && last.code in 0x40..0x7E) {
                    applyCsi(seq.substring(1, seq.lastIndex), last)
                    true
                } else {
                    seq.length > 32
                }
            }
            ']' -> {
                val endsWithBel = seq[seq.lastIndex] == '\u0007'
                val endsWithSt = seq.length >= 3 && seq[seq.lastIndex - 1] == '\u001b' && seq[seq.lastIndex] == '\\'
                endsWithBel || endsWithSt || seq.length > 128
            }
            '(', ')' -> seq.length >= 2
            else -> true
        }
    }

    private fun applyCsi(params: String, cmd: Char) {
        when (cmd) {
            'm' -> {
                val codes = if (params.isBlank()) listOf(0) else params.split(';').mapNotNull { it.toIntOrNull() }
                var idx = 0
                while (idx < codes.size) {
                    when (val code = codes[idx]) {
                        0 -> {
                            currentFg = null
                            currentBold = false
                        }
                        1 -> currentBold = true
                        22 -> currentBold = false
                        38, 48 -> {
                            // Extended 256-color (38;5;n) or 24-bit RGB (38;2;r;g;b): skip argument tokens cleanly
                            val mode = codes.getOrNull(idx + 1)
                            idx += when (mode) {
                                5 -> 2
                                2 -> 4
                                else -> 0
                            }
                        }
                        39 -> currentFg = null
                        30 -> currentFg = Color(0xFF64748B)
                        31 -> currentFg = Color(0xFFF87171)
                        32 -> currentFg = Color(0xFF4ADE80)
                        33 -> currentFg = Color(0xFFFACC15)
                        34 -> currentFg = Color(0xFF60A5FA)
                        35 -> currentFg = Color(0xFFC084FC)
                        36 -> currentFg = Color(0xFF22D3EE)
                        37 -> currentFg = Color(0xFFE5EDF9)
                        90 -> currentFg = Color(0xFF94A3B8)
                        91 -> currentFg = Color(0xFFFCA5A5)
                        92 -> currentFg = Color(0xFF86EFAC)
                        93 -> currentFg = Color(0xFFFDE047)
                        94 -> currentFg = Color(0xFF93C5FD)
                        95 -> currentFg = Color(0xFFD8B4FE)
                        96 -> currentFg = Color(0xFF67E8F9)
                        97 -> currentFg = Color.White
                    }
                    idx++
                }
            }
            'J' -> {
                if (params == "2" || params == "3") {
                    lines.clear()
                    lines.add(LineEntry(nextLineId++))
                    cursorCol = 0
                }
            }
            'K' -> {
                val entry = lines.last()
                val cells = entry.cells
                if (params.isEmpty() || params == "0") {
                    while (cells.size > cursorCol) {
                        cells.removeAt(cells.lastIndex)
                    }
                    entry.invalidate()
                } else if (params == "2") {
                    cells.clear()
                    cursorCol = 0
                    entry.invalidate()
                }
            }
            'D' -> {
                val n = (params.toIntOrNull() ?: 1).coerceIn(1, maxCols)
                cursorCol = (cursorCol - n).coerceAtLeast(0)
            }
            'C' -> {
                val n = (params.toIntOrNull() ?: 1).coerceIn(1, maxCols)
                cursorCol = (cursorCol + n).coerceAtMost(maxCols)
            }
        }
    }

    private fun trimToMaxLines() {
        while (lines.size > maxLines) {
            lines.removeAt(0)
        }
    }

    fun snapshot(): List<RenderedTerminalLine> =
        lines.map { RenderedTerminalLine(id = it.id, text = it.render()) }
}
