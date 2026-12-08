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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.foundation.verticalScroll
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
    isHostShell: Boolean = false,
    onAskAi: ((String) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var reconnectGeneration by remember { mutableIntStateOf(0) }
    val terminalBuffer = remember(containerName, entryCommand, reconnectGeneration) {
        Vt100TerminalBuffer(
            defaultFg = TerminalDefaultFg,
            defaultBg = TerminalCanvasBg,
        )
    }
    var bufferVersion by remember(containerName, entryCommand, reconnectGeneration) { mutableIntStateOf(0) }
    var commandInput by remember { mutableStateOf("") }
    var activeSession by remember { mutableStateOf<ContainerTerminalSession?>(null) }
    var isReconnecting by remember { mutableStateOf(false) }
    var autoFollowBottom by remember(containerName, entryCommand, reconnectGeneration) { mutableStateOf(true) }
    var openError by remember(containerName, entryCommand, reconnectGeneration) { mutableStateOf<String?>(null) }
    var showAiDialog by remember { mutableStateOf(false) }
    var aiQuestionInput by remember { mutableStateOf("") }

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
    val isAltScreen = remember(terminalBuffer, bufferVersion) { terminalBuffer.isAlternateScreen }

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

    LaunchedEffect(isAltScreen) {
        if (isAltScreen) {
            listState.scrollToItem(0)
        } else if (renderedLines.isNotEmpty()) {
            autoFollowBottom = true
            listState.scrollToItem(renderedLines.lastIndex)
        }
    }

    LaunchedEffect(renderedLines.size, bufferVersion, isAltScreen) {
        if (!isAltScreen && renderedLines.isNotEmpty() && autoFollowBottom && !listState.isScrollInProgress) {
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

            if (onAskAi != null) {
                Surface(
                    onClick = { showAiDialog = true },
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF7C3AED).copy(alpha = 0.28f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = DsmgrIcons.Bolt,
                            contentDescription = s.terminalAiTakeover,
                            tint = Color(0xFFC4B5FD),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = s.terminalAiTakeover,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFEDE9FE),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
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

            LaunchedEffect(terminalBuffer, estimatedRows, estimatedCols) {
                terminalBuffer.resize(estimatedRows, estimatedCols)
                bufferVersion++
            }

            LaunchedEffect(activeSession, connState, estimatedRows, estimatedCols) {
                if (connState == TerminalConnectionState.Connected) {
                    delay(120L)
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
            } else if (isAltScreen) {
                val hScrollState = rememberScrollState()
                val vScrollState = rememberScrollState()
                LaunchedEffect(isAltScreen, reconnectGeneration) {
                    hScrollState.scrollTo(0)
                    vScrollState.scrollTo(0)
                }
                SelectionContainer {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(vScrollState)
                            .horizontalScroll(hScrollState)
                            .widthIn(min = maxWidth)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        renderedLines.forEach { line ->
                            Text(
                                text = line.text.ifEmpty { AnnotatedString(" ") },
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                softWrap = false,
                                maxLines = 1,
                                color = TerminalDefaultFg,
                            )
                        }
                    }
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
                TerminalKeyChip("q", enabled = canSend) { sendRaw("q") }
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

    if (showAiDialog && onAskAi != null) {
        val targetBadge = if (isHostShell) s.terminalAiTargetHost else s.terminalAiTargetContainer(containerName)
        AlertDialog(
            onDismissRequest = { showAiDialog = false },
            title = { Text(s.terminalAiDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = targetBadge,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedTextField(
                        value = aiQuestionInput,
                        onValueChange = { aiQuestionInput = it },
                        label = { Text(s.terminalAiQuestionLabel) },
                        placeholder = { Text(s.terminalAiQuestionPlaceholder) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val question = aiQuestionInput.trim().ifBlank { s.terminalAiDefaultQuestion }
                        val recentOutput = terminalBuffer.recentPlainText(maxLines = 60, maxChars = 4000)
                        val prompt = if (isHostShell) {
                            s.terminalAiHostPrompt(question, recentOutput)
                        } else {
                            s.terminalAiContainerPrompt(containerName, question, recentOutput)
                        }
                        showAiDialog = false
                        aiQuestionInput = ""
                        onAskAi(prompt)
                    },
                ) {
                    Text(s.terminalAiSubmit)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAiDialog = false }) {
                    Text(s.commonCancel)
                }
            },
        )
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

