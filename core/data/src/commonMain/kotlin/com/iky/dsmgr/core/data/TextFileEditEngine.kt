package com.iky.dsmgr.core.data

/**
 * Pure Kotlin text slicing, search, partial replacement, and unified-diff engine
 * shared by the full-screen File Station text editor and the AI Agent `read_text_file` / `edit_text_file` tools.
 */
data class TextEditOperation(
    val oldText: String,
    val newText: String,
    val replaceAll: Boolean = false,
)

data class TextEditOutcome(
    val updatedContent: String,
    val replacementsCount: Int,
    val unifiedDiff: String,
)

data class TextLineSlice(
    val text: String,
    val totalLines: Int,
    val startLine: Int,
    val endLine: Int,
    val hasMoreLines: Boolean,
    val truncatedByChars: Boolean,
    val singleLineTruncated: Boolean = false,
)

object TextFileEditEngine {

    fun findAllMatches(
        content: String,
        query: String,
        ignoreCase: Boolean = true,
    ): List<IntRange> {
        if (query.isEmpty() || content.isEmpty()) return emptyList()
        val matches = mutableListOf<IntRange>()
        var searchFrom = 0
        while (searchFrom <= content.length - query.length) {
            val idx = content.indexOf(query, startIndex = searchFrom, ignoreCase = ignoreCase)
            if (idx < 0) break
            matches += idx until (idx + query.length)
            searchFrom = idx + query.length
        }
        return matches
    }

    fun replaceSingleMatch(
        content: String,
        matchRange: IntRange,
        replacement: String,
    ): String {
        if (matchRange.first < 0 || matchRange.last >= content.length || matchRange.first > matchRange.last) {
            return content
        }
        return buildString(content.length - (matchRange.last - matchRange.first + 1) + replacement.length) {
            append(content, 0, matchRange.first)
            append(replacement)
            append(content, matchRange.last + 1, content.length)
        }
    }

    fun replaceAllMatches(
        content: String,
        query: String,
        replacement: String,
        ignoreCase: Boolean = true,
    ): Pair<String, Int> {
        val matches = findAllMatches(content, query, ignoreCase)
        if (matches.isEmpty()) return content to 0
        val result = buildString(content.length) {
            var cursor = 0
            for (range in matches) {
                append(content, cursor, range.first)
                append(replacement)
                cursor = range.last + 1
            }
            append(content, cursor, content.length)
        }
        return result to matches.size
    }

    fun sliceLines(
        content: String,
        startLine: Int? = null,
        endLine: Int? = null,
        showLineNumbers: Boolean = true,
        maxDefaultLines: Int = 400,
        maxChars: Int = 32_768,
    ): TextLineSlice {
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")
        if (normalized.isEmpty()) {
            return TextLineSlice(
                text = "",
                totalLines = 0,
                startLine = 1,
                endLine = 0,
                hasMoreLines = false,
                truncatedByChars = false,
            )
        }
        val lines = normalized.split('\n')
        val totalLines = lines.size
        val effectiveStart = (startLine ?: 1).coerceIn(1, totalLines)
        val requestedEnd = endLine ?: (effectiveStart + maxDefaultLines - 1)
        val effectiveEnd = requestedEnd.coerceIn(effectiveStart, totalLines)

        val sb = StringBuilder()
        var actualEnd = effectiveStart - 1
        var truncatedByChars = false
        var singleLineTruncated = false
        for (lineNum in effectiveStart..effectiveEnd) {
            val lineBody = lines[lineNum - 1]
            val formatted = if (showLineNumbers) "$lineNum: $lineBody" else lineBody
            val sepLen = if (sb.isNotEmpty()) 1 else 0
            if (sb.length + sepLen + formatted.length > maxChars) {
                if (sb.isEmpty()) {
                    sb.append(formatted.take(maxChars))
                    actualEnd = lineNum
                    singleLineTruncated = true
                }
                truncatedByChars = true
                break
            }
            if (sepLen > 0) sb.append('\n')
            sb.append(formatted)
            actualEnd = lineNum
        }

        val resolvedEnd = actualEnd.coerceAtLeast(effectiveStart)
        val hasMore = resolvedEnd < totalLines
        return TextLineSlice(
            text = sb.toString(),
            totalLines = totalLines,
            startLine = effectiveStart,
            endLine = resolvedEnd,
            hasMoreLines = hasMore,
            truncatedByChars = truncatedByChars,
            singleLineTruncated = singleLineTruncated,
        )
    }

    fun applyEdits(
        originalContent: String,
        edits: List<TextEditOperation>,
        maxDiffChars: Int = 3_000,
    ): Result<TextEditOutcome> {
        if (edits.isEmpty()) {
            return Result.failure(IllegalArgumentException("Parameter 'edits' must contain at least one edit operation."))
        }
        val baseNormalized = originalContent.replace("\r\n", "\n").replace("\r", "\n")
        var current = baseNormalized
        var totalReplacements = 0

        for ((index, op) in edits.withIndex()) {
            val oldNorm = op.oldText.replace("\r\n", "\n").replace("\r", "\n")
            val newNorm = op.newText.replace("\r\n", "\n").replace("\r", "\n")
            if (oldNorm.isEmpty()) {
                return Result.failure(IllegalArgumentException("Edit #${index + 1}: 'old_text' cannot be empty."))
            }
            if (oldNorm == newNorm) {
                return Result.failure(IllegalArgumentException("Edit #${index + 1}: 'new_text' is identical to 'old_text' (no-op)."))
            }
            val matches = findAllMatches(current, oldNorm, ignoreCase = false)
            if (matches.isEmpty()) {
                val snippet = oldNorm.take(120).replace("\n", "\\n")
                return Result.failure(
                    IllegalArgumentException(
                        "Edit #${index + 1}: target 'old_text' not found ('$snippet'). Call read_text_file first to verify exact text and indentation.",
                    ),
                )
            }
            if (matches.size > 1 && !op.replaceAll) {
                return Result.failure(
                    IllegalArgumentException(
                        "Edit #${index + 1}: 'old_text' matched ${matches.size} locations. Provide more surrounding context lines to make it unique, or set replace_all=true.",
                    ),
                )
            }
            val (next, count) = if (op.replaceAll) {
                replaceAllMatches(current, oldNorm, newNorm, ignoreCase = false)
            } else {
                replaceSingleMatch(current, matches.first(), newNorm) to 1
            }
            current = next
            totalReplacements += count
        }

        if (current == baseNormalized) {
            return Result.failure(
                IllegalArgumentException("Combined edits produced no net change to file content."),
            )
        }

        val diff = buildCompactUnifiedDiff(baseNormalized, current, maxChars = maxDiffChars)
        return Result.success(
            TextEditOutcome(
                updatedContent = current,
                replacementsCount = totalReplacements,
                unifiedDiff = diff,
            ),
        )
    }

    internal fun buildCompactUnifiedDiff(
        oldContent: String,
        newContent: String,
        contextLines: Int = 2,
        maxChars: Int = 3_000,
    ): String {
        if (oldContent == newContent) return "(no changes)"
        val oldLines = if (oldContent.isEmpty()) emptyList() else oldContent.split('\n')
        val newLines = if (newContent.isEmpty()) emptyList() else newContent.split('\n')

        // Trim identical prefix and suffix to keep diff O(changed) even on large files
        var prefix = 0
        val minLen = minOf(oldLines.size, newLines.size)
        while (prefix < minLen && oldLines[prefix] == newLines[prefix]) {
            prefix++
        }
        var oldEnd = oldLines.size
        var newEnd = newLines.size
        while (oldEnd > prefix && newEnd > prefix && oldLines[oldEnd - 1] == newLines[newEnd - 1]) {
            oldEnd--
            newEnd--
        }

        val ctxStart = (prefix - contextLines).coerceAtLeast(0)
        val oldCtxEnd = (oldEnd + contextLines).coerceAtMost(oldLines.size)
        val newCtxEnd = (newEnd + contextLines).coerceAtMost(newLines.size)

        val sb = StringBuilder()
        sb.appendLine("@@ -${ctxStart + 1},${oldCtxEnd - ctxStart} +${ctxStart + 1},${newCtxEnd - ctxStart} @@")
        for (i in ctxStart until prefix) {
            sb.appendLine(" ${oldLines[i]}")
        }
        val oldChangedCount = oldEnd - prefix
        val newChangedCount = newEnd - prefix
        var truncated = false
        if (oldChangedCount > 0 && newChangedCount > 0 &&
            oldChangedCount.toLong() * newChangedCount.toLong() <= 40_000L
        ) {
            // LCS line diff inside the changed window for crisp multi-hunk readability
            val ops = computeLcsDiff(
                oldLines.subList(prefix, oldEnd),
                newLines.subList(prefix, newEnd),
            )
            for ((tag, line) in ops) {
                if (sb.length >= maxChars) {
                    truncated = true
                    break
                }
                sb.append(tag).append(line).append('\n')
            }
        } else {
            for (i in prefix until oldEnd) {
                if (sb.length >= maxChars) {
                    truncated = true
                    break
                }
                sb.append('-').append(oldLines[i]).append('\n')
            }
            if (!truncated) {
                for (i in prefix until newEnd) {
                    if (sb.length >= maxChars) {
                        truncated = true
                        break
                    }
                    sb.append('+').append(newLines[i]).append('\n')
                }
            }
        }
        if (!truncated) {
            for (i in oldEnd until oldCtxEnd) {
                if (sb.length >= maxChars) {
                    truncated = true
                    break
                }
                sb.append(' ').append(oldLines[i]).append('\n')
            }
        }
        val text = sb.toString().trimEnd()
        return if (truncated || text.length > maxChars) {
            text.take(maxChars) + "\n... [diff truncated]"
        } else {
            text
        }
    }

    private fun computeLcsDiff(a: List<String>, b: List<String>): List<Pair<Char, String>> {
        val m = a.size
        val n = b.size
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }
        val out = mutableListOf<Pair<Char, String>>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            when {
                a[i] == b[j] -> {
                    out += ' ' to a[i]
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    out += '-' to a[i]
                    i++
                }
                else -> {
                    out += '+' to b[j]
                    j++
                }
            }
        }
        while (i < m) {
            out += '-' to a[i++]
        }
        while (j < n) {
            out += '+' to b[j++]
        }
        return out
    }
}
