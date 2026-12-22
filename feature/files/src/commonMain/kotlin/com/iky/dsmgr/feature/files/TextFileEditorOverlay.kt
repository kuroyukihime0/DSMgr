package com.iky.dsmgr.feature.files

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iky.dsmgr.core.data.TextFileEditEngine
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.TextFileDocument
import com.iky.dsmgr.core.ui.components.DsmgrBanner
import com.iky.dsmgr.core.ui.components.DsmgrCopyIconButton
import com.iky.dsmgr.core.ui.components.FullScreenOverlay
import com.iky.dsmgr.core.ui.components.PlatformDarkSystemBarsEffect
import com.iky.dsmgr.core.ui.i18n.DsmgrStrings
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import kotlinx.coroutines.launch

private enum class EditorSyntaxKind(val label: String) {
    YAML("YAML"),
    JSON("JSON"),
    INI("INI/ENV"),
    SHELL("Shell"),
    CODE("Code"),
    MARKUP("Markup"),
    PLAIN("Text"),
}

private fun detectEditorSyntax(fileName: String): EditorSyntaxKind {
    val lower = fileName.lowercase()
    val ext = lower.substringAfterLast('.', "")
    return when {
        ext == "yml" || ext == "yaml" -> EditorSyntaxKind.YAML
        ext == "json" || ext == "jsonc" -> EditorSyntaxKind.JSON
        ext in setOf("env", "ini", "conf", "cfg", "properties", "toml", "service", "list") ||
            lower.startsWith(".env") -> EditorSyntaxKind.INI
        ext in setOf("sh", "bash", "zsh") || lower in setOf(".bashrc", ".zshrc", ".profile") -> EditorSyntaxKind.SHELL
        ext in setOf("xml", "html", "htm", "css", "md", "markdown") -> EditorSyntaxKind.MARKUP
        ext in setOf("py", "kt", "kts", "java", "js", "ts", "tsx", "jsx", "go", "rs", "c", "h", "cpp", "swift", "sql", "gradle") ||
            lower == "dockerfile" || lower == "makefile" -> EditorSyntaxKind.CODE
        else -> EditorSyntaxKind.PLAIN
    }
}

private data class EditorSyntaxPalette(
    val comment: Color,
    val key: Color,
    val string: Color,
    val numberBool: Color,
    val keyword: Color,
    val matchBg: Color,
    val activeMatchBg: Color,
)

private fun editorPalette(isDark: Boolean): EditorSyntaxPalette = if (isDark) {
    EditorSyntaxPalette(
        comment = Color(0xFF7D8A99),
        key = Color(0xFF7DCFFF),
        string = Color(0xFF9ECE6A),
        numberBool = Color(0xFFFF9E64),
        keyword = Color(0xFFBB9AF7),
        matchBg = Color(0x55E0AF68),
        activeMatchBg = Color(0xAAFF9E64),
    )
} else {
    EditorSyntaxPalette(
        comment = Color(0xFF6B7280),
        key = Color(0xFF0B57D0),
        string = Color(0xFF188038),
        numberBool = Color(0xFFC25E00),
        keyword = Color(0xFF7B1FA2),
        matchBg = Color(0x66FDE68A),
        activeMatchBg = Color(0xCCF59E0B),
    )
}

private const val MAX_SYNTAX_HIGHLIGHT_CHARS = 120_000

private val JSON_KEY_REGEX = Regex(""""(?:\\.|[^"\\])*"(?=\s*:)""")
private val DOUBLE_QUOTED_REGEX = Regex(""""(?:\\.|[^"\\])*"""")
private val SINGLE_QUOTED_REGEX = Regex("""'(?:\\.|[^'\\])*'""")
private val NUMBER_BOOL_REGEX = Regex("""\b(?:true|false|null|True|False|None|-?\d+(?:\.\d+)?)\b""")
private val YAML_KEY_REGEX = Regex("""(?m)^(\s*-?\s*)([A-Za-z0-9_.-]+)(\s*:)""")
private val INI_KEY_REGEX = Regex("""(?m)^(\s*(?:export\s+)?)([A-Za-z0-9_.-]+)(\s*=)""")
private val INI_SECTION_REGEX = Regex("""(?m)^\s*\[[^\]\n]+\]""")
private val HASH_COMMENT_REGEX = Regex("""(?m)(?:^|\s)#[^\n]*""")
private val SLASH_COMMENT_REGEX = Regex("""(?m)//[^\n]*""")
private val CODE_KEYWORD_REGEX = Regex(
    """\b(?:fun|val|var|class|interface|object|return|if|else|when|for|while|import|package|def|from|async|await|const|let|function|export|default|try|catch|finally|SELECT|FROM|WHERE|INSERT|UPDATE|DELETE|CREATE|TABLE|RUN|CMD|ENTRYPOINT|COPY|WORKDIR|ENV|EXPOSE)\b""",
)
private val XML_TAG_REGEX = Regex("""</?[A-Za-z0-9_:-]+(?:\s|>|/>)""")
private val MD_HEADING_REGEX = Regex("""(?m)^#{1,6}\s[^\n]*""")

private class EditorHighlightTransformation(
    private val syntaxKind: EditorSyntaxKind,
    private val palette: EditorSyntaxPalette,
    private val matches: List<IntRange>,
    private val activeMatchIndex: Int,
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) return TransformedText(text, OffsetMapping.Identity)

        val annotated = buildAnnotatedString {
            append(raw)

            if (raw.length <= MAX_SYNTAX_HIGHLIGHT_CHARS && syntaxKind != EditorSyntaxKind.PLAIN) {
                applySyntaxHighlighting(raw)
            }

            // Search match highlights always take visual precedence over syntax colors
            matches.forEachIndexed { idx, range ->
                val start = range.first.coerceIn(0, raw.length)
                val end = (range.last + 1).coerceIn(start, raw.length)
                if (end > start) {
                    addStyle(
                        style = SpanStyle(
                            background = if (idx == activeMatchIndex) palette.activeMatchBg else palette.matchBg,
                        ),
                        start = start,
                        end = end,
                    )
                }
            }
        }
        return TransformedText(annotated, OffsetMapping.Identity)
    }

    private fun AnnotatedString.Builder.applySyntaxHighlighting(raw: String) {
        when (syntaxKind) {
            EditorSyntaxKind.JSON -> {
                DOUBLE_QUOTED_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.string), it.range.first, it.range.last + 1)
                }
                JSON_KEY_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.key, fontWeight = FontWeight.Medium), it.range.first, it.range.last + 1)
                }
                NUMBER_BOOL_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.numberBool), it.range.first, it.range.last + 1)
                }
            }

            EditorSyntaxKind.YAML -> {
                NUMBER_BOOL_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.numberBool), it.range.first, it.range.last + 1)
                }
                DOUBLE_QUOTED_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.string), it.range.first, it.range.last + 1)
                }
                SINGLE_QUOTED_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.string), it.range.first, it.range.last + 1)
                }
                YAML_KEY_REGEX.findAll(raw).forEach { m ->
                    val g = m.groups[2] ?: return@forEach
                    addStyle(SpanStyle(color = palette.key, fontWeight = FontWeight.Medium), g.range.first, g.range.last + 1)
                }
                HASH_COMMENT_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.comment), it.range.first, it.range.last + 1)
                }
            }

            EditorSyntaxKind.INI -> {
                INI_SECTION_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold), it.range.first, it.range.last + 1)
                }
                DOUBLE_QUOTED_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.string), it.range.first, it.range.last + 1)
                }
                SINGLE_QUOTED_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.string), it.range.first, it.range.last + 1)
                }
                INI_KEY_REGEX.findAll(raw).forEach { m ->
                    val g = m.groups[2] ?: return@forEach
                    addStyle(SpanStyle(color = palette.key, fontWeight = FontWeight.Medium), g.range.first, g.range.last + 1)
                }
                HASH_COMMENT_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.comment), it.range.first, it.range.last + 1)
                }
            }

            EditorSyntaxKind.SHELL -> {
                DOUBLE_QUOTED_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.string), it.range.first, it.range.last + 1)
                }
                SINGLE_QUOTED_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.string), it.range.first, it.range.last + 1)
                }
                INI_KEY_REGEX.findAll(raw).forEach { m ->
                    val g = m.groups[2] ?: return@forEach
                    addStyle(SpanStyle(color = palette.key), g.range.first, g.range.last + 1)
                }
                HASH_COMMENT_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.comment), it.range.first, it.range.last + 1)
                }
            }

            EditorSyntaxKind.CODE -> {
                CODE_KEYWORD_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium), it.range.first, it.range.last + 1)
                }
                NUMBER_BOOL_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.numberBool), it.range.first, it.range.last + 1)
                }
                DOUBLE_QUOTED_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.string), it.range.first, it.range.last + 1)
                }
                SINGLE_QUOTED_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.string), it.range.first, it.range.last + 1)
                }
                HASH_COMMENT_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.comment), it.range.first, it.range.last + 1)
                }
                SLASH_COMMENT_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.comment), it.range.first, it.range.last + 1)
                }
            }

            EditorSyntaxKind.MARKUP -> {
                MD_HEADING_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.key, fontWeight = FontWeight.Bold), it.range.first, it.range.last + 1)
                }
                XML_TAG_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.keyword), it.range.first, it.range.last + 1)
                }
                DOUBLE_QUOTED_REGEX.findAll(raw).forEach {
                    addStyle(SpanStyle(color = palette.string), it.range.first, it.range.last + 1)
                }
            }

            EditorSyntaxKind.PLAIN -> Unit
        }
    }
}

private fun computeCursorLineCol(text: String, cursorOffset: Int): Pair<Int, Int> {
    val safePos = cursorOffset.coerceIn(0, text.length)
    var line = 1
    var lastNewline = -1
    for (i in 0 until safePos) {
        if (text[i] == '\n') {
            line++
            lastNewline = i
        }
    }
    val col = safePos - lastNewline
    return line to col
}

@Composable
internal fun TextFileEditorOverlay(
    entry: FileEntry,
    document: TextFileDocument?,
    documentVersion: Int,
    isLoading: Boolean,
    loadError: String?,
    isSaving: Boolean,
    saveError: String?,
    saveNotice: String?,
    s: DsmgrStrings,
    onSave: suspend (updatedDoc: TextFileDocument) -> Boolean,
    onClearSaveFeedback: () -> Unit,
    onReload: () -> Unit,
    onClose: () -> Unit,
    backHandler: @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit = { _, _ -> },
) {
    val scope = rememberCoroutineScope()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = remember(isDark) { editorPalette(isDark) }
    val syntaxKind = remember(entry.name) { detectEditorSyntax(entry.name) }

    var savedContent by remember(entry.path) { mutableStateOf("") }
    var textFieldValue by remember(entry.path) { mutableStateOf(TextFieldValue("")) }
    var appliedVersion by remember(entry.path) { mutableStateOf(-1) }
    var showUnsavedConfirm by remember(entry.path) { mutableStateOf(false) }

    var softWrap by remember { mutableStateOf(false) }
    var showSearchBar by remember(entry.path) { mutableStateOf(false) }
    var showReplaceRow by remember(entry.path) { mutableStateOf(false) }
    var searchQuery by remember(entry.path) { mutableStateOf("") }
    var replaceQuery by remember(entry.path) { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var activeMatchIndex by remember(entry.path) { mutableStateOf(0) }
    var localBanner by remember(entry.path) { mutableStateOf<String?>(null) }

    val searchFocusRequester = remember { FocusRequester() }
    val editorFocusRequester = remember { FocusRequester() }
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    val density = LocalDensity.current

    LaunchedEffect(documentVersion, entry.path) {
        if (document != null && documentVersion != appliedVersion) {
            appliedVersion = documentVersion
            savedContent = document.content
            textFieldValue = TextFieldValue(document.content)
            localBanner = null
        }
    }

    LaunchedEffect(showSearchBar) {
        if (showSearchBar) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    val isEditable = document != null && !isLoading && loadError == null
    val isDirty = isEditable && textFieldValue.text != savedContent

    val matches = remember(textFieldValue.text, searchQuery, caseSensitive, showSearchBar) {
        if (showSearchBar && searchQuery.isNotEmpty()) {
            TextFileEditEngine.findAllMatches(
                content = textFieldValue.text,
                query = searchQuery,
                ignoreCase = !caseSensitive,
            )
        } else {
            emptyList()
        }
    }
    val safeMatchIndex = if (matches.isEmpty()) -1 else activeMatchIndex.coerceIn(0, matches.lastIndex)

    fun jumpToMatch(index: Int) {
        if (matches.isEmpty()) return
        val wrapped = ((index % matches.size) + matches.size) % matches.size
        activeMatchIndex = wrapped
        val range = matches[wrapped]
        textFieldValue = textFieldValue.copy(selection = TextRange(range.first, range.last + 1))
        val (lineNum, colNum) = computeCursorLineCol(textFieldValue.text, range.first)
        val approxLinePx = with(density) { 20.sp.toPx() }
        val approxCharPx = with(density) { 8.sp.toPx() }
        val targetVScroll = ((lineNum - 4).coerceAtLeast(0) * approxLinePx).toInt()
        val targetHScroll = ((colNum - 8).coerceAtLeast(0) * approxCharPx).toInt()
        scope.launch {
            verticalScroll.animateScrollTo(targetVScroll.coerceIn(0, verticalScroll.maxValue))
            if (!softWrap) {
                horizontalScroll.animateScrollTo(targetHScroll.coerceIn(0, horizontalScroll.maxValue))
            }
        }
    }

    fun triggerSave(closeOnSuccess: Boolean = false) {
        val doc = document ?: return
        if (isSaving) return
        scope.launch {
            val updated = doc.copy(content = textFieldValue.text)
            val ok = onSave(updated)
            if (ok) {
                savedContent = updated.content
                localBanner = null
                if (closeOnSuccess) onClose()
            }
        }
    }

    fun requestClose() {
        if (isSaving) return
        if (isDirty) {
            showUnsavedConfirm = true
        } else {
            onClose()
        }
    }

    backHandler(true) {
        if (showUnsavedConfirm) {
            showUnsavedConfirm = false
        } else {
            requestClose()
        }
    }

    val lineCount = remember(textFieldValue.text) {
        if (textFieldValue.text.isEmpty()) 1 else textFieldValue.text.count { it == '\n' } + 1
    }
    val lineNumberText = remember(lineCount) {
        buildString(lineCount * 5) {
            for (i in 1..lineCount) {
                if (i > 1) append('\n')
                append(i)
            }
        }
    }
    val (cursorLine, cursorCol) = remember(textFieldValue.text, textFieldValue.selection.start) {
        computeCursorLineCol(textFieldValue.text, textFieldValue.selection.start)
    }

    val visualTransformation = remember(syntaxKind, palette, matches, safeMatchIndex) {
        EditorHighlightTransformation(
            syntaxKind = syntaxKind,
            palette = palette,
            matches = matches,
            activeMatchIndex = safeMatchIndex,
        )
    }

    FullScreenOverlay {
        PlatformDarkSystemBarsEffect(darkBackground = isDark)
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (showUnsavedConfirm) return@onPreviewKeyEvent false
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val cmdOrCtrl = event.isCtrlPressed || event.isMetaPressed
                    when {
                        cmdOrCtrl && event.key == Key.S -> {
                            if (isEditable && isDirty && !isSaving) triggerSave(closeOnSuccess = false)
                            true
                        }
                        cmdOrCtrl && event.key == Key.F -> {
                            if (isEditable) {
                                showSearchBar = true
                                runCatching { searchFocusRequester.requestFocus() }
                            }
                            true
                        }
                        event.key == Key.Escape -> {
                            if (showSearchBar) {
                                showSearchBar = false
                            } else {
                                requestClose()
                            }
                            true
                        }
                        else -> false
                    }
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        enabled = !isSaving,
                        onClick = { requestClose() },
                    ) {
                        Icon(
                            imageVector = DsmgrIcons.ArrowBack,
                            contentDescription = s.commonClose,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isDirty) "${entry.name} *" else entry.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = entry.path,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (isEditable) {
                        // Wrap toggle chip
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (softWrap) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                )
                                .clickable { softWrap = !softWrap }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = if (softWrap) s.filesEditorWrapOn else s.filesEditorWrapOff,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (softWrap) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        IconButton(
                            onClick = {
                                showSearchBar = !showSearchBar
                                if (!showSearchBar) localBanner = null
                            },
                        ) {
                            Icon(
                                imageVector = DsmgrIcons.Search,
                                contentDescription = s.filesEditorSearchHint,
                                tint = if (showSearchBar) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        DsmgrCopyIconButton(
                            textToCopy = textFieldValue.text,
                            contentDescription = s.commonCopy,
                        )

                        Button(
                            enabled = isDirty && !isSaving,
                            onClick = { triggerSave(closeOnSuccess = false) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp),
                        ) {
                            Text(
                                text = if (isSaving) s.commonSaving else s.commonSave,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Feedback banners
                if (saveError != null) {
                    DsmgrBanner(
                        text = saveError,
                        isError = true,
                        onDismiss = onClearSaveFeedback,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                } else if (saveNotice != null) {
                    DsmgrBanner(
                        text = saveNotice,
                        isError = false,
                        onDismiss = onClearSaveFeedback,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                } else if (localBanner != null) {
                    DsmgrBanner(
                        text = localBanner.orEmpty(),
                        isError = false,
                        onDismiss = { localBanner = null },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                // Collapsible Find & Replace Bar
                if (isEditable && showSearchBar) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = {
                                    searchQuery = it
                                    activeMatchIndex = 0
                                    localBanner = null
                                },
                                placeholder = { Text(s.filesEditorSearchHint, style = MaterialTheme.typography.bodySmall) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(searchFocusRequester)
                                    .onPreviewKeyEvent { keyEvent ->
                                        if (keyEvent.type == KeyEventType.KeyDown &&
                                            (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) &&
                                            matches.isNotEmpty()
                                        ) {
                                            if (keyEvent.isShiftPressed) {
                                                jumpToMatch(safeMatchIndex - 1)
                                            } else {
                                                jumpToMatch(safeMatchIndex + 1)
                                            }
                                            true
                                        } else {
                                            false
                                        }
                                    },
                            )
                            Text(
                                text = if (searchQuery.isEmpty()) "" else if (matches.isEmpty()) "0/0" else "${safeMatchIndex + 1}/${matches.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = if (searchQuery.isNotEmpty() && matches.isEmpty()) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (caseSensitive) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surface,
                                    )
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(6.dp),
                                    )
                                    .clickable {
                                        caseSensitive = !caseSensitive
                                        activeMatchIndex = 0
                                    }
                                    .padding(horizontal = 7.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "Aa",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (caseSensitive) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                enabled = matches.isNotEmpty(),
                                onClick = { jumpToMatch(safeMatchIndex - 1) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text("↑")
                            }
                            TextButton(
                                enabled = matches.isNotEmpty(),
                                onClick = { jumpToMatch(safeMatchIndex + 1) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text("↓")
                            }
                            IconButton(
                                onClick = { showReplaceRow = !showReplaceRow },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = DsmgrIcons.SwapHoriz,
                                    contentDescription = s.filesEditorReplaceOne,
                                    tint = if (showReplaceRow) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { showSearchBar = false },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = DsmgrIcons.Close,
                                    contentDescription = s.commonClose,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        if (showReplaceRow) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                OutlinedTextField(
                                    value = replaceQuery,
                                    onValueChange = { replaceQuery = it },
                                    placeholder = { Text(s.filesEditorReplaceHint, style = MaterialTheme.typography.bodySmall) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    enabled = matches.isNotEmpty() && safeMatchIndex in matches.indices,
                                    onClick = {
                                        val targetRange = matches[safeMatchIndex]
                                        val updated = TextFileEditEngine.replaceSingleMatch(
                                            content = textFieldValue.text,
                                            matchRange = targetRange,
                                            replacement = replaceQuery,
                                        )
                                        val newCursor = (targetRange.first + replaceQuery.length).coerceIn(0, updated.length)
                                        val nextMatches = TextFileEditEngine.findAllMatches(
                                            content = updated,
                                            query = searchQuery,
                                            ignoreCase = !caseSensitive,
                                        )
                                        val nextIdx = nextMatches.indexOfFirst { it.first >= newCursor }
                                            .takeIf { it >= 0 } ?: 0
                                        activeMatchIndex = nextIdx
                                        textFieldValue = if (nextMatches.isNotEmpty()) {
                                            val nextRange = nextMatches[nextIdx]
                                            TextFieldValue(updated, selection = TextRange(nextRange.first, nextRange.last + 1))
                                        } else {
                                            TextFieldValue(updated, selection = TextRange(newCursor))
                                        }
                                        onClearSaveFeedback()
                                        localBanner = s.filesEditorReplacedCount(1)
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(s.filesEditorReplaceOne, style = MaterialTheme.typography.labelMedium)
                                }
                                TextButton(
                                    enabled = matches.isNotEmpty(),
                                    onClick = {
                                        val (updated, count) = TextFileEditEngine.replaceAllMatches(
                                            content = textFieldValue.text,
                                            query = searchQuery,
                                            replacement = replaceQuery,
                                            ignoreCase = !caseSensitive,
                                        )
                                        if (count > 0) {
                                            textFieldValue = TextFieldValue(
                                                text = updated,
                                                selection = TextRange(textFieldValue.selection.start.coerceIn(0, updated.length)),
                                            )
                                            activeMatchIndex = 0
                                            onClearSaveFeedback()
                                            localBanner = s.filesEditorReplacedCount(count)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(s.filesEditorReplaceAll, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }

                // Main Content Area
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    val viewportWidth = maxWidth
                    val viewportHeight = maxHeight
                    when {
                        isLoading -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }

                        loadError != null -> {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = loadError,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                )
                                TextButton(onClick = onReload) {
                                    Text(s.commonRetry)
                                }
                            }
                        }

                        document != null -> {
                            val codeStyle = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            val digits = lineCount.toString().length.coerceAtLeast(2)
                            val gutterWidth = with(density) { (digits * 9).sp.toDp() } + 20.dp
                            val minEditorWidth = (viewportWidth - if (softWrap) 0.dp else gutterWidth + 1.dp)
                                .coerceAtLeast(200.dp)

                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(verticalScroll)
                                    .heightIn(min = viewportHeight)
                                    .height(IntrinsicSize.Min)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        runCatching { editorFocusRequester.requestFocus() }
                                    },
                            ) {
                                // Precise 1:1 line-number gutter when softWrap is disabled
                                if (!softWrap) {
                                    Box(
                                        modifier = Modifier
                                            .width(gutterWidth)
                                            .fillMaxHeight()
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                            .padding(horizontal = 8.dp, vertical = 12.dp),
                                    ) {
                                        Text(
                                            text = lineNumberText,
                                            softWrap = false,
                                            style = codeStyle.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                textAlign = TextAlign.End,
                                            ),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    VerticalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxHeight(),
                                    )
                                }

                                val editorModifier = if (softWrap) {
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(horizontal = 12.dp, vertical = 12.dp)
                                        .focusRequester(editorFocusRequester)
                                } else {
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .horizontalScroll(horizontalScroll)
                                        .widthIn(min = minEditorWidth)
                                        .padding(horizontal = 12.dp, vertical = 12.dp)
                                        .focusRequester(editorFocusRequester)
                                }

                                BasicTextField(
                                    value = textFieldValue,
                                    onValueChange = { next ->
                                        textFieldValue = next
                                        if (saveError != null || saveNotice != null) onClearSaveFeedback()
                                    },
                                    enabled = !isSaving,
                                    textStyle = codeStyle,
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    visualTransformation = visualTransformation,
                                    modifier = editorModifier,
                                )
                            }
                        }
                    }
                }

                // Bottom Status Bar
                if (document != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Ln $cursorLine, Col $cursorCol",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = s.filesEditorLinesCount(lineCount),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = syntaxKind.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = document.lineEnding.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (document.hasUtf8Bom) "UTF-8 BOM" else "UTF-8",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showUnsavedConfirm) {
        AlertDialog(
            onDismissRequest = { if (!isSaving) showUnsavedConfirm = false },
            title = { Text(s.filesEditorUnsavedTitle) },
            text = { Text(s.filesEditorUnsavedMessage) },
            confirmButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = {
                        showUnsavedConfirm = false
                        triggerSave(closeOnSuccess = true)
                    },
                ) {
                    Text(s.filesEditorSaveAndExit)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        enabled = !isSaving,
                        onClick = {
                            showUnsavedConfirm = false
                            onClose()
                        },
                    ) {
                        Text(s.filesEditorDiscard, color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(
                        enabled = !isSaving,
                        onClick = { showUnsavedConfirm = false },
                    ) {
                        Text(s.commonCancel)
                    }
                }
            },
        )
    }
}
