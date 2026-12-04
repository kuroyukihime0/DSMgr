package com.iky.dsmgr.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iky.dsmgr.core.ui.i18n.strings
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.delay

internal enum class TableColumnAlign {
    LEFT,
    CENTER,
    RIGHT,
}

internal sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class Blockquote(val lines: List<String>) : MarkdownBlock
    data class BulletListItem(val indent: Int, val text: String) : MarkdownBlock
    data class OrderedListItem(val indent: Int, val number: String, val text: String) : MarkdownBlock
    data class Table(
        val headers: List<String>,
        val alignments: List<TableColumnAlign>,
        val rows: List<List<String>>,
    ) : MarkdownBlock

    data object HorizontalRule : MarkdownBlock
}

@Composable
internal fun AgentMarkdownContent(
    raw: String,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(raw) { parseMarkdownBlocks(raw) }
    val palette = dsmgrColors
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val codeFg = MaterialTheme.colorScheme.onSurface
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val style = when (block.level) {
                            1 -> MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                lineHeight = 23.sp,
                            )
                            2 -> MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp,
                                lineHeight = 21.sp,
                            )
                            else -> MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                                lineHeight = 20.sp,
                            )
                        }
                        val annotated = remember(block.text, primaryColor, codeBg, codeFg) {
                            buildInlineMarkdown(block.text, primaryColor, codeBg, codeFg)
                        }
                        Text(
                            text = annotated,
                            style = style,
                            color = if (block.level <= 2) primaryColor else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = if (block.level <= 2) 4.dp else 2.dp),
                        )
                    }

                    is MarkdownBlock.Paragraph -> {
                        val annotated = remember(block.text, primaryColor, codeBg, codeFg) {
                            buildInlineMarkdown(block.text, primaryColor, codeBg, codeFg)
                        }
                        Text(
                            text = annotated,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    is MarkdownBlock.BulletListItem -> {
                        val annotated = remember(block.text, primaryColor, codeBg, codeFg) {
                            buildInlineMarkdown(block.text, primaryColor, codeBg, codeFg)
                        }
                        val bullet = if (block.indent > 0) "◦" else "•"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (block.indent.coerceAtMost(3) * 14).dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = bullet,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = primaryColor,
                            )
                            Text(
                                text = annotated,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.OrderedListItem -> {
                        val annotated = remember(block.text, primaryColor, codeBg, codeFg) {
                            buildInlineMarkdown(block.text, primaryColor, codeBg, codeFg)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (block.indent.coerceAtMost(3) * 14).dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "${block.number}.",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = primaryColor,
                            )
                            Text(
                                text = annotated,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.Blockquote -> {
                        val joined = remember(block.lines) { block.lines.joinToString("\n") }
                        val annotated = remember(joined, primaryColor, codeBg, codeFg) {
                            buildInlineMarkdown(joined, primaryColor, codeBg, codeFg)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .background(primaryColor.copy(alpha = 0.7f)),
                                )
                                Text(
                                    text = annotated,
                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                                    color = mutedColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }

                    is MarkdownBlock.CodeBlock -> {
                        MarkdownCodeBlockView(
                            language = block.language,
                            code = block.code,
                        )
                    }

                    is MarkdownBlock.Table -> {
                        MarkdownTableView(
                            table = block,
                            borderColor = palette.cardBorder,
                            primaryColor = primaryColor,
                            codeBg = codeBg,
                            codeFg = codeFg,
                        )
                    }

                    MarkdownBlock.HorizontalRule -> {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 2.dp),
                            color = palette.cardBorder,
                        )
                    }
                }
            }
        }
}

@Composable
private fun MarkdownCodeBlockView(
    language: String,
    code: String,
) {
    val s = strings
    val clipboard = LocalClipboardManager.current
    var copied by remember(code) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF0F172A),
        border = BorderStroke(0.6.dp, Color(0xFF1E293B)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DisableSelection {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E293B))
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = language.ifBlank { "code" },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                        fontFamily = FontFamily.Monospace,
                    )
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(code))
                            copied = true
                        },
                    ) {
                        Text(
                            text = if (copied) s.agentMarkdownCopied else s.agentMarkdownCopy,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (copied) Color(0xFF4ADE80) else Color(0xFFCBD5E1),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                Text(
                    text = code,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = Color(0xFFE2E8F0),
                )
            }
        }
    }
}

@Composable
private fun MarkdownTableView(
    table: MarkdownBlock.Table,
    borderColor: Color,
    primaryColor: Color,
    codeBg: Color,
    codeFg: Color,
) {
    val colCount = table.headers.size
    if (colCount == 0) return
    val s = strings

    val pageSize = 40
    var visibleLimit by remember(table) { mutableIntStateOf(pageSize) }
    val visibleRows = remember(table, visibleLimit) {
        if (table.rows.size <= visibleLimit) {
            table.rows
        } else {
            table.rows.take(visibleLimit)
        }
    }
    val useVerticalDividers = visibleRows.size <= 20

    // 根据每列最长字符数估算合理列宽，防止窄屏挤压同时避免外层 IntrinsicSize 双重测量
    val colWidths = remember(table) {
        List(colCount) { colIdx ->
            val headerLen = table.headers[colIdx].length
            val maxRowLen = table.rows.take(80).maxOfOrNull { row -> row.getOrNull(colIdx)?.length ?: 0 } ?: 0
            val maxLen = maxOf(headerLen, maxRowLen)
            when {
                maxLen <= 6 -> 84.dp
                maxLen <= 14 -> 124.dp
                maxLen <= 26 -> 168.dp
                else -> 216.dp
            }
        }
    }
    val totalWidth = remember(colWidths, useVerticalDividers) {
        val dividersWidth = if (useVerticalDividers) (colCount - 1) * 0.6f else 0f
        colWidths.fold(0f) { acc, w -> acc + w.value }.dp + dividersWidth.dp
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.8.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                Column(modifier = Modifier.width(totalWidth)) {
                    // Header row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .let { if (useVerticalDividers) it.height(IntrinsicSize.Min) else it },
                    ) {
                        table.headers.forEachIndexed { idx, header ->
                            val align = table.alignments.getOrElse(idx) { TableColumnAlign.LEFT }
                            val annotated = remember(header, primaryColor, codeBg, codeFg) {
                                buildInlineMarkdown(header, primaryColor, codeBg, codeFg)
                            }
                            Box(
                                modifier = Modifier
                                    .width(colWidths[idx])
                                    .let { if (useVerticalDividers) it.fillMaxHeight() else it }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = align.toBoxAlignment(),
                            ) {
                                Text(
                                    text = annotated,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        lineHeight = 18.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = align.toTextAlign(),
                                )
                            }
                            if (useVerticalDividers && idx < colCount - 1) {
                                Box(
                                    modifier = Modifier
                                        .width(0.6.dp)
                                        .fillMaxHeight()
                                        .background(borderColor),
                                )
                            }
                        }
                    }

                    // Data rows
                    visibleRows.forEachIndexed { rowIdx, row ->
                        HorizontalDivider(thickness = 0.6.dp, color = borderColor)
                        val rowBg = if (rowIdx % 2 == 1) {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(rowBg)
                                .let { if (useVerticalDividers) it.height(IntrinsicSize.Min) else it },
                        ) {
                            for (idx in 0 until colCount) {
                                val cell = row.getOrElse(idx) { "" }
                                val align = table.alignments.getOrElse(idx) { TableColumnAlign.LEFT }
                                val annotated = remember(cell, primaryColor, codeBg, codeFg) {
                                    buildInlineMarkdown(cell, primaryColor, codeBg, codeFg)
                                }
                                Box(
                                    modifier = Modifier
                                        .width(colWidths[idx])
                                        .let { if (useVerticalDividers) it.fillMaxHeight() else it }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    contentAlignment = align.toBoxAlignment(),
                                ) {
                                    Text(
                                        text = annotated,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 12.5.sp,
                                            lineHeight = 18.sp,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = align.toTextAlign(),
                                    )
                                }
                                if (useVerticalDividers && idx < colCount - 1) {
                                    Box(
                                        modifier = Modifier
                                            .width(0.6.dp)
                                            .fillMaxHeight()
                                            .background(borderColor),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (table.rows.size > pageSize) {
                HorizontalDivider(thickness = 0.6.dp, color = borderColor)
                DisableSelection {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val remaining = (table.rows.size - visibleLimit).coerceAtLeast(0)
                        TextButton(
                            onClick = {
                                visibleLimit = if (remaining > 0) {
                                    (visibleLimit + pageSize).coerceAtMost(table.rows.size)
                                } else {
                                    pageSize
                                }
                            },
                        ) {
                            Text(
                                text = if (remaining > 0) {
                                    val nextStep = remaining.coerceAtMost(pageSize)
                                    s.agentMarkdownExpandRows(nextStep, remaining, table.rows.size)
                                } else {
                                    s.agentMarkdownCollapseRows(table.rows.size)
                                },
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun TableColumnAlign.toTextAlign(): TextAlign = when (this) {
    TableColumnAlign.LEFT -> TextAlign.Start
    TableColumnAlign.CENTER -> TextAlign.Center
    TableColumnAlign.RIGHT -> TextAlign.End
}

private fun TableColumnAlign.toBoxAlignment(): Alignment = when (this) {
    TableColumnAlign.LEFT -> Alignment.CenterStart
    TableColumnAlign.CENTER -> Alignment.Center
    TableColumnAlign.RIGHT -> Alignment.CenterEnd
}

// ---------------------------------------------------------------------------
// Pure Block & Inline Markdown Parsers
// ---------------------------------------------------------------------------

private val HeadingRegex = Regex("^(#{1,6})\\s+(.+?)\\s*#*$")
private val HrRegex = Regex("^([-*_])(?:\\s*\\1){2,}\\s*$")
private val BulletRegex = Regex("^(\\s*)[-*+]\\s+(.*)$")
private val OrderedRegex = Regex("^(\\s*)(\\d+)[.)]\\s+(.*)$")
private val TableSeparatorCellRegex = Regex("^:?-{1,}:?$")

internal fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val lines = raw.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<MarkdownBlock>()
    var i = 0

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // 1. Fenced code block (``` or ~~~)
        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
            val fence = if (trimmed.startsWith("```")) "```" else "~~~"
            val lang = trimmed.removePrefix(fence).trim()
            val codeBuf = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                codeBuf.append(lines[i])
                i++
            }
            if (i < lines.size) i++ // skip closing fence
            blocks.add(MarkdownBlock.CodeBlock(language = lang, code = codeBuf.toString()))
            continue
        }

        // 2. GFM Table: header line + matching alignment separator line
        if (i + 1 < lines.size && isTableHeaderAndSeparator(trimmed, lines[i + 1].trim())) {
            val headers = splitTableRow(trimmed)
            val alignments = parseTableAlignments(lines[i + 1].trim(), headers.size)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size) {
                val rowTrimmed = lines[i].trim()
                if (rowTrimmed.isEmpty() || !isPotentialTableRow(rowTrimmed)) break
                val cells = splitTableRow(rowTrimmed)
                rows.add(
                    List(headers.size) { col -> cells.getOrElse(col) { "" } },
                )
                i++
            }
            if (headers.isNotEmpty()) {
                blocks.add(MarkdownBlock.Table(headers = headers, alignments = alignments, rows = rows))
                continue
            }
        }

        // 3. Heading
        val headingMatch = HeadingRegex.matchEntire(trimmed)
        if (headingMatch != null) {
            val level = headingMatch.groupValues[1].length
            val text = headingMatch.groupValues[2].trim()
            blocks.add(MarkdownBlock.Heading(level = level, text = text))
            i++
            continue
        }

        // 4. Horizontal rule
        if (HrRegex.matches(trimmed)) {
            blocks.add(MarkdownBlock.HorizontalRule)
            i++
            continue
        }

        // 5. Blockquote (merge consecutive '>' lines)
        if (trimmed.startsWith(">")) {
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines.add(lines[i].trim().removePrefix(">").trimStart())
                i++
            }
            blocks.add(MarkdownBlock.Blockquote(quoteLines))
            continue
        }

        // 6. Unordered list item
        val bulletMatch = BulletRegex.matchEntire(line)
        if (bulletMatch != null) {
            val indent = bulletMatch.groupValues[1].length / 2
            val text = bulletMatch.groupValues[2].trim()
            blocks.add(MarkdownBlock.BulletListItem(indent = indent, text = text))
            i++
            continue
        }

        // 7. Ordered list item
        val orderedMatch = OrderedRegex.matchEntire(line)
        if (orderedMatch != null) {
            val indent = orderedMatch.groupValues[1].length / 2
            val number = orderedMatch.groupValues[2]
            val text = orderedMatch.groupValues[3].trim()
            blocks.add(MarkdownBlock.OrderedListItem(indent = indent, number = number, text = text))
            i++
            continue
        }

        // 8. Paragraph (merge consecutive plain lines until blank or another block starts)
        val paraLines = mutableListOf<String>()
        while (i < lines.size) {
            val cur = lines[i]
            val curTrimmed = cur.trim()
            if (curTrimmed.isEmpty()) break
            if (paraLines.isNotEmpty() && startsSpecialBlock(lines, i)) break
            paraLines.add(curTrimmed)
            i++
        }
        blocks.add(MarkdownBlock.Paragraph(paraLines.joinToString("\n")))
    }

    return blocks
}

private fun startsSpecialBlock(lines: List<String>, index: Int): Boolean {
    val line = lines[index]
    val trimmed = line.trim()
    if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) return true
    if (HeadingRegex.matches(trimmed)) return true
    if (HrRegex.matches(trimmed)) return true
    if (trimmed.startsWith(">")) return true
    if (BulletRegex.matches(line) || OrderedRegex.matches(line)) return true
    if (index + 1 < lines.size && isTableHeaderAndSeparator(trimmed, lines[index + 1].trim())) {
        return true
    }
    return false
}

private fun isPotentialTableRow(trimmed: String): Boolean = trimmed.contains('|')

private fun isTableHeaderAndSeparator(headerLine: String, separatorLine: String): Boolean {
    if (!isPotentialTableRow(headerLine)) return false
    val headerCells = splitTableRow(headerLine)
    if (headerCells.isEmpty()) return false
    if (headerCells.size > 1 && !separatorLine.contains('|')) return false
    if (headerCells.size == 1 && !separatorLine.contains('|')) return false
    val sepCells = splitTableRow(separatorLine)
    return sepCells.size == headerCells.size && sepCells.all { TableSeparatorCellRegex.matches(it) }
}

private fun splitTableRow(trimmed: String): List<String> {
    var s = trimmed
    if (s.startsWith("|")) s = s.substring(1)
    if (s.endsWith("|") && !s.endsWith("\\|")) s = s.dropLast(1)
    val cells = mutableListOf<String>()
    val cur = StringBuilder()
    var idx = 0
    var inInlineCode = false
    while (idx < s.length) {
        val ch = s[idx]
        if (ch == '\\' && !inInlineCode && idx + 1 < s.length && s[idx + 1] == '|') {
            cur.append('|')
            idx += 2
        } else if (ch == '`') {
            inInlineCode = !inInlineCode
            cur.append(ch)
            idx++
        } else if (ch == '|' && !inInlineCode) {
            cells.add(cur.toString().trim())
            cur.clear()
            idx++
        } else {
            cur.append(ch)
            idx++
        }
    }
    cells.add(cur.toString().trim())
    return cells
}

private fun parseTableAlignments(separatorLine: String, colCount: Int): List<TableColumnAlign> {
    val cells = splitTableRow(separatorLine)
    return List(colCount) { idx ->
        val cell = cells.getOrNull(idx).orEmpty()
        val left = cell.startsWith(":")
        val right = cell.endsWith(":")
        when {
            left && right -> TableColumnAlign.CENTER
            right -> TableColumnAlign.RIGHT
            else -> TableColumnAlign.LEFT
        }
    }
}

internal fun buildInlineMarkdown(
    text: String,
    linkColor: Color,
    inlineCodeBg: Color,
    inlineCodeFg: Color,
): AnnotatedString = buildAnnotatedString {
    appendInlineMarkdown(
        text = text,
        linkColor = linkColor,
        inlineCodeBg = inlineCodeBg,
        inlineCodeFg = inlineCodeFg,
        depth = 0,
    )
}

private fun AnnotatedString.Builder.appendInlineMarkdown(
    text: String,
    linkColor: Color,
    inlineCodeBg: Color,
    inlineCodeFg: Color,
    depth: Int,
) {
    if (depth > 4) {
        append(text)
        return
    }
    var i = 0
    val len = text.length
    while (i < len) {
        val ch = text[i]

        // Escaped character
        if (ch == '\\' && i + 1 < len && text[i + 1] in charArrayOf('\\', '*', '_', '`', '[', ']', '~', '|')) {
            append(text[i + 1])
            i += 2
            continue
        }

        // Inline code: `code`
        if (ch == '`') {
            val end = text.indexOf('`', i + 1)
            if (end > i + 1) {
                val startIdx = length
                append(text.substring(i + 1, end))
                addStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        background = inlineCodeBg,
                        color = inlineCodeFg,
                    ),
                    start = startIdx,
                    end = length,
                )
                i = end + 1
                continue
            }
        }

        // Link: [label](url)
        if (ch == '[') {
            val closeBracket = text.indexOf(']', i + 1)
            if (closeBracket > i + 1 && closeBracket + 1 < len && text[closeBracket + 1] == '(') {
                val closeParen = text.indexOf(')', closeBracket + 2)
                if (closeParen > closeBracket + 2) {
                    val label = text.substring(i + 1, closeBracket)
                    val url = text.substring(closeBracket + 2, closeParen).trim()
                    val linkStyle = SpanStyle(
                        color = linkColor,
                        textDecoration = TextDecoration.Underline,
                        fontWeight = FontWeight.Medium,
                    )
                    if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
                        val linkIdx = pushLink(
                            LinkAnnotation.Url(
                                url = url,
                                styles = TextLinkStyles(style = linkStyle),
                            ),
                        )
                        appendInlineMarkdown(label, linkColor, inlineCodeBg, inlineCodeFg, depth + 1)
                        pop(linkIdx)
                    } else {
                        val startIdx = length
                        appendInlineMarkdown(label, linkColor, inlineCodeBg, inlineCodeFg, depth + 1)
                        addStyle(linkStyle, start = startIdx, end = length)
                    }
                    i = closeParen + 1
                    continue
                }
            }
        }

        // Bold + Italic: ***text***
        if (text.startsWith("***", i)) {
            val end = text.indexOf("***", i + 3)
            if (end > i + 3) {
                val startIdx = length
                appendInlineMarkdown(text.substring(i + 3, end), linkColor, inlineCodeBg, inlineCodeFg, depth + 1)
                addStyle(
                    SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
                    start = startIdx,
                    end = length,
                )
                i = end + 3
                continue
            }
        }

        // Bold: **text**
        if (text.startsWith("**", i)) {
            val end = text.indexOf("**", i + 2)
            if (end > i + 2) {
                val startIdx = length
                appendInlineMarkdown(text.substring(i + 2, end), linkColor, inlineCodeBg, inlineCodeFg, depth + 1)
                addStyle(
                    SpanStyle(fontWeight = FontWeight.Bold),
                    start = startIdx,
                    end = length,
                )
                i = end + 2
                continue
            }
        }

        // Bold: __text__ (skip pure ASCII identifier tokens like __init__ / __main__)
        if (text.startsWith("__", i)) {
            val prevIsWord = i > 0 && (text[i - 1].isLetterOrDigit() || text[i - 1] == '_')
            if (!prevIsWord) {
                val end = text.indexOf("__", i + 2)
                val nextAfterEndIsWord = end > i + 2 && end + 2 < len && (text[end + 2].isLetterOrDigit() || text[end + 2] == '_')
                if (end > i + 2 && !nextAfterEndIsWord) {
                    val inner = text.substring(i + 2, end)
                    val isAsciiIdentifier = inner.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' }
                    if (!isAsciiIdentifier) {
                        val startIdx = length
                        appendInlineMarkdown(inner, linkColor, inlineCodeBg, inlineCodeFg, depth + 1)
                        addStyle(
                            SpanStyle(fontWeight = FontWeight.Bold),
                            start = startIdx,
                            end = length,
                        )
                        i = end + 2
                        continue
                    }
                }
            }
        }

        // Strikethrough: ~~text~~
        if (text.startsWith("~~", i)) {
            val end = text.indexOf("~~", i + 2)
            if (end > i + 2) {
                val startIdx = length
                appendInlineMarkdown(text.substring(i + 2, end), linkColor, inlineCodeBg, inlineCodeFg, depth + 1)
                addStyle(
                    SpanStyle(textDecoration = TextDecoration.LineThrough),
                    start = startIdx,
                    end = length,
                )
                i = end + 2
                continue
            }
        }

        // Italic: *text* (avoid matching stray spaces like "* ")
        if (ch == '*' && i + 1 < len && text[i + 1] != ' ' && text[i + 1] != '*') {
            val end = text.indexOf('*', i + 1)
            if (end > i + 1 && text[end - 1] != ' ') {
                val startIdx = length
                appendInlineMarkdown(text.substring(i + 1, end), linkColor, inlineCodeBg, inlineCodeFg, depth + 1)
                addStyle(
                    SpanStyle(fontStyle = FontStyle.Italic),
                    start = startIdx,
                    end = length,
                )
                i = end + 1
                continue
            }
        }

        append(ch)
        i++
    }
}
