package com.iky.dsmgr.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.data.agent.DsmAgentService
import com.iky.dsmgr.core.data.agent.formatAgentTokenCount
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
import com.iky.dsmgr.core.model.BuiltinAiProviderPresets
import com.iky.dsmgr.core.model.DEFAULT_AGENT_CONTEXT_WINDOW_TOKENS
import com.iky.dsmgr.core.model.MAX_AGENT_CONTEXT_WINDOW_TOKENS
import com.iky.dsmgr.core.model.MIN_AGENT_CONTEXT_WINDOW_TOKENS
import com.iky.dsmgr.core.model.QueuedAgentPrompt
import com.iky.dsmgr.core.model.findMatchingAiProviderPreset
import com.iky.dsmgr.core.model.suggestedModelsForBaseUrl
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.PlatformDarkSystemBarsEffect
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlin.math.roundToInt

@Composable
internal fun AgentOverlayScreen(
    initialPrompt: String? = null,
    onInitialPromptConsumed: () -> Unit = {},
    onDismiss: () -> Unit,
    agentService: DsmAgentService = koinInject(),
    preferencesRepository: PreferencesRepository = koinInject(),
) {
    val s = strings
    val palette = dsmgrColors
    val messages by agentService.messages.collectAsState()
    val isBusy by agentService.isBusy.collectAsState()
    val isStreaming by agentService.isStreaming.collectAsState()
    val sessions by agentService.sessions.collectAsState()
    val activeSessionId by agentService.activeSessionId.collectAsState()
    val contextUsage by agentService.contextUsage.collectAsState()
    val sessionStats by agentService.sessionStats.collectAsState()
    val queuedPrompts by agentService.queuedPrompts.collectAsState()
    val approvalMode by agentService.approvalMode.collectAsState()
    val aiConfig by preferencesRepository.aiConfig.collectAsState()

    var inputText by remember { mutableStateOf("") }
    var editingQueuedId by remember { mutableStateOf<String?>(null) }
    var editingQueuedDraft by remember { mutableStateOf("") }
    var showConfigDialog by remember { mutableStateOf(false) }
    var showSessionsDialog by remember { mutableStateOf(false) }
    var showStatsPopover by remember { mutableStateOf(false) }
    var showApprovalModeMenu by remember { mutableStateOf(false) }
    var pendingFullAutoConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(activeSessionId) {
        showApprovalModeMenu = false
        pendingFullAutoConfirm = false
    }

    LaunchedEffect(queuedPrompts) {
        val activeEdit = editingQueuedId
        if (activeEdit != null && queuedPrompts.none { it.id == activeEdit }) {
            editingQueuedId = null
            editingQueuedDraft = ""
            agentService.setEditingQueuedPrompt(null)
        }
    }

    DisposableEffect(agentService) {
        onDispose {
            agentService.setEditingQueuedPrompt(null)
        }
    }

    LaunchedEffect(initialPrompt) {
        val prompt = initialPrompt?.trim()
        if (!prompt.isNullOrEmpty()) {
            onInitialPromptConsumed()
            if (aiConfig.isConfigured) {
                if (isBusy) {
                    agentService.enqueuePrompt(prompt)
                } else {
                    agentService.sendMessage(prompt)
                }
            } else {
                inputText = prompt
                showConfigDialog = true
            }
        }
    }

    PlatformDarkSystemBarsEffect(darkBackground = palette.headerTint.luminance() < 0.5f)

    val listState = rememberLazyListState()
    LaunchedEffect(activeSessionId, messages.size) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.size)
        }
    }
    LaunchedEffect(
        messages.lastOrNull()?.text?.length,
        messages.lastOrNull()?.toolCalls?.size,
        messages.lastOrNull()?.errorText,
        messages.lastOrNull()?.isInterrupted,
    ) {
        if (messages.isNotEmpty()) {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            val isNearBottom = total == 0 || lastVisible >= (total - 2).coerceAtLeast(0)
            if (isNearBottom) {
                listState.scrollToItem(messages.size)
            }
        }
    }

    fun submitInput() {
        val trimmed = inputText.trim()
        if (trimmed.isEmpty()) return
        if (!aiConfig.isConfigured) {
            showConfigDialog = true
            return
        }
        inputText = ""
        if (isBusy) {
            agentService.enqueuePrompt(trimmed)
        } else {
            agentService.sendMessage(trimmed)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.sheetCanvas),
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.headerTint)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                onClick = onDismiss,
                shape = CircleShape,
                color = palette.headerButtonBg,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = DsmgrIcons.ArrowBack,
                        contentDescription = s.commonClose,
                        tint = palette.headerTitle,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            if (aiConfig.isConfigured) {
                                showStatsPopover = true
                            } else {
                                showConfigDialog = true
                            }
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = s.agentTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.headerTitle,
                        maxLines = 1,
                    )
                    if (aiConfig.isConfigured) {
                        val ctxText = "${formatAgentTokenCount(contextUsage.estimatedTokens)}/${formatAgentTokenCount(contextUsage.contextWindowTokens)}"
                        val subColor = if (contextUsage.usageFraction >= 0.75f) palette.statusWarning else palette.headerSubtitle
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = aiConfig.model,
                                style = MaterialTheme.typography.labelSmall,
                                color = subColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Text(
                                text = "· $ctxText ▾",
                                style = MaterialTheme.typography.labelSmall,
                                color = subColor,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    } else {
                        Text(
                            text = s.agentNotConfiguredHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.headerSubtitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                DropdownMenu(
                    expanded = showStatsPopover,
                    onDismissRequest = { showStatsPopover = false },
                    modifier = Modifier.widthIn(min = 260.dp, max = 304.dp),
                ) {
                    AgentSessionStatsPopoverContent(
                        modelName = aiConfig.model.ifBlank { "—" },
                        contextUsage = contextUsage,
                        stats = sessionStats,
                    )
                }
            }

            Surface(
                onClick = { showSessionsDialog = true },
                shape = CircleShape,
                color = palette.headerButtonBg,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = DsmgrIcons.Apps,
                        contentDescription = s.agentSessionsDialogTitle,
                        tint = palette.headerTitle,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (sessions.size > 1) s.agentSessionsCountBtn(sessions.size) else s.agentSessionsBtn,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.headerTitle,
                    )
                }
            }

            Surface(
                onClick = { showConfigDialog = true },
                shape = CircleShape,
                color = palette.headerButtonBg,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = DsmgrIcons.Tune,
                        contentDescription = s.agentConfigDialogTitle,
                        tint = palette.headerTitle,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = s.agentModelBtn,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.headerTitle,
                    )
                }
            }
        }

        // Chat body
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = DsmgrIcons.Bolt,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = s.agentWelcomeTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = s.agentWelcomeSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (!aiConfig.isConfigured) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(
                                    onClick = { showConfigDialog = true },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(s.agentConfigureBtn)
                                }
                            }
                        }
                    }

                    Text(
                        text = s.agentQuickPromptsTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )

                    s.agentQuickPrompts.forEach { (title, prompt) ->
                        DsmgrCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (!aiConfig.isConfigured) {
                                        inputText = prompt
                                        showConfigDialog = true
                                    } else {
                                        agentService.sendMessage(prompt)
                                    }
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = DsmgrIcons.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                val approveHandler = remember(agentService) {
                    { callId: String, approved: Boolean ->
                        agentService.approveToolCall(callId, approved)
                    }
                }
                val lastAssistantId = messages.lastOrNull { it.role != AgentRole.SYSTEM }
                    ?.takeIf { it.role == AgentRole.ASSISTANT }
                    ?.id
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(messages, key = { it.id }) { message ->
                        AgentMessageItem(
                            message = message,
                            canRecover = !isBusy && message.id == lastAssistantId && !message.isRunning &&
                                (message.errorText != null || message.isInterrupted),
                            onApproveTool = approveHandler,
                            onRetry = {
                                if (!aiConfig.isConfigured) {
                                    showConfigDialog = true
                                } else {
                                    agentService.retryLastTurn()
                                }
                            },
                            onContinue = {
                                if (!aiConfig.isConfigured) {
                                    showConfigDialog = true
                                } else {
                                    agentService.continueInterruptedTurn()
                                }
                            },
                        )
                    }
                    item(key = "bottom_spacer") {
                        Spacer(modifier = Modifier.height(1.dp))
                    }
                }
            }
        }

        // Bottom input composer
        Surface(
            color = palette.cardSurface,
            border = BorderStroke(0.8.dp, palette.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
            ) {
                val speed = sessionStats.lastTokensPerSecond
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box {
                        val (pillBg, pillBorder, pillContent, pillIcon, pillLabel) = when (approvalMode) {
                            AgentApprovalMode.MANUAL -> ApprovalPillStyle(
                                bg = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = palette.cardBorder,
                                content = MaterialTheme.colorScheme.onSurfaceVariant,
                                icon = DsmgrIcons.Security,
                                label = s.agentApprovalModeManual,
                            )
                            AgentApprovalMode.AI_AUTO_REVIEW -> ApprovalPillStyle(
                                bg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                border = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                content = MaterialTheme.colorScheme.primary,
                                icon = DsmgrIcons.Security,
                                label = s.agentApprovalModeAiReview,
                            )
                            AgentApprovalMode.FULL_AUTO -> ApprovalPillStyle(
                                bg = palette.statusWarning.copy(alpha = 0.16f),
                                border = palette.statusWarning.copy(alpha = 0.55f),
                                content = palette.statusWarning,
                                icon = DsmgrIcons.Bolt,
                                label = s.agentApprovalModeFullAuto,
                            )
                        }

                        Surface(
                            onClick = { showApprovalModeMenu = true },
                            shape = RoundedCornerShape(999.dp),
                            color = pillBg,
                            border = BorderStroke(0.8.dp, pillBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = pillIcon,
                                    contentDescription = null,
                                    tint = pillContent,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "$pillLabel ▾",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = pillContent,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showApprovalModeMenu,
                            onDismissRequest = { showApprovalModeMenu = false },
                            modifier = Modifier.widthIn(min = 256.dp, max = 310.dp),
                        ) {
                            AgentApprovalModeMenuContent(
                                currentMode = approvalMode,
                                onSelectMode = { chosen ->
                                    showApprovalModeMenu = false
                                    if (chosen == approvalMode) return@AgentApprovalModeMenuContent
                                    if (chosen == AgentApprovalMode.FULL_AUTO) {
                                        pendingFullAutoConfirm = true
                                    } else {
                                        agentService.setApprovalMode(chosen)
                                    }
                                },
                            )
                        }
                    }

                    if (speed != null && speed.isFinite() && speed > 0f) {
                        val formattedSpeed = formatSpeedValue(speed)
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isStreaming) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    ),
                            )
                            Text(
                                text = if (isStreaming) s.agentSpeedStreaming(formattedSpeed) else s.agentSpeedLast(formattedSpeed),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = if (isStreaming) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (queuedPrompts.isNotEmpty()) {
                    AgentQueuedPromptsTray(
                        queuedPrompts = queuedPrompts,
                        isBusy = isBusy,
                        editingId = editingQueuedId,
                        editingDraft = editingQueuedDraft,
                        onStartEdit = { item ->
                            editingQueuedId = item.id
                            editingQueuedDraft = item.text
                            agentService.setEditingQueuedPrompt(item.id)
                        },
                        onDraftChange = { editingQueuedDraft = it },
                        onConfirmEdit = { id ->
                            val draft = editingQueuedDraft
                            editingQueuedId = null
                            editingQueuedDraft = ""
                            agentService.updateQueuedPrompt(id, draft)
                        },
                        onCancelEdit = {
                            editingQueuedId = null
                            editingQueuedDraft = ""
                            agentService.setEditingQueuedPrompt(null)
                        },
                        onRemove = { id ->
                            if (editingQueuedId == id) {
                                editingQueuedId = null
                                editingQueuedDraft = ""
                            }
                            agentService.removeQueuedPrompt(id)
                        },
                        onSendNow = { id ->
                            if (editingQueuedId == id) {
                                editingQueuedId = null
                                editingQueuedDraft = ""
                            }
                            if (!aiConfig.isConfigured) {
                                showConfigDialog = true
                            } else {
                                agentService.sendQueuedPromptNow(id)
                            }
                        },
                        onClearAll = {
                            editingQueuedId = null
                            editingQueuedDraft = ""
                            agentService.clearQueuedPrompts()
                        },
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = if (isBusy) s.agentInputQueuePlaceholder else s.agentInputPlaceholder,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitInput() }),
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { event ->
                            if (
                                event.type == KeyEventType.KeyDown &&
                                !event.isShiftPressed &&
                                (event.key == Key.Enter || event.key == Key.NumPadEnter)
                            ) {
                                submitInput()
                                true
                            } else {
                                false
                            }
                        },
                )

                if (isBusy) {
                    if (inputText.isNotBlank()) {
                        Surface(
                            onClick = { submitInput() },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(42.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = DsmgrIcons.ChevronRight,
                                    contentDescription = s.agentQueueSendDesc,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = { agentService.stop() },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.size(if (inputText.isNotBlank()) 42.dp else 46.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = DsmgrIcons.Stop,
                                contentDescription = s.agentStopDesc,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = { submitInput() },
                        enabled = inputText.isNotBlank(),
                        shape = CircleShape,
                        color = if (inputText.isNotBlank()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.size(46.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = DsmgrIcons.ChevronRight,
                                contentDescription = s.agentSendDesc,
                                tint = if (inputText.isNotBlank()) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
                }
            }
        }
    }

    if (pendingFullAutoConfirm) {
        AlertDialog(
            onDismissRequest = { pendingFullAutoConfirm = false },
            title = { Text(s.agentApprovalFullAutoConfirmTitle) },
            text = { Text(s.agentApprovalFullAutoConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingFullAutoConfirm = false
                        agentService.setApprovalMode(AgentApprovalMode.FULL_AUTO)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(s.agentApprovalFullAutoConfirmAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingFullAutoConfirm = false }) {
                    Text(s.commonCancel)
                }
            },
        )
    }

    if (showConfigDialog) {
        AiProviderConfigDialog(
            initialConfig = aiConfig,
            agentService = agentService,
            onDismiss = { showConfigDialog = false },
            onSave = { updated ->
                preferencesRepository.setAiConfig(updated)
                showConfigDialog = false
            },
        )
    }

    if (showSessionsDialog) {
        val realMessageCount = remember(messages) { messages.count { it.role != AgentRole.SYSTEM } }
        AgentSessionsDialog(
            sessions = sessions,
            contextUsage = contextUsage,
            isBusy = isBusy,
            canCompact = realMessageCount >= 4 && !isBusy,
            onSearch = { query -> agentService.searchSessions(query) },
            onDismiss = { showSessionsDialog = false },
            onCreateNew = {
                agentService.createNewSession()
                showSessionsDialog = false
            },
            onSelectSession = { id ->
                agentService.selectSession(id)
                showSessionsDialog = false
            },
            onDeleteSession = { id ->
                agentService.deleteSession(id)
            },
            onCompact = {
                agentService.compactConversation()
                showSessionsDialog = false
            },
        )
    }
}

@Composable
private fun AgentQueuedPromptsTray(
    queuedPrompts: List<QueuedAgentPrompt>,
    isBusy: Boolean,
    editingId: String?,
    editingDraft: String,
    onStartEdit: (QueuedAgentPrompt) -> Unit,
    onDraftChange: (String) -> Unit,
    onConfirmEdit: (String) -> Unit,
    onCancelEdit: () -> Unit,
    onRemove: (String) -> Unit,
    onSendNow: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    val s = strings
    val palette = dsmgrColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)),
                )
                Text(
                    text = s.agentQueueHeader(queuedPrompts.size),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (queuedPrompts.size > 1) {
                Text(
                    text = s.agentQueueClearAll,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onClearAll() }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 124.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            queuedPrompts.forEachIndexed { index, item ->
                val isEditing = editingId == item.id
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                    border = BorderStroke(
                        width = if (isEditing) 1.dp else 0.6.dp,
                        color = if (isEditing) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else palette.cardBorder.copy(alpha = 0.8f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (isEditing) {
                        val editFocusRequester = remember(item.id) { FocusRequester() }
                        LaunchedEffect(item.id) {
                            runCatching { editFocusRequester.requestFocus() }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            OutlinedTextField(
                                value = editingDraft,
                                onValueChange = onDraftChange,
                                maxLines = 3,
                                textStyle = MaterialTheme.typography.bodySmall,
                                shape = RoundedCornerShape(8.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { onConfirmEdit(item.id) }),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(editFocusRequester)
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown) {
                                            when {
                                                !event.isShiftPressed && (event.key == Key.Enter || event.key == Key.NumPadEnter) -> {
                                                    onConfirmEdit(item.id)
                                                    true
                                                }
                                                event.key == Key.Escape -> {
                                                    onCancelEdit()
                                                    true
                                                }
                                                else -> false
                                            }
                                        } else {
                                            false
                                        }
                                    },
                            )
                            IconButton(
                                onClick = { onConfirmEdit(item.id) },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = DsmgrIcons.CheckCircle,
                                    contentDescription = s.commonSave,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = onCancelEdit,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = DsmgrIcons.Close,
                                    contentDescription = s.commonCancel,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                                modifier = Modifier.size(19.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${index + 1}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onStartEdit(item) },
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (!isBusy) {
                                    IconButton(
                                        onClick = { onSendNow(item.id) },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(
                                            imageVector = DsmgrIcons.Play,
                                            contentDescription = s.agentQueueSendNowDesc,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onStartEdit(item) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = DsmgrIcons.Edit,
                                        contentDescription = s.agentQueueEditDesc,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onRemove(item.id) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = DsmgrIcons.Close,
                                        contentDescription = s.agentQueueDeleteDesc,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentMessageItem(
    message: AgentMessage,
    canRecover: Boolean,
    onApproveTool: (callId: String, approved: Boolean) -> Unit,
    onRetry: () -> Unit,
    onContinue: () -> Unit,
) {
    val s = strings
    val palette = dsmgrColors
    if (message.role == AgentRole.SYSTEM) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                border = BorderStroke(0.5.dp, palette.cardBorder),
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        return
    }
    if (message.role == AgentRole.USER) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(0.84f),
            ) {
                SelectionContainer {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
        return
    }

    // Assistant message block
    DsmgrCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (message.toolCalls.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    message.toolCalls.forEach { record ->
                        ToolCallItemCard(
                            record = record,
                            onApprove = { onApproveTool(record.id, true) },
                            onReject = { onApproveTool(record.id, false) },
                        )
                    }
                }
            }

            if (message.text.isNotBlank()) {
                SelectionContainer {
                    AgentMarkdownContent(raw = message.text)
                }
            }

            if (message.isRunning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text = when {
                            message.toolCalls.any { it.status == AgentToolCallStatus.PENDING_APPROVAL } -> s.agentWaitingApproval
                            message.toolCalls.any { it.status == AgentToolCallStatus.REVIEWING } -> s.agentReviewingAction
                            else -> s.agentThinking
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            message.errorText?.let { err ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            if (canRecover) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    val isContinue = message.hasPartialProgress
                    OutlinedButton(
                        onClick = if (isContinue) onContinue else onRetry,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 32.dp),
                    ) {
                        Icon(
                            imageVector = if (isContinue) DsmgrIcons.Play else DsmgrIcons.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isContinue) s.agentContinueAction else s.agentRetryAction,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

private fun extractShellCommandForDisplay(record: AgentToolCallRecord): String? {
    record.commandText?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    if (record.toolName != "exec_container_shell" && record.toolName != "exec_host_shell") return null
    val preview = record.argumentsPreview
    if (preview.isBlank()) return null
    val marker = "\n命令: "
    val idx = preview.indexOf(marker)
    if (idx >= 0) {
        return preview.substring(idx + marker.length).trim().takeIf { it.isNotEmpty() }
    }
    if (preview.startsWith("命令: ")) {
        return preview.removePrefix("命令: ").trim().takeIf { it.isNotEmpty() }
    }
    return null
}

@Composable
private fun ToolCallItemCard(
    record: AgentToolCallRecord,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val s = strings
    val palette = dsmgrColors
    var expanded by remember(record.id) { mutableStateOf(false) }
    val shellCommand = remember(record.commandText, record.argumentsPreview, record.toolName) {
        extractShellCommandForDisplay(record)
    }
    val commandDescription = record.commandDescription?.trim()?.takeIf { it.isNotEmpty() }

    if (record.status == AgentToolCallStatus.PENDING_APPROVAL) {
        val isDangerous = record.risk == AgentToolRisk.DANGEROUS
        val accent = if (isDangerous) MaterialTheme.colorScheme.error else palette.statusWarning
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = accent.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = DsmgrIcons.Security,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (isDangerous) s.agentRiskDangerousTitle(record.displayTitle) else s.agentRiskMutationTitle(record.displayTitle),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = accent,
                    )
                }
                Text(
                    text = record.argumentsSummary,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (commandDescription != null) {
                    Text(
                        text = commandDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                record.reviewReason?.trim()?.takeIf { it.isNotEmpty() }?.let { reason ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = DsmgrIcons.Info,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(14.dp),
                            )
                            Text(
                                text = s.agentAiReviewReasonLabel(reason),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                if (record.argumentsPreview.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF0F172A),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = record.argumentsPreview,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = Color(0xFFE2E8F0),
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onReject,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(s.agentRejectAction)
                    }
                    Button(
                        onClick = onApprove,
                        colors = if (isDangerous) {
                            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(s.agentApproveAction)
                    }
                }
            }
        }
        return
    }

    val (dotColor, statusText) = when (record.status) {
        AgentToolCallStatus.REVIEWING -> MaterialTheme.colorScheme.primary to s.agentStatusReviewing
        AgentToolCallStatus.RUNNING -> MaterialTheme.colorScheme.primary to s.agentStatusRunning
        AgentToolCallStatus.SUCCEEDED -> palette.statusSuccess to s.agentStatusSucceeded
        AgentToolCallStatus.REJECTED -> palette.statusWarning to s.agentStatusRejected
        AgentToolCallStatus.FAILED -> MaterialTheme.colorScheme.error to s.agentStatusFailed
        AgentToolCallStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant to s.commonCancel
        AgentToolCallStatus.PENDING_APPROVAL -> palette.statusWarning to s.agentStatusPending
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.6.dp, palette.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 2.dp),
            ) {
                if (record.status == AgentToolCallStatus.RUNNING || record.status == AgentToolCallStatus.REVIEWING) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.8.dp,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
                Text(
                    text = record.argumentsSummary.ifBlank { record.displayTitle },
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (record.approvalSource == AgentToolApprovalSource.AI_AUTO_REVIEW ||
                    record.approvalSource == AgentToolApprovalSource.FULL_AUTO
                ) {
                    val isAiBadge = record.approvalSource == AgentToolApprovalSource.AI_AUTO_REVIEW
                    val badgeColor = if (isAiBadge) MaterialTheme.colorScheme.primary else palette.statusWarning
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = badgeColor.copy(alpha = 0.13f),
                    ) {
                        Text(
                            text = if (isAiBadge) s.agentBadgeAiApproved else s.agentBadgeFullAuto,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = badgeColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = dotColor,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            val reviewReasonClean = record.reviewReason?.trim()?.takeIf { it.isNotEmpty() }
            if (reviewReasonClean != null &&
                (record.approvalSource == AgentToolApprovalSource.AI_AUTO_REVIEW || expanded)
            ) {
                val isAiPassed = record.approvalSource == AgentToolApprovalSource.AI_AUTO_REVIEW
                Text(
                    text = if (isAiPassed) {
                        s.agentAiReviewPassedLabel(reviewReasonClean)
                    } else {
                        s.agentAiReviewReasonLabel(reviewReasonClean)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isAiPassed) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = if (expanded) 4 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (commandDescription != null) {
                Text(
                    text = commandDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) 4 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (!expanded) {
                        Modifier
                            .fillMaxWidth()
                            .clickable { expanded = true }
                    } else {
                        Modifier.fillMaxWidth()
                    },
                )
            }

            if (shellCommand != null) {
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                    border = BorderStroke(0.5.dp, palette.cardBorder.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .let { if (expanded) it.heightIn(max = 120.dp) else it.clickable { expanded = true } },
                ) {
                    val cmdColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f)
                    if (expanded) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            DisableSelection {
                                Text(
                                    text = "$",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = cmdColor.copy(alpha = 0.65f),
                                )
                            }
                            SelectionContainer(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = shellCommand,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = cmdColor,
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "$ $shellCommand",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = cmdColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            if (expanded) {
                record.resultText?.takeIf { it.isNotBlank() }?.let { out ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF0F172A),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                    ) {
                        SelectionContainer {
                            Text(
                                text = out,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = Color(0xFFE2E8F0),
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiProviderConfigDialog(
    initialConfig: AiProviderConfig,
    agentService: DsmAgentService,
    onDismiss: () -> Unit,
    onSave: (AiProviderConfig) -> Unit,
) {
    val s = strings
    val scope = rememberCoroutineScope()
    var baseUrl by remember { mutableStateOf(initialConfig.baseUrl) }
    var apiKey by remember { mutableStateOf(initialConfig.apiKey) }
    var model by remember { mutableStateOf(initialConfig.model) }
    var contextWindowInput by remember {
        mutableStateOf(initialConfig.effectiveContextWindowTokens.toString())
    }
    var revealKey by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var testRequestToken by remember { mutableStateOf(0) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val parsedWindow = contextWindowInput.trim().toIntOrNull()
    val validWindow = parsedWindow != null && parsedWindow in MIN_AGENT_CONTEXT_WINDOW_TOKENS..MAX_AGENT_CONTEXT_WINDOW_TOKENS

    val draftConfig = AiProviderConfig(
        baseUrl = baseUrl.trim(),
        apiKey = apiKey.trim(),
        model = model.trim(),
        contextWindowTokens = parsedWindow?.coerceIn(
            MIN_AGENT_CONTEXT_WINDOW_TOKENS,
            MAX_AGENT_CONTEXT_WINDOW_TOKENS,
        ) ?: DEFAULT_AGENT_CONTEXT_WINDOW_TOKENS,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.agentConfigDialogTitle) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val matchedPreset = remember(baseUrl) { findMatchingAiProviderPreset(baseUrl) }
                val suggestedModels = remember(baseUrl) { suggestedModelsForBaseUrl(baseUrl) }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BuiltinAiProviderPresets.forEach { preset ->
                        FilterChip(
                            selected = matchedPreset == preset,
                            onClick = {
                                baseUrl = preset.baseUrl
                                model = preset.defaultModel
                                testRequestToken++
                                isTesting = false
                                testResult = null
                            },
                            label = { Text(preset.name) },
                        )
                    }
                }

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it; testRequestToken++; isTesting = false; testResult = null },
                    label = { Text("Base URL") },
                    placeholder = { Text("https://api.deepseek.com/v1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it; testRequestToken++; isTesting = false; testResult = null },
                    label = { Text(s.agentConfigModelLabel) },
                    placeholder = { Text("gpt-6.2-sol / claude-sonnet-5-6 / deepseek-flash") },
                    singleLine = true,
                    trailingIcon = if (model.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = {
                                    model = ""
                                    testRequestToken++
                                    isTesting = false
                                    testResult = null
                                },
                            ) {
                                Icon(
                                    imageVector = DsmgrIcons.Close,
                                    contentDescription = s.commonClearAll,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = s.agentConfigPopularModelsLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        suggestedModels.forEach { candidate ->
                            FilterChip(
                                selected = model.trim().equals(candidate, ignoreCase = true),
                                onClick = {
                                    model = candidate
                                    testRequestToken++
                                    isTesting = false
                                    testResult = null
                                },
                                label = {
                                    Text(
                                        text = candidate,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it; testRequestToken++; isTesting = false; testResult = null },
                    label = { Text(s.agentConfigApiKeyLabel) },
                    singleLine = true,
                    visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { revealKey = !revealKey }) {
                            Icon(
                                imageVector = if (revealKey) DsmgrIcons.VisibilityOff else DsmgrIcons.Visibility,
                                contentDescription = null,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = contextWindowInput,
                    onValueChange = { raw ->
                        contextWindowInput = raw.filter { it.isDigit() }
                    },
                    label = { Text(s.agentConfigContextWindowLabel) },
                    placeholder = { Text("272000") },
                    singleLine = true,
                    isError = !validWindow,
                    supportingText = {
                        Text(
                            text = if (validWindow) {
                                val w = parsedWindow ?: DEFAULT_AGENT_CONTEXT_WINDOW_TOKENS
                                s.agentConfigContextWindowHint(
                                    formatAgentTokenCount((w * 0.80).toInt()),
                                    formatAgentTokenCount((w * 0.50).toInt()),
                                )
                            } else {
                                s.agentConfigContextWindowRangeError(
                                    MIN_AGENT_CONTEXT_WINDOW_TOKENS,
                                    MAX_AGENT_CONTEXT_WINDOW_TOKENS,
                                )
                            },
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        "64k" to 64_000,
                        "128k" to 128_000,
                        "200k" to 200_000,
                        "272k" to 272_000,
                        "512k" to 512_000,
                        "1M" to 1_000_000,
                    ).forEach { (label, tokens) ->
                        FilterChip(
                            selected = parsedWindow == tokens,
                            onClick = { contextWindowInput = tokens.toString() },
                            label = { Text(label) },
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        enabled = !isTesting && draftConfig.isConfigured,
                        onClick = {
                            val reqToken = ++testRequestToken
                            isTesting = true
                            testResult = null
                            scope.launch {
                                val res = agentService.testConnection(draftConfig)
                                if (reqToken == testRequestToken) {
                                    testResult = res.fold(
                                        onSuccess = { true to s.agentConfigTestOk(it.take(40)) },
                                        onFailure = { false to s.agentConfigTestFail(it.message.orEmpty()) },
                                    )
                                    isTesting = false
                                }
                            }
                        },
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Text(s.agentConfigTestBtn)
                        }
                    }
                }

                if (!draftConfig.isConfigured && baseUrl.isNotBlank() && model.isNotBlank() && !draftConfig.isLocalEndpoint) {
                    Text(
                        text = s.agentConfigCloudKeyHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                testResult?.let { (ok, msg) ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ok) Color(0xFF16A34A) else MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = draftConfig.isConfigured && validWindow,
                onClick = { onSave(draftConfig) },
            ) {
                Text(s.commonConfirm)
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
private fun AgentSessionsDialog(
    sessions: List<AgentSessionSummary>,
    contextUsage: AgentContextUsage,
    isBusy: Boolean,
    canCompact: Boolean,
    onSearch: suspend (String) -> List<AgentSessionSummary>,
    onDismiss: () -> Unit,
    onCreateNew: () -> Unit,
    onSelectSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onCompact: () -> Unit,
) {
    val s = strings
    val palette = dsmgrColors
    var pendingDelete by remember { mutableStateOf<AgentSessionSummary?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<AgentSessionSummary>?>(null) }

    LaunchedEffect(searchQuery, sessions) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            searchResults = null
        } else {
            delay(160)
            searchResults = onSearch(q)
        }
    }

    val displayedSessions = searchResults ?: sessions

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(s.agentSessionsDeleteTitle) },
            text = { Text(s.agentSessionsDeleteBody(target.title.ifBlank { s.agentSessionsUntitled })) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSession(target.id)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(s.commonDelete)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(s.commonCancel)
                }
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(s.agentSessionsDialogTitle)
                TextButton(
                    enabled = !isBusy,
                    onClick = onCreateNew,
                ) {
                    Icon(
                        imageVector = DsmgrIcons.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(" ${s.agentSessionsNewBtn}")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Current context usage summary + manual compaction button
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.6.dp, palette.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = s.agentSessionsContextSummary(
                                    formatAgentTokenCount(contextUsage.estimatedTokens),
                                    formatAgentTokenCount(contextUsage.contextWindowTokens),
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (contextUsage.usageFraction >= 0.75f) {
                                    palette.statusWarning
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                            Text(
                                text = "${(contextUsage.usageFraction * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (contextUsage.compactionCount > 0) {
                            Text(
                                text = s.agentSessionsCompactionCount(contextUsage.compactionCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            enabled = canCompact,
                            onClick = onCompact,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(s.agentSessionsCompactNowBtn)
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(s.agentSessionsSearchPlaceholder) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = DsmgrIcons.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = DsmgrIcons.Close,
                                    contentDescription = s.agentSessionsClearSearchDesc,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = if (searchQuery.isBlank()) {
                        s.agentSessionsListHeader(sessions.size)
                    } else {
                        s.agentSessionsSearchHeader(displayedSessions.size)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (displayedSessions.isEmpty()) {
                    Text(
                        text = if (searchQuery.isBlank()) s.agentSessionsEmpty else s.agentSessionsSearchEmpty(searchQuery.trim()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(displayedSessions, key = { it.id }) { session ->
                            Surface(
                                onClick = { if (!isBusy) onSelectSession(session.id) },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(10.dp),
                                color = if (session.isActive) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    width = if (session.isActive) 1.dp else 0.6.dp,
                                    color = if (session.isActive) MaterialTheme.colorScheme.primary else palette.cardBorder,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = session.title.ifBlank { s.agentSessionsUntitled },
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (session.isActive) FontWeight.SemiBold else FontWeight.Normal,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        session.matchedSnippet?.takeIf { it.isNotBlank() }?.let { snippet ->
                                            Text(
                                                text = snippet,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        val modeTag = when (session.approvalMode) {
                                            AgentApprovalMode.MANUAL -> ""
                                            AgentApprovalMode.AI_AUTO_REVIEW -> " · ${s.agentApprovalModeAiReview}"
                                            AgentApprovalMode.FULL_AUTO -> " · ${s.agentApprovalModeFullAuto}"
                                        }
                                        Text(
                                            text = s.agentSessionsMeta(session.messageCount, formatAgentTokenCount(session.estimatedTokens)) + modeTag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingDelete = session },
                                        enabled = !isBusy,
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = DsmgrIcons.Delete,
                                            contentDescription = s.agentSessionsDeleteDesc,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(s.commonClose)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgentSessionStatsPopoverContent(
    modelName: String,
    contextUsage: AgentContextUsage,
    stats: AgentSessionStats,
) {
    val s = strings
    val palette = dsmgrColors
    val sortedTools = remember(stats.toolCallCounts) {
        stats.toolCallCounts.entries.sortedWith(
            compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = s.agentStatsTitle,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = if (stats.usageReportedByApi) s.agentStatsSourceApi else s.agentStatsSourceEst,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        Text(
            text = modelName,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        // Context bar
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = s.agentStatsContextLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${formatAgentTokenCount(contextUsage.estimatedTokens)} / ${formatAgentTokenCount(contextUsage.contextWindowTokens)} (${(contextUsage.usageFraction * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = if (contextUsage.usageFraction >= 0.75f) palette.statusWarning else MaterialTheme.colorScheme.onSurface,
                )
            }
            LinearProgressIndicator(
                progress = { contextUsage.usageFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (contextUsage.usageFraction >= 0.75f) palette.statusWarning else MaterialTheme.colorScheme.primary,
            )
            if (contextUsage.compactionCount > 0) {
                Text(
                    text = s.agentSessionsCompactionCount(contextUsage.compactionCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        HorizontalDivider(thickness = 0.6.dp, color = palette.cardBorder)

        // Key metrics rows
        StatsMetricRow(
            label = s.agentStatsRoundsLabel,
            value = stats.requestRounds.toString(),
        )
        StatsMetricRow(
            label = s.agentStatsLastTokenLabel,
            value = s.agentStatsInOutFormat(
                formatAgentTokenCount(stats.lastInputTokens),
                formatAgentTokenCount(stats.lastOutputTokens),
            ),
        )
        StatsMetricRow(
            label = s.agentStatsTotalTokenLabel,
            value = s.agentStatsInOutFormat(
                formatLongTokenCount(stats.totalInputTokens),
                formatLongTokenCount(stats.totalOutputTokens),
            ),
        )
        val cacheRate = stats.cacheHitRate
        val cacheValue = if (cacheRate != null) {
            val pctTenths = (cacheRate * 1000f).toInt()
            val pctStr = "${pctTenths / 10}.${pctTenths % 10}%"
            s.agentStatsCacheDetail(pctStr, formatLongTokenCount(stats.totalCachedTokens))
        } else {
            "—"
        }
        StatsMetricRow(
            label = s.agentStatsCacheRateLabel,
            value = cacheValue,
        )

        HorizontalDivider(thickness = 0.6.dp, color = palette.cardBorder)

        // Tools called breakdown
        Text(
            text = s.agentStatsToolsLabel(stats.totalToolCalls),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (sortedTools.isEmpty()) {
            Text(
                text = s.agentStatsToolsEmpty,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 160.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    sortedTools.forEach { (toolName, count) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(0.5.dp, palette.cardBorder),
                        ) {
                            Text(
                                text = "$toolName ×$count",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsMetricRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private data class ApprovalPillStyle(
    val bg: Color,
    val border: Color,
    val content: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
)

@Composable
private fun AgentApprovalModeMenuContent(
    currentMode: AgentApprovalMode,
    onSelectMode: (AgentApprovalMode) -> Unit,
) {
    val s = strings
    val palette = dsmgrColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = s.agentApprovalModeMenuHeader,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
        val options = listOf(
            Triple(AgentApprovalMode.MANUAL, s.agentApprovalModeManualTitle, s.agentApprovalModeManualDesc),
            Triple(AgentApprovalMode.AI_AUTO_REVIEW, s.agentApprovalModeAiReviewTitle, s.agentApprovalModeAiReviewDesc),
            Triple(AgentApprovalMode.FULL_AUTO, s.agentApprovalModeFullAutoTitle, s.agentApprovalModeFullAutoDesc),
        )
        options.forEach { (mode, title, desc) ->
            val selected = mode == currentMode
            val accent = when (mode) {
                AgentApprovalMode.MANUAL -> MaterialTheme.colorScheme.onSurface
                AgentApprovalMode.AI_AUTO_REVIEW -> MaterialTheme.colorScheme.primary
                AgentApprovalMode.FULL_AUTO -> palette.statusWarning
            }
            val icon = when (mode) {
                AgentApprovalMode.MANUAL -> DsmgrIcons.Security
                AgentApprovalMode.AI_AUTO_REVIEW -> DsmgrIcons.Security
                AgentApprovalMode.FULL_AUTO -> DsmgrIcons.Bolt
            }
            Surface(
                onClick = { onSelectMode(mode) },
                shape = RoundedCornerShape(10.dp),
                color = if (selected) {
                    accent.copy(alpha = 0.10f)
                } else {
                    Color.Transparent
                },
                border = if (selected) {
                    BorderStroke(0.8.dp, accent.copy(alpha = 0.45f))
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = accent,
                        )
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = DsmgrIcons.CheckCircle,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatLongTokenCount(tokens: Long): String =
    formatAgentTokenCount(tokens.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt())

private fun formatSpeedValue(tokPerSec: Float): String {
    if (!tokPerSec.isFinite() || tokPerSec <= 0f) return "0.0"
    val tenths = (tokPerSec * 10f).roundToInt().coerceAtLeast(1)
    return "${tenths / 10}.${tenths % 10}"
}
