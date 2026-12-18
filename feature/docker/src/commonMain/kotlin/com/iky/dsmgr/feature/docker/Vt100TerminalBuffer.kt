package com.iky.dsmgr.feature.docker

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight

internal data class RenderedTerminalLine(
    val id: Long,
    val text: AnnotatedString,
)

internal data class TerminalCommandOutput(
    val id: Long,
    val command: String,
    val output: String,
    val lineCount: Int,
)

/**
 * Pure-Kotlin VT100/xterm 2D terminal screen buffer for KMP (Android / iOS / Desktop).
 *
 * Supports:
 * - Primary buffer (with bounded scrollback) + Alternate screen buffer (`CSI ?1049h/l`, `?1047h/l`, `?47h/l`)
 * - 2D cursor addressing (`H/f`, `A/B/C/D/E/F/G/d`, `ESC 7/8`, `CSI s/u`, `ESC M`)
 * - Scroll regions (`CSI top;bottom r`), line/char insert & delete (`L/M/P/@/X`), scroll (`S/T`)
 * - Display/line erase (`J 0/1/2/3`, `K 0/1/2`)
 * - SGR attributes: bold, inverse (`7m/27m`), 16-color, 256-color (`38;5;n` / `48;5;n`), and 24-bit RGB
 * - Dynamic viewport resize and clean plain-text extraction for AI handoff
 */
internal class Vt100TerminalBuffer(
    initialRows: Int = 24,
    initialCols: Int = 80,
    private val maxScrollback: Int = 2500,
    private val defaultFg: Color = Color(0xFFE5EDF9),
    private val defaultBg: Color = Color(0xFF0B1120),
) {
    private data class Cell(
        val ch: Char = ' ',
        val fg: Color? = null,
        val bg: Color? = null,
        val bold: Boolean = false,
        val inverse: Boolean = false,
    )

    private class ScreenLine(val id: Long) {
        val cells = ArrayList<Cell>()
        var cached: AnnotatedString? = null
        var wrappedFromPrev: Boolean = false

        fun invalidate() {
            cached = null
        }

        fun clear() {
            wrappedFromPrev = false
            if (cells.isNotEmpty()) {
                cells.clear()
                invalidate()
            }
        }

        fun rawText(): String {
            if (cells.isEmpty()) return ""
            val sb = StringBuilder(cells.size)
            for (c in cells) sb.append(c.ch)
            return sb.toString()
        }

        fun plainText(): String = rawText().trimEnd()

        fun render(defaultFg: Color, defaultBg: Color): AnnotatedString {
            cached?.let { return it }
            if (cells.isEmpty()) {
                val empty = AnnotatedString("")
                cached = empty
                return empty
            }
            var lastNonBlank = cells.lastIndex
            while (lastNonBlank >= 0) {
                val c = cells[lastNonBlank]
                if (c.ch != ' ' || c.bg != null || c.inverse) break
                lastNonBlank--
            }
            if (lastNonBlank < 0) {
                val empty = AnnotatedString("")
                cached = empty
                return empty
            }
            val builder = AnnotatedString.Builder(lastNonBlank + 1)
            var i = 0
            while (i <= lastNonBlank) {
                val sample = cells[i]
                val fg = if (sample.inverse) (sample.bg ?: defaultBg) else sample.fg
                val bg = if (sample.inverse) (sample.fg ?: defaultFg) else sample.bg
                val bold = sample.bold
                val start = i
                while (i <= lastNonBlank) {
                    val cur = cells[i]
                    val curFg = if (cur.inverse) (cur.bg ?: defaultBg) else cur.fg
                    val curBg = if (cur.inverse) (cur.fg ?: defaultFg) else cur.bg
                    if (curFg != fg || curBg != bg || cur.bold != bold) break
                    builder.append(cur.ch)
                    i++
                }
                if (fg != null || bg != null || bold) {
                    builder.addStyle(
                        style = SpanStyle(
                            color = fg ?: Color.Unspecified,
                            background = bg ?: Color.Unspecified,
                            fontWeight = if (bold) FontWeight.Bold else null,
                        ),
                        start = start,
                        end = i,
                    )
                }
            }
            val result = builder.toAnnotatedString()
            cached = result
            return result
        }
    }

    private var nextLineId = 1L
    private var rows: Int = initialRows.coerceIn(6, 120)
    private var cols: Int = initialCols.coerceIn(20, 240)

    private val scrollback = ArrayList<ScreenLine>()
    private var primaryScreen = ArrayList<ScreenLine>(rows).apply {
        repeat(rows) { add(ScreenLine(nextLineId++)) }
    }
    private var altScreen = ArrayList<ScreenLine>(rows).apply {
        repeat(rows) { add(ScreenLine(nextLineId++)) }
    }

    var isAlternateScreen: Boolean = false
        private set

    private val activeScreen: ArrayList<ScreenLine>
        get() = if (isAlternateScreen) altScreen else primaryScreen

    private var cursorRow = 0
    private var cursorCol = 0
    private var pendingWrap = false
    private var scrollTop = 0
    private var scrollBottom = rows - 1

    private var savedRow = 0
    private var savedCol = 0
    private var savedPrimaryRow = 0
    private var savedPrimaryCol = 0

    private var currentFg: Color? = null
    private var currentBg: Color? = null
    private var currentBold = false
    private var currentInverse = false

    private data class CommandMarker(
        val id: Long,
        val command: String,
        val startLineId: Long,
    )

    private var nextCommandMarkerId = 1L
    private val commandMarkers = ArrayList<CommandMarker>()

    private val pendingEsc = StringBuilder()
    private var inEsc = false

    /**
     * Records a user-submitted command at the current primary cursor line so its full output
     * (even across dozens of screens in scrollback) can be extracted and copied in one tap.
     */
    fun recordCommandSent(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty() || isAlternateScreen) return
        val currentLineId = primaryScreen[cursorRow.coerceIn(0, primaryScreen.lastIndex)].id
        commandMarkers.add(
            CommandMarker(
                id = nextCommandMarkerId++,
                command = trimmed,
                startLineId = currentLineId,
            ),
        )
        if (commandMarkers.size > MAX_COMMAND_MARKERS) {
            commandMarkers.removeAt(0)
        }
    }

    fun resize(newRows: Int, newCols: Int) {
        val targetRows = newRows.coerceIn(6, 120)
        val targetCols = newCols.coerceIn(20, 240)
        if (targetRows == rows && targetCols == cols) return

        fun resizeScreen(screen: ArrayList<ScreenLine>, pushToScrollback: Boolean): Int {
            var pushedCount = 0
            if (targetRows > screen.size) {
                repeat(targetRows - screen.size) { screen.add(ScreenLine(nextLineId++)) }
            } else if (targetRows < screen.size) {
                val excess = screen.size - targetRows
                if (pushToScrollback) {
                    // Trim trailing empty rows first before pushing top rows into scrollback
                    var remaining = excess
                    while (remaining > 0 && screen.size > targetRows && screen.last().cells.isEmpty()) {
                        screen.removeAt(screen.lastIndex)
                        remaining--
                    }
                    repeat(remaining) {
                        if (screen.size > targetRows) {
                            pushScrollback(screen.removeAt(0))
                            pushedCount++
                        }
                    }
                } else {
                    while (screen.size > targetRows) {
                        screen.removeAt(screen.lastIndex)
                    }
                }
            }
            for (line in screen) {
                if (line.cells.size > targetCols) {
                    line.cells.subList(targetCols, line.cells.size).clear()
                    line.invalidate()
                }
            }
            return pushedCount
        }

        val pushedPrimary = resizeScreen(primaryScreen, pushToScrollback = true)
        resizeScreen(altScreen, pushToScrollback = false)
        rows = targetRows
        cols = targetCols
        scrollTop = 0
        scrollBottom = rows - 1
        if (isAlternateScreen) {
            cursorRow = cursorRow.coerceIn(0, rows - 1)
            savedPrimaryRow = (savedPrimaryRow - pushedPrimary).coerceIn(0, rows - 1)
        } else {
            cursorRow = (cursorRow - pushedPrimary).coerceIn(0, rows - 1)
            savedPrimaryRow = savedPrimaryRow.coerceIn(0, rows - 1)
        }
        cursorCol = cursorCol.coerceIn(0, cols - 1)
        savedRow = (savedRow - if (!isAlternateScreen) pushedPrimary else 0).coerceIn(0, rows - 1)
        savedCol = savedCol.coerceIn(0, cols - 1)
        savedPrimaryCol = savedPrimaryCol.coerceIn(0, cols - 1)
        pendingWrap = false
    }

    fun clear() {
        scrollback.clear()
        commandMarkers.clear()
        for (line in primaryScreen) line.clear()
        for (line in altScreen) line.clear()
        cursorRow = 0
        cursorCol = 0
        pendingWrap = false
        scrollTop = 0
        scrollBottom = rows - 1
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
                    pendingWrap = false
                }
                '\n', '\u000b', '\u000c' -> {
                    lineFeed()
                }
                '\b', '\u007f' -> {
                    pendingWrap = false
                    if (cursorCol > 0) cursorCol--
                }
                '\u0007' -> Unit // BEL
                '\t' -> {
                    val nextTab = ((cursorCol / 8) + 1) * 8
                    val target = nextTab.coerceAtMost(cols - 1)
                    if (cursorCol == target) {
                        writeChar(' ')
                    } else {
                        while (cursorCol < target) {
                            writeChar(' ')
                        }
                    }
                }
                else -> {
                    if (ch.code >= 0x20) {
                        writeChar(ch)
                    }
                }
            }
        }
    }

    fun snapshot(): List<RenderedTerminalLine> {
        if (isAlternateScreen) {
            return altScreen.map { RenderedTerminalLine(it.id, it.render(defaultFg, defaultBg)) }
        }
        // In primary screen, omit trailing blank rows below cursor so normal CLI output stays compact
        var lastVisibleRow = cursorRow.coerceIn(0, primaryScreen.lastIndex)
        for (i in primaryScreen.lastIndex downTo lastVisibleRow + 1) {
            if (primaryScreen[i].cells.any { it.ch != ' ' || it.bg != null || it.inverse }) {
                lastVisibleRow = i
                break
            }
        }
        val out = ArrayList<RenderedTerminalLine>(scrollback.size + lastVisibleRow + 1)
        for (line in scrollback) {
            out.add(RenderedTerminalLine(line.id, line.render(defaultFg, defaultBg)))
        }
        for (i in 0..lastVisibleRow) {
            val line = primaryScreen[i]
            out.add(RenderedTerminalLine(line.id, line.render(defaultFg, defaultBg)))
        }
        return out
    }

    /**
     * Returns clean plain text of the most recent terminal lines for AI handoff.
     */
    fun recentPlainText(maxLines: Int = 60, maxChars: Int = 4000): String {
        val logicalLines = allLogicalLines()
        val trimmed = logicalLines.dropLastWhile { it.isBlank() }.takeLast(maxLines)
        val joined = trimmed.joinToString("\n").trim()
        return if (joined.length <= maxChars) joined else "…\n" + joined.takeLast(maxChars)
    }

    /**
     * Returns the full plain text across the entire scrollback + active screen,
     * with soft-wrapped long lines cleanly rejoined.
     */
    fun allPlainText(): String {
        return allLogicalLines()
            .dropLastWhile { it.isBlank() }
            .joinToString("\n")
            .trimEnd()
    }

    /**
     * Extracts individual command outputs (newest first), supporting outputs that span
     * many screens in scrollback and rejoining soft-wrapped long lines cleanly.
     */
    fun commandOutputs(): List<TerminalCommandOutput> {
        if (isAlternateScreen) {
            val text = allPlainText()
            if (text.isBlank()) return emptyList()
            val count = text.count { it == '\n' } + 1
            return listOf(TerminalCommandOutput(id = 0L, command = "", output = text, lineCount = count))
        }
        val allLines = collectPrimaryLines()
        if (allLines.isEmpty()) return emptyList()

        if (commandMarkers.isEmpty()) {
            val full = joinLogicalLines(allLines).dropLastWhile { it.isBlank() }.joinToString("\n").trimEnd()
            if (full.isBlank()) return emptyList()
            return listOf(
                TerminalCommandOutput(
                    id = 0L,
                    command = "",
                    output = full,
                    lineCount = full.count { it == '\n' } + 1,
                ),
            )
        }

        val results = ArrayList<TerminalCommandOutput>(commandMarkers.size)
        for (i in commandMarkers.indices) {
            val marker = commandMarkers[i]
            val nextStartId = commandMarkers.getOrNull(i + 1)?.startLineId
            val startIdx = allLines.indexOfFirst { it.id >= marker.startLineId }
            if (startIdx < 0) continue
            val endExclusive = if (nextStartId != null) {
                val idx = allLines.indexOfFirst { it.id >= nextStartId }
                if (idx >= startIdx) idx else allLines.size
            } else {
                allLines.size
            }
            if (startIdx >= endExclusive) continue
            val slice = allLines.subList(startIdx, endExclusive)
            val logical = joinLogicalLines(slice)
                .dropLastWhile { it.isBlank() }
                .toMutableList()
            if (logical.isEmpty()) continue

            // Strip echoed prompt + command on the first line when present
            val firstLine = logical.first().trim()
            val cmdPrefix = marker.command.lineSequence().firstOrNull().orEmpty().trim()
            val looksEchoed = cmdPrefix.isNotEmpty() && (
                firstLine == cmdPrefix ||
                    firstLine.endsWith(" $cmdPrefix") ||
                    firstLine.endsWith("# $cmdPrefix") ||
                    firstLine.endsWith("$ $cmdPrefix") ||
                    firstLine.endsWith("> $cmdPrefix") ||
                    (cmdPrefix.length >= 6 && firstLine.contains(cmdPrefix))
                )
            if (looksEchoed) {
                logical.removeAt(0)
            }
            // Strip trailing idle shell prompt line (e.g. "root@Hush:/#")
            if (logical.isNotEmpty() && looksLikeIdlePrompt(logical.last())) {
                logical.removeAt(logical.lastIndex)
            }
            while (logical.isNotEmpty() && logical.last().isBlank()) {
                logical.removeAt(logical.lastIndex)
            }
            val cleaned = logical.joinToString("\n").trimEnd()
            val finalOutput = cleaned.ifBlank {
                joinLogicalLines(slice).dropLastWhile { it.isBlank() }.joinToString("\n").trimEnd()
            }
            if (finalOutput.isNotBlank()) {
                results.add(
                    TerminalCommandOutput(
                        id = marker.id,
                        command = marker.command,
                        output = finalOutput,
                        lineCount = finalOutput.count { it == '\n' } + 1,
                    ),
                )
            }
        }
        return results.asReversed()
    }

    fun lastCommandOutput(): TerminalCommandOutput? = commandOutputs().firstOrNull()

    private fun collectPrimaryLines(): List<ScreenLine> {
        var lastVisibleRow = cursorRow.coerceIn(0, primaryScreen.lastIndex)
        for (i in primaryScreen.lastIndex downTo lastVisibleRow + 1) {
            if (primaryScreen[i].cells.any { it.ch != ' ' || it.bg != null || it.inverse }) {
                lastVisibleRow = i
                break
            }
        }
        val out = ArrayList<ScreenLine>(scrollback.size + lastVisibleRow + 1)
        out.addAll(scrollback)
        for (i in 0..lastVisibleRow) {
            out.add(primaryScreen[i])
        }
        return out
    }

    private fun allLogicalLines(): List<String> {
        val raw = if (isAlternateScreen) altScreen else collectPrimaryLines()
        return joinLogicalLines(raw)
    }

    private fun joinLogicalLines(lines: List<ScreenLine>): List<String> {
        if (lines.isEmpty()) return emptyList()
        val out = ArrayList<String>(lines.size)
        val current = StringBuilder()
        for (i in lines.indices) {
            val line = lines[i]
            if (i == 0) {
                current.append(line.rawText())
            } else if (line.wrappedFromPrev) {
                current.append(line.rawText())
            } else {
                out.add(current.toString().trimEnd())
                current.clear()
                current.append(line.rawText())
            }
        }
        out.add(current.toString().trimEnd())
        return out
    }

    private fun looksLikeIdlePrompt(line: String): Boolean {
        val t = line.trim()
        if (t.isEmpty() || t.length > 96) return false
        return IDLE_PROMPT_REGEX.matches(t)
    }

    private fun writeChar(ch: Char) {
        if (pendingWrap) {
            pendingWrap = false
            cursorCol = 0
            lineFeed()
            activeScreen[cursorRow].wrappedFromPrev = true
        }
        val line = activeScreen[cursorRow]
        val cells = line.cells
        while (cells.size < cursorCol) {
            cells.add(Cell())
        }
        val cell = Cell(
            ch = ch,
            fg = currentFg,
            bg = currentBg,
            bold = currentBold,
            inverse = currentInverse,
        )
        if (cursorCol < cells.size) {
            cells[cursorCol] = cell
        } else {
            cells.add(cell)
        }
        line.invalidate()
        if (cursorCol >= cols - 1) {
            pendingWrap = true
        } else {
            cursorCol++
        }
    }

    private fun lineFeed() {
        pendingWrap = false
        if (cursorRow == scrollBottom) {
            scrollUpRegion(1)
        } else if (cursorRow < rows - 1) {
            cursorRow++
            activeScreen[cursorRow].wrappedFromPrev = false
        }
    }

    private fun reverseIndex() {
        pendingWrap = false
        if (cursorRow == scrollTop) {
            scrollDownRegion(1)
        } else if (cursorRow > 0) {
            cursorRow--
        }
    }

    private fun scrollUpRegion(count: Int) {
        val screen = activeScreen
        val n = count.coerceIn(1, (scrollBottom - scrollTop + 1).coerceAtLeast(1))
        repeat(n) {
            val removed = screen.removeAt(scrollTop)
            if (!isAlternateScreen && scrollTop == 0 && scrollBottom == rows - 1) {
                pushScrollback(removed)
            }
            screen.add(scrollBottom, ScreenLine(nextLineId++))
        }
        if (scrollTop in screen.indices) {
            screen[scrollTop].wrappedFromPrev = false
        }
    }

    private fun scrollDownRegion(count: Int) {
        val screen = activeScreen
        val n = count.coerceIn(1, (scrollBottom - scrollTop + 1).coerceAtLeast(1))
        repeat(n) {
            screen.removeAt(scrollBottom)
            screen.add(scrollTop, ScreenLine(nextLineId++))
        }
        val firstShifted = (scrollTop + n).coerceAtMost(scrollBottom)
        if (firstShifted in screen.indices) {
            screen[firstShifted].wrappedFromPrev = false
        }
    }

    private fun pushScrollback(line: ScreenLine) {
        scrollback.add(line)
        if (scrollback.size > maxScrollback) {
            val overflow = scrollback.size - maxScrollback
            scrollback.subList(0, overflow).clear()
        }
    }

    private fun enterAlternateScreen(clearAlt: Boolean) {
        if (!isAlternateScreen) {
            savedPrimaryRow = cursorRow
            savedPrimaryCol = cursorCol
            isAlternateScreen = true
        }
        if (clearAlt) {
            for (line in altScreen) line.clear()
        }
        cursorRow = 0
        cursorCol = 0
        pendingWrap = false
        scrollTop = 0
        scrollBottom = rows - 1
    }

    private fun exitAlternateScreen() {
        if (isAlternateScreen) {
            isAlternateScreen = false
            cursorRow = savedPrimaryRow.coerceIn(0, rows - 1)
            cursorCol = savedPrimaryCol.coerceIn(0, cols - 1)
            pendingWrap = false
            scrollTop = 0
            scrollBottom = rows - 1
        }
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
                    seq.length > 48
                }
            }
            ']' -> {
                val endsWithBel = seq[seq.lastIndex] == '\u0007'
                val endsWithSt = seq.length >= 3 && seq[seq.lastIndex - 1] == '\u001b' && seq[seq.lastIndex] == '\\'
                endsWithBel || endsWithSt || seq.length > 1024
            }
            'P', '_', '^', 'X' -> {
                // DCS / APC / PM / SOS string terminated by ST (ESC \)
                val endsWithSt = seq.length >= 3 && seq[seq.lastIndex - 1] == '\u001b' && seq[seq.lastIndex] == '\\'
                endsWithSt || seq.length > 1024
            }
            '(', ')', '*', '+' -> seq.length >= 2
            '7' -> {
                savedRow = cursorRow
                savedCol = cursorCol
                true
            }
            '8' -> {
                cursorRow = savedRow.coerceIn(0, rows - 1)
                cursorCol = savedCol.coerceIn(0, cols - 1)
                pendingWrap = false
                true
            }
            'M' -> {
                reverseIndex()
                true
            }
            'D' -> {
                lineFeed()
                true
            }
            'E' -> {
                cursorCol = 0
                lineFeed()
                true
            }
            'c' -> {
                // Full reset (RIS)
                isAlternateScreen = false
                clear()
                currentFg = null
                currentBg = null
                currentBold = false
                currentInverse = false
                true
            }
            else -> true
        }
    }

    private fun applyCsi(rawParams: String, cmd: Char) {
        if (rawParams.startsWith("?")) {
            applyPrivateMode(rawParams.substring(1), cmd)
            return
        }
        // Ignore extended CSI prefixes (>, <, =, !) and intermediate bytes (e.g. modifyOtherKeys / Kitty keyboard)
        if (rawParams.any { it !in '0'..'9' && it != ';' }) {
            return
        }
        val parts = if (rawParams.isEmpty()) emptyList() else rawParams.split(';')
        fun param(index: Int, default: Int): Int =
            parts.getOrNull(index)?.toIntOrNull()?.takeIf { it > 0 }?.coerceAtMost(10_000) ?: default

        when (cmd) {
            'm' -> applySgr(parts)
            'H', 'f' -> {
                val r = (param(0, 1) - 1).coerceIn(0, rows - 1)
                val c = (param(1, 1) - 1).coerceIn(0, cols - 1)
                cursorRow = r
                cursorCol = c
                pendingWrap = false
            }
            'A' -> {
                val minRow = if (cursorRow >= scrollTop) scrollTop else 0
                cursorRow = (cursorRow - param(0, 1)).coerceAtLeast(minRow)
                pendingWrap = false
            }
            'B' -> {
                val maxRow = if (cursorRow <= scrollBottom) scrollBottom else rows - 1
                cursorRow = (cursorRow + param(0, 1)).coerceAtMost(maxRow)
                pendingWrap = false
            }
            'C' -> {
                cursorCol = (cursorCol + param(0, 1)).coerceAtMost(cols - 1)
                pendingWrap = false
            }
            'D' -> {
                cursorCol = (cursorCol - param(0, 1)).coerceAtLeast(0)
                pendingWrap = false
            }
            'E' -> {
                val maxRow = if (cursorRow <= scrollBottom) scrollBottom else rows - 1
                cursorRow = (cursorRow + param(0, 1)).coerceAtMost(maxRow)
                cursorCol = 0
                pendingWrap = false
            }
            'F' -> {
                val minRow = if (cursorRow >= scrollTop) scrollTop else 0
                cursorRow = (cursorRow - param(0, 1)).coerceAtLeast(minRow)
                cursorCol = 0
                pendingWrap = false
            }
            'G', '`' -> {
                cursorCol = (param(0, 1) - 1).coerceIn(0, cols - 1)
                pendingWrap = false
            }
            'd' -> {
                cursorRow = (param(0, 1) - 1).coerceIn(0, rows - 1)
                pendingWrap = false
            }
            'J' -> {
                val mode = parts.firstOrNull()?.toIntOrNull() ?: 0
                eraseInDisplay(mode)
            }
            'K' -> {
                val mode = parts.firstOrNull()?.toIntOrNull() ?: 0
                eraseInLine(mode)
            }
            'L' -> {
                if (cursorRow in scrollTop..scrollBottom) {
                    val screen = activeScreen
                    val n = param(0, 1).coerceAtMost(scrollBottom - cursorRow + 1)
                    repeat(n) {
                        screen.removeAt(scrollBottom)
                        screen.add(cursorRow, ScreenLine(nextLineId++))
                    }
                    val afterInserted = cursorRow + n
                    if (afterInserted <= scrollBottom && afterInserted in screen.indices) {
                        screen[afterInserted].wrappedFromPrev = false
                    }
                    cursorCol = 0
                    pendingWrap = false
                }
            }
            'M' -> {
                if (cursorRow in scrollTop..scrollBottom) {
                    val screen = activeScreen
                    val n = param(0, 1).coerceAtMost(scrollBottom - cursorRow + 1)
                    repeat(n) {
                        screen.removeAt(cursorRow)
                        screen.add(scrollBottom, ScreenLine(nextLineId++))
                    }
                    if (cursorRow in screen.indices) {
                        screen[cursorRow].wrappedFromPrev = false
                    }
                    cursorCol = 0
                    pendingWrap = false
                }
            }
            'P' -> {
                val line = activeScreen[cursorRow]
                val n = param(0, 1)
                if (cursorCol < line.cells.size) {
                    val end = (cursorCol + n).coerceAtMost(line.cells.size)
                    line.cells.subList(cursorCol, end).clear()
                    line.invalidate()
                }
            }
            '@' -> {
                val line = activeScreen[cursorRow]
                val n = param(0, 1).coerceAtMost(cols - cursorCol)
                while (line.cells.size < cursorCol) line.cells.add(Cell())
                repeat(n) {
                    if (cursorCol <= line.cells.size) {
                        line.cells.add(cursorCol, Cell())
                    }
                }
                if (line.cells.size > cols) {
                    line.cells.subList(cols, line.cells.size).clear()
                }
                line.invalidate()
            }
            'X' -> {
                val line = activeScreen[cursorRow]
                val n = param(0, 1)
                val end = (cursorCol + n).coerceAtMost(cols)
                while (line.cells.size < end) line.cells.add(Cell())
                for (i in cursorCol until end) {
                    line.cells[i] = Cell(bg = currentBg)
                }
                line.invalidate()
            }
            'S' -> scrollUpRegion(param(0, 1))
            'T' -> scrollDownRegion(param(0, 1))
            'r' -> {
                val top = (param(0, 1) - 1).coerceIn(0, rows - 1)
                val bottom = (param(1, rows) - 1).coerceIn(0, rows - 1)
                if (top < bottom) {
                    scrollTop = top
                    scrollBottom = bottom
                } else {
                    scrollTop = 0
                    scrollBottom = rows - 1
                }
                cursorRow = 0
                cursorCol = 0
                pendingWrap = false
            }
            's' -> {
                savedRow = cursorRow
                savedCol = cursorCol
            }
            'u' -> {
                cursorRow = savedRow.coerceIn(0, rows - 1)
                cursorCol = savedCol.coerceIn(0, cols - 1)
                pendingWrap = false
            }
        }
    }

    private fun applyPrivateMode(rawParams: String, cmd: Char) {
        if (cmd != 'h' && cmd != 'l') return
        val enable = cmd == 'h'
        val modes = rawParams.split(';').mapNotNull { it.toIntOrNull() }
        for (mode in modes) {
            when (mode) {
                1049 -> if (enable) enterAlternateScreen(clearAlt = true) else exitAlternateScreen()
                1047, 47 -> if (enable) enterAlternateScreen(clearAlt = enable) else exitAlternateScreen()
            }
        }
    }

    private fun eraseInDisplay(mode: Int) {
        val screen = activeScreen
        when (mode) {
            0 -> {
                eraseInLine(0)
                for (r in (cursorRow + 1) until rows) {
                    screen[r].clear()
                }
            }
            1 -> {
                for (r in 0 until cursorRow) {
                    screen[r].clear()
                }
                eraseInLine(1)
            }
            2 -> {
                if (!isAlternateScreen) {
                    // Preserve existing non-blank primary content into scrollback and assign fresh
                    // monotonic line IDs so commandMarkers remain strictly ordered after `clear`.
                    val lastNonBlank = screen.indexOfLast { line ->
                        line.cells.any { it.ch != ' ' || it.bg != null || it.inverse }
                    }
                    for (r in 0..lastNonBlank) {
                        pushScrollback(screen[r])
                    }
                    for (r in 0 until rows) {
                        screen[r] = ScreenLine(nextLineId++)
                    }
                } else {
                    for (r in 0 until rows) {
                        screen[r].clear()
                    }
                }
            }
            3 -> {
                if (!isAlternateScreen) {
                    scrollback.clear()
                    commandMarkers.clear()
                    for (r in 0 until rows) {
                        screen[r] = ScreenLine(nextLineId++)
                    }
                } else {
                    for (r in 0 until rows) {
                        screen[r].clear()
                    }
                }
            }
        }
    }

    private fun eraseInLine(mode: Int) {
        val line = activeScreen[cursorRow]
        val cells = line.cells
        when (mode) {
            0 -> {
                if (cursorCol == 0) {
                    line.wrappedFromPrev = false
                }
                if (cursorCol < cells.size) {
                    cells.subList(cursorCol, cells.size).clear()
                    line.invalidate()
                }
            }
            1 -> {
                line.wrappedFromPrev = false
                val end = (cursorCol + 1).coerceAtMost(cells.size)
                for (i in 0 until end) {
                    cells[i] = Cell(bg = currentBg)
                }
                line.invalidate()
            }
            2 -> {
                line.clear()
            }
        }
    }

    private fun applySgr(parts: List<String>) {
        val codes = if (parts.isEmpty()) listOf(0) else parts.map { it.toIntOrNull() ?: 0 }
        var idx = 0
        while (idx < codes.size) {
            when (val code = codes[idx]) {
                0 -> {
                    currentFg = null
                    currentBg = null
                    currentBold = false
                    currentInverse = false
                }
                1 -> currentBold = true
                22 -> currentBold = false
                7 -> currentInverse = true
                27 -> currentInverse = false
                39 -> currentFg = null
                49 -> currentBg = null
                in 30..37 -> currentFg = ansiBasicColor(code - 30, bright = false)
                in 90..97 -> currentFg = ansiBasicColor(code - 90, bright = true)
                in 40..47 -> currentBg = ansiBasicColor(code - 40, bright = false)
                in 100..107 -> currentBg = ansiBasicColor(code - 100, bright = true)
                38, 48 -> {
                    val isFg = code == 38
                    val mode = codes.getOrNull(idx + 1)
                    when (mode) {
                        5 -> {
                            val colorIdx = codes.getOrNull(idx + 2)
                            if (colorIdx != null) {
                                val resolved = ansi256Color(colorIdx)
                                if (isFg) currentFg = resolved else currentBg = resolved
                            }
                            idx += 2
                        }
                        2 -> {
                            val r = codes.getOrNull(idx + 2)?.coerceIn(0, 255)
                            val g = codes.getOrNull(idx + 3)?.coerceIn(0, 255)
                            val b = codes.getOrNull(idx + 4)?.coerceIn(0, 255)
                            if (r != null && g != null && b != null) {
                                val resolved = Color(r, g, b)
                                if (isFg) currentFg = resolved else currentBg = resolved
                            }
                            idx += 4
                        }
                    }
                }
            }
            idx++
        }
    }

    private fun ansiBasicColor(index: Int, bright: Boolean): Color = if (!bright) {
        when (index) {
            0 -> Color(0xFF64748B)
            1 -> Color(0xFFF87171)
            2 -> Color(0xFF4ADE80)
            3 -> Color(0xFFFACC15)
            4 -> Color(0xFF60A5FA)
            5 -> Color(0xFFC084FC)
            6 -> Color(0xFF22D3EE)
            else -> Color(0xFFE5EDF9)
        }
    } else {
        when (index) {
            0 -> Color(0xFF94A3B8)
            1 -> Color(0xFFFCA5A5)
            2 -> Color(0xFF86EFAC)
            3 -> Color(0xFFFDE047)
            4 -> Color(0xFF93C5FD)
            5 -> Color(0xFFD8B4FE)
            6 -> Color(0xFF67E8F9)
            else -> Color.White
        }
    }

    private fun ansi256Color(code: Int): Color {
        val c = code.coerceIn(0, 255)
        return when {
            c < 8 -> ansiBasicColor(c, bright = false)
            c < 16 -> ansiBasicColor(c - 8, bright = true)
            c < 232 -> {
                val n = c - 16
                val r = (n / 36) * 51
                val g = ((n / 6) % 6) * 51
                val b = (n % 6) * 51
                Color(r, g, b)
            }
            else -> {
                val gray = 8 + (c - 232) * 10
                Color(gray, gray, gray)
            }
        }
    }

    private companion object {
        const val MAX_COMMAND_MARKERS = 30
        val IDLE_PROMPT_REGEX = Regex("""^(?:[\w.-]+@[\w.-]+:[^#$%>]*|[~/][^#$%>]*|\[\S+\]|(?:sh|bash|ash|zsh)-\d+(?:\.\d+)*)\s*[#$%>]\s*$""")
    }
}
