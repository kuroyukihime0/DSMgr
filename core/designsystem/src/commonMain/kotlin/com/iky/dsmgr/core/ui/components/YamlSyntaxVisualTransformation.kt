package com.iky.dsmgr.core.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Lightweight, zero-dependency real-time YAML syntax highlighter for Compose text editors.
 * Uses [OffsetMapping.Identity] so cursor & selection offsets remain exact.
 */
class YamlVisualTransformation(
    private val darkTheme: Boolean,
) : VisualTransformation {

    private val commentColor = if (darkTheme) Color(0xFF6B7D99) else Color(0xFF64748B)
    private val keyColor = if (darkTheme) Color(0xFF7CB2FF) else Color(0xFF1D4ED8)
    private val stringColor = if (darkTheme) Color(0xFF6EE7B7) else Color(0xFF047857)
    private val numberColor = if (darkTheme) Color(0xFF38BDF8) else Color(0xFF0284C7)
    private val boolColor = if (darkTheme) Color(0xFFFBBF24) else Color(0xFFD97706)
    private val punctuationColor = if (darkTheme) Color(0xFFA78BFA) else Color(0xFF7C3AED)
    private val envVarColor = if (darkTheme) Color(0xFFF472B6) else Color(0xFFBE185D)

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val builder = AnnotatedString.Builder(raw)
        var lineStart = 0

        while (lineStart < raw.length) {
            val lineEnd = raw.indexOf('\n', lineStart).let { if (it == -1) raw.length else it }
            highlightLine(raw, lineStart, lineEnd, builder)
            lineStart = lineEnd + 1
        }

        return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
    }

    private fun highlightLine(
        raw: String,
        start: Int,
        end: Int,
        builder: AnnotatedString.Builder,
    ) {
        if (start >= end) return
        val line = raw.substring(start, end)
        val trimmedStart = line.indexOfFirst { !it.isWhitespace() }
        if (trimmedStart == -1) return

        // Full-line comment
        if (line[trimmedStart] == '#') {
            builder.addStyle(
                SpanStyle(color = commentColor, fontStyle = FontStyle.Italic),
                start + trimmedStart,
                end,
            )
            return
        }

        // Find inline comment outside quotes
        val commentIdx = findCommentIndex(line)
        val codeEnd = if (commentIdx != -1) commentIdx else line.length
        if (commentIdx != -1) {
            builder.addStyle(
                SpanStyle(color = commentColor, fontStyle = FontStyle.Italic),
                start + commentIdx,
                end,
            )
        }

        val code = line.substring(0, codeEnd)
        var cursor = trimmedStart

        // List item dash "- "
        if (code.startsWith("- ", startIndex = cursor) || (cursor == code.lastIndex && code[cursor] == '-')) {
            builder.addStyle(
                SpanStyle(color = punctuationColor, fontWeight = FontWeight.Bold),
                start + cursor,
                start + cursor + 1,
            )
            cursor += 1
            while (cursor < code.length && code[cursor].isWhitespace()) cursor++
        }

        // Key: value detection (colon followed by whitespace or end-of-line, outside quotes)
        val colonIdx = findKeyColonIndex(code, cursor)
        if (colonIdx != -1) {
            builder.addStyle(
                SpanStyle(color = keyColor, fontWeight = FontWeight.SemiBold),
                start + cursor,
                start + colonIdx,
            )
            builder.addStyle(
                SpanStyle(color = punctuationColor),
                start + colonIdx,
                start + colonIdx + 1,
            )
            highlightValue(code, colonIdx + 1, start, builder)
        } else {
            highlightValue(code, cursor, start, builder)
        }
    }

    private fun highlightValue(
        code: String,
        from: Int,
        lineOffset: Int,
        builder: AnnotatedString.Builder,
    ) {
        var idx = from
        while (idx < code.length && code[idx].isWhitespace()) idx++
        if (idx >= code.length) return

        val value = code.substring(idx).trimEnd()
        val valStart = lineOffset + idx
        val valEnd = valStart + value.length

        // Quoted string
        if ((value.startsWith("\"") && value.endsWith("\"") && value.length >= 2) ||
            (value.startsWith("'") && value.endsWith("'") && value.length >= 2)
        ) {
            builder.addStyle(SpanStyle(color = stringColor), valStart, valEnd)
            highlightEnvVars(value, valStart, builder)
            return
        }

        // Boolean / null keywords
        if (value.lowercase() in BOOLEAN_KEYWORDS) {
            builder.addStyle(
                SpanStyle(color = boolColor, fontWeight = FontWeight.Medium),
                valStart,
                valEnd,
            )
            return
        }

        // Pure number or port mapping (e.g. 8080, 3.8, 8080:80)
        if (value.matches(NUMBER_OR_PORT_REGEX)) {
            builder.addStyle(SpanStyle(color = numberColor), valStart, valEnd)
            return
        }

        // Inline flow collections [ ... ] or { ... }
        if ((value.startsWith("[") && value.endsWith("]")) ||
            (value.startsWith("{") && value.endsWith("}"))
        ) {
            builder.addStyle(SpanStyle(color = punctuationColor), valStart, valStart + 1)
            builder.addStyle(SpanStyle(color = punctuationColor), valEnd - 1, valEnd)
        }

        // Highlight any ${ENV_VAR} inside unquoted values
        highlightEnvVars(value, valStart, builder)
    }

    private fun highlightEnvVars(
        segment: String,
        baseOffset: Int,
        builder: AnnotatedString.Builder,
    ) {
        ENV_VAR_REGEX.findAll(segment).forEach { match ->
            builder.addStyle(
                SpanStyle(color = envVarColor, fontWeight = FontWeight.Medium),
                baseOffset + match.range.first,
                baseOffset + match.range.last + 1,
            )
        }
    }

    private fun isUnescapedDoubleQuote(text: String, index: Int): Boolean {
        if (text[index] != '"') return false
        var backslashes = 0
        var i = index - 1
        while (i >= 0 && text[i] == '\\') {
            backslashes++
            i--
        }
        return backslashes % 2 == 0
    }

    private fun findCommentIndex(line: String): Int {
        var inSingle = false
        var inDouble = false
        for (i in line.indices) {
            val ch = line[i]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle && isUnescapedDoubleQuote(line, i) -> inDouble = !inDouble
                ch == '#' && !inSingle && !inDouble && (i == 0 || line[i - 1].isWhitespace()) -> return i
            }
        }
        return -1
    }

    private fun findKeyColonIndex(code: String, from: Int): Int {
        var inSingle = false
        var inDouble = false
        for (i in from until code.length) {
            val ch = code[i]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle && isUnescapedDoubleQuote(code, i) -> inDouble = !inDouble
                ch == ':' && !inSingle && !inDouble -> {
                    val nextIsSpaceOrEnd = (i == code.lastIndex) || code[i + 1].isWhitespace()
                    if (nextIsSpaceOrEnd && i > from) return i
                }
            }
        }
        return -1
    }

    companion object {
        private val BOOLEAN_KEYWORDS = setOf("true", "false", "null", "~", "yes", "no")
        private val NUMBER_OR_PORT_REGEX = Regex("""^-?\d+(\.\d+)?(:\d+(/tcp|/udp)?)?$""")
        private val ENV_VAR_REGEX = Regex("""\$\{[^}]+\}""")
    }
}
