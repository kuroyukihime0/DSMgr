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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iky.dsmgr.core.data.PreferencesRepository
import com.iky.dsmgr.core.data.agent.DsmAgentService
import com.iky.dsmgr.core.model.AgentMessage
import com.iky.dsmgr.core.model.AgentRole
import com.iky.dsmgr.core.model.AgentToolCallRecord
import com.iky.dsmgr.core.model.AgentToolCallStatus
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.AiProviderConfig
import com.iky.dsmgr.core.model.BuiltinAiProviderPresets
import com.iky.dsmgr.core.ui.components.DsmgrCard
import com.iky.dsmgr.core.ui.components.PlatformDarkSystemBarsEffect
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private val QuickPrompts = listOf(
    "巡检 NAS 资源与存储健康" to "请帮我全面巡检当前 NAS 的 CPU、内存、网络和存储卷健康状态，总结是否有潜在风险。",
    "排查异常或高占用容器" to "请列出当前所有 Docker 容器，找出已停止或 CPU/内存占用最高的容器并给出建议。",
    "编写并部署 Compose 服务" to "我想在 /docker 目录下创建一个新的 Docker Compose 项目，请先查看 /docker 目录并询问我想部署什么服务。",
    "检查容器报错日志" to "请列出运行中的容器，帮我检查关键容器最近是否有报错日志。",
)

@Composable
internal fun AgentOverlayScreen(
    initialPrompt: String? = null,
    onInitialPromptConsumed: () -> Unit = {},
    onDismiss: () -> Unit,
    agentService: DsmAgentService = koinInject(),
    preferencesRepository: PreferencesRepository = koinInject(),
) {
    val palette = dsmgrColors
    val messages by agentService.messages.collectAsState()
    val isBusy by agentService.isBusy.collectAsState()
    val aiConfig by preferencesRepository.aiConfig.collectAsState()

    var inputText by remember { mutableStateOf("") }
    var showConfigDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialPrompt) {
        val prompt = initialPrompt?.trim()
        if (!prompt.isNullOrEmpty()) {
            onInitialPromptConsumed()
            if (aiConfig.isConfigured && !isBusy) {
                agentService.sendMessage(prompt)
            } else {
                inputText = prompt
                if (!aiConfig.isConfigured) {
                    showConfigDialog = true
                }
            }
        }
    }

    PlatformDarkSystemBarsEffect(darkBackground = palette.headerTint.luminance() < 0.5f)

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.size)
        }
    }
    LaunchedEffect(messages.lastOrNull()?.text?.length, messages.lastOrNull()?.toolCalls?.size) {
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
        if (trimmed.isEmpty() || isBusy) return
        if (!aiConfig.isConfigured) {
            showConfigDialog = true
            return
        }
        inputText = ""
        agentService.sendMessage(trimmed)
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
                        contentDescription = "关闭",
                        tint = palette.headerTitle,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI 运维助手",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.headerTitle,
                    maxLines = 1,
                )
                Text(
                    text = if (aiConfig.isConfigured) aiConfig.model else "未配置模型 · 点击右侧配置",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.headerSubtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
                        contentDescription = "模型配置",
                        tint = palette.headerTitle,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "模型",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.headerTitle,
                    )
                }
            }

            if (messages.isNotEmpty()) {
                Surface(
                    onClick = { agentService.clearConversation() },
                    shape = CircleShape,
                    color = palette.headerButtonBg,
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = DsmgrIcons.Delete,
                            contentDescription = "清空对话",
                            tint = palette.headerTitle,
                            modifier = Modifier.size(18.dp),
                        )
                    }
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
                                        text = "DSMgr 智能运维助手",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = "已内置 11 项 NAS 能力：系统巡检、容器管理、Compose 部署、容器 Shell 与文件读取",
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
                                    Text("配置 AI 模型接口（支持 DeepSeek / OpenAI / Gemini / Ollama）")
                                }
                            }
                        }
                    }

                    Text(
                        text = "快捷指令",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )

                    QuickPrompts.forEach { (title, prompt) ->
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
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(messages, key = { it.id }) { message ->
                        AgentMessageItem(
                            message = message,
                            onApproveTool = { callId, approved ->
                                agentService.approveToolCall(callId, approved)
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("输入 NAS 运维需求，如：检查 nginx 日志并排查报错...") },
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitInput() }),
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { event ->
                            if (
                                !isBusy &&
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
                    Surface(
                        onClick = { agentService.stop() },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.size(46.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = DsmgrIcons.Stop,
                                contentDescription = "停止",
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
                                contentDescription = "发送",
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
}

@Composable
private fun AgentMessageItem(
    message: AgentMessage,
    onApproveTool: (callId: String, approved: Boolean) -> Unit,
) {
    val palette = dsmgrColors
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
                        text = if (message.toolCalls.any { it.status == AgentToolCallStatus.PENDING_APPROVAL }) {
                            "等待你的确认..."
                        } else {
                            "正在思考与执行..."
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
        }
    }
}

@Composable
private fun ToolCallItemCard(
    record: AgentToolCallRecord,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val palette = dsmgrColors
    var expanded by remember(record.id) { mutableStateOf(false) }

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
                        text = if (isDangerous) "高危操作审批 · ${record.displayTitle}" else "变更确认 · ${record.displayTitle}",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = accent,
                    )
                }
                Text(
                    text = record.argumentsSummary,
                    style = MaterialTheme.typography.bodySmall,
                )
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
                        Text("拒绝")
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
                        Text("允许执行")
                    }
                }
            }
        }
        return
    }

    val (dotColor, statusText) = when (record.status) {
        AgentToolCallStatus.RUNNING -> MaterialTheme.colorScheme.primary to "执行中"
        AgentToolCallStatus.SUCCEEDED -> palette.statusSuccess to "已完成"
        AgentToolCallStatus.REJECTED -> palette.statusWarning to "已拒绝"
        AgentToolCallStatus.FAILED -> MaterialTheme.colorScheme.error to "失败"
        AgentToolCallStatus.PENDING_APPROVAL -> palette.statusWarning to "待确认"
    }

    Surface(
        onClick = { expanded = !expanded },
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
            ) {
                if (record.status == AgentToolCallStatus.RUNNING) {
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
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = dotColor,
                )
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

@Composable
private fun AgentMarkdownContent(raw: String) {
    val segments = remember(raw) { parseMarkdownSegments(raw) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        segments.forEach { seg ->
            if (seg.isCodeBlock) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0F172A),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = seg.content,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = Color(0xFFE2E8F0),
                        modifier = Modifier.padding(10.dp),
                    )
                }
            } else {
                seg.content.lines().forEach { line ->
                    val trimmed = line.trim()
                    when {
                        trimmed.isEmpty() -> Unit
                        trimmed.startsWith("### ") || trimmed.startsWith("## ") || trimmed.startsWith("# ") -> {
                            val title = trimmed.trimStart('#', ' ').replace("**", "")
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                            Text(
                                text = "• ${trimmed.drop(2).replace("**", "")}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        else -> {
                            Text(
                                text = trimmed.replace("**", ""),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class MarkdownSegment(
    val content: String,
    val isCodeBlock: Boolean,
)

private fun parseMarkdownSegments(raw: String): List<MarkdownSegment> {
    val result = mutableListOf<MarkdownSegment>()
    val lines = raw.lines()
    val buffer = StringBuilder()
    var inCode = false
    for (line in lines) {
        if (line.trimStart().startsWith("```")) {
            if (buffer.isNotEmpty()) {
                result.add(MarkdownSegment(buffer.toString().trimEnd(), inCode))
                buffer.clear()
            }
            inCode = !inCode
        } else {
            if (buffer.isNotEmpty()) buffer.append('\n')
            buffer.append(line)
        }
    }
    if (buffer.isNotEmpty()) {
        result.add(MarkdownSegment(buffer.toString().trimEnd(), inCode))
    }
    return result
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiProviderConfigDialog(
    initialConfig: AiProviderConfig,
    agentService: DsmAgentService,
    onDismiss: () -> Unit,
    onSave: (AiProviderConfig) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var baseUrl by remember { mutableStateOf(initialConfig.baseUrl) }
    var apiKey by remember { mutableStateOf(initialConfig.apiKey) }
    var model by remember { mutableStateOf(initialConfig.model) }
    var revealKey by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val draftConfig = AiProviderConfig(
        baseUrl = baseUrl.trim(),
        apiKey = apiKey.trim(),
        model = model.trim(),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI 模型配置（OpenAI 兼容）") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BuiltinAiProviderPresets.forEach { preset ->
                        FilterChip(
                            selected = baseUrl.trim().trimEnd('/') == preset.baseUrl,
                            onClick = {
                                baseUrl = preset.baseUrl
                                model = preset.defaultModel
                                testResult = null
                            },
                            label = { Text(preset.name) },
                        )
                    }
                }

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it; testResult = null },
                    label = { Text("Base URL") },
                    placeholder = { Text("https://api.deepseek.com/v1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it; testResult = null },
                    label = { Text("模型名称") },
                    placeholder = { Text("deepseek-chat / gpt-4o-mini") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it; testResult = null },
                    label = { Text("API Key（本地 Ollama 可留空）") },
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

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        enabled = !isTesting && draftConfig.isConfigured,
                        onClick = {
                            isTesting = true
                            testResult = null
                            scope.launch {
                                val res = agentService.testConnection(draftConfig)
                                testResult = res.fold(
                                    onSuccess = { true to "连接成功（模型回复: ${it.take(40)}）" },
                                    onFailure = { false to "连接失败：${it.message}" },
                                )
                                isTesting = false
                            }
                        },
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Text("测试连接")
                        }
                    }
                }

                if (!draftConfig.isConfigured && baseUrl.isNotBlank() && model.isNotBlank() && !draftConfig.isLocalEndpoint) {
                    Text(
                        text = "云端模型端点需要填写 API Key 后才能保存使用",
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
                enabled = draftConfig.isConfigured,
                onClick = { onSave(draftConfig) },
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
