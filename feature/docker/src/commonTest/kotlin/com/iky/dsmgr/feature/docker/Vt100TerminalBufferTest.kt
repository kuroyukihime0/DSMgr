package com.iky.dsmgr.feature.docker

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Vt100TerminalBufferTest {

    @Test
    fun topStyleAlternateScreenRefreshesInPlaceAndRestoresPrimary() {
        val buf = Vt100TerminalBuffer(initialRows = 6, initialCols = 40)
        buf.append("root@nas:~# ls\r\nfile1.txt\r\nroot@nas:~# top\r\n")
        assertFalse(buf.isAlternateScreen)

        // Enter alternate screen (like top / htop / vim) and draw frame 1
        buf.append("\u001b[?1049h\u001b[H\u001b[2J")
        buf.append("top - 12:00:01 up 5 days\r\n")
        buf.append("CPU: 12.0% us\r\n")
        buf.append("\u001b[7m  PID USER   COMMAND\u001b[27m\r\n")
        buf.append("  101 root   nginx\r\n")
        assertTrue(buf.isAlternateScreen)
        assertEquals(6, buf.snapshot().size)
        assertEquals("CPU: 12.0% us", buf.snapshot()[1].text.text)

        // Frame 2 refreshes in-place with CSI H + CSI K instead of appending new lines
        buf.append("\u001b[1;1Htop - 12:00:03 up 5 days\u001b[K")
        buf.append("\u001b[2;1HCPU: 25.5% us\u001b[K")
        buf.append("\u001b[4;1H  202 root   dockerd\u001b[K")
        val frame2 = buf.snapshot()
        assertEquals(6, frame2.size)
        assertEquals("top - 12:00:03 up 5 days", frame2[0].text.text)
        assertEquals("CPU: 25.5% us", frame2[1].text.text)
        assertEquals("  202 root   dockerd", frame2[3].text.text)

        // Exit alternate screen restores primary screen history
        buf.append("\u001b[?1049l")
        assertFalse(buf.isAlternateScreen)
        val restored = buf.recentPlainText()
        assertTrue(restored.contains("file1.txt"))
        assertTrue(restored.contains("root@nas:~# top"))
    }

    @Test
    fun supportsScrollRegionAndRecentPlainTextTruncation() {
        val buf = Vt100TerminalBuffer(initialRows = 6, initialCols = 30)
        buf.append("\u001b[1;1HHEADER\r\n")
        // Lock row 1 as fixed header, scroll rows 2..6
        buf.append("\u001b[2;6r")
        buf.append("\u001b[2;1Hline1\r\nline2\r\nline3\r\nline4\r\nline5\r\nline6")
        val snap = buf.snapshot()
        assertEquals("HEADER", snap[0].text.text)
        assertEquals("line2", snap[1].text.text)
        assertEquals("line6", snap[5].text.text)

        val recent = buf.recentPlainText(maxLines = 3, maxChars = 100)
        assertEquals("line4\nline5\nline6", recent)
    }

    @Test
    fun ignoresExtendedCsiPrefixesAndShiftsCursorOnResize() {
        val buf = Vt100TerminalBuffer(initialRows = 8, initialCols = 40)
        // Extended CSI >4;2m (xterm modifyOtherKeys) must NOT reset SGR bold/color
        buf.append("\u001b[1;31mRED\u001b[>4;2mSTILL_RED\r\n")
        assertEquals("REDSTILL_RED", buf.snapshot()[0].text.text)
        assertEquals(1, buf.snapshot()[0].text.spanStyles.size)

        // Fill 8 lines so shrinking to 6 pushes 2 lines into scrollback and keeps cursor aligned
        buf.append("L2\r\nL3\r\nL4\r\nL5\r\nL6\r\nL7\r\nL8")
        buf.resize(6, 40)
        buf.append("_TAIL")
        assertTrue(buf.recentPlainText().endsWith("L8_TAIL"))
    }

    @Test
    fun handlesHugeCsiParametersWithoutOverflowAndAbsorbsDcs() {
        val buf = Vt100TerminalBuffer(initialRows = 6, initialCols = 20)
        buf.append("hello\r\nworld")
        // Huge CSI values (Int.MAX_VALUE) must not overflow cursor coordinates or slice ranges
        buf.append("\u001b[2147483647B\u001b[2147483647C\u001b[2147483647E")
        buf.append("\u001b[1;2H\u001b[2147483647P\u001b[2147483647X")
        buf.append("OK")
        // DCS sequence (e.g. vim XTGETTCAP) should be absorbed until ST (ESC \)
        buf.append("\u001bP+q544e\u001b\\DONE")
        val text = buf.recentPlainText()
        assertTrue(text.contains("OKDONE"))
        assertFalse(text.contains("544e"))
    }

    @Test
    fun capturesMultiScreenSingleCommandOutputAndRejoinsSoftWrappedLines() {
        val buf = Vt100TerminalBuffer(initialRows = 8, initialCols = 30)
        buf.append("root@Hush:/# ")
        buf.recordCommandSent("seq 1 40")
        buf.append("seq 1 40\r\n")
        for (i in 1..40) {
            buf.append("row_$i\r\n")
        }
        buf.append("root@Hush:/# ")

        val firstCmd = buf.lastCommandOutput()!!
        assertEquals("seq 1 40", firstCmd.command)
        assertEquals(40, firstCmd.lineCount)
        assertTrue(firstCmd.output.startsWith("row_1\n"))
        assertTrue(firstCmd.output.endsWith("\nrow_40"))
        assertFalse(firstCmd.output.contains("root@Hush:/#"))

        // Second command prints a 72-char JSON line that soft-wraps across 3 terminal rows (cols=30)
        val longJson = """{"repository":"ghcr.io/iky002/ambra","tags":["latest"],"upgradable":false}"""
        buf.recordCommandSent("cat image.json")
        buf.append("cat image.json\r\n")
        buf.append("$longJson\r\n")
        buf.append("root@Hush:/# ")

        val secondCmd = buf.lastCommandOutput()!!
        assertEquals("cat image.json", secondCmd.command)
        assertEquals(longJson, secondCmd.output)
        assertEquals(1, secondCmd.lineCount)
        assertEquals(2, buf.commandOutputs().size)
    }

    @Test
    fun keepsCommandOutputsOrderedAfterClearAndResetsWrapFlags() {
        val buf = Vt100TerminalBuffer(initialRows = 6, initialCols = 20)
        buf.append("root@Hush:/# ")
        buf.recordCommandSent("echo first")
        buf.append("echo first\r\nfirst_out\r\n")
        // Execute `clear` (CSI H + CSI 2J)
        buf.append("\u001b[H\u001b[2J")
        buf.append("root@Hush:/# ")
        buf.recordCommandSent("echo second")
        buf.append("echo second\r\nsecond_out\r\nroot@Hush:/# ")

        val outputs = buf.commandOutputs()
        assertEquals(2, outputs.size)
        assertEquals("echo second", outputs[0].command)
        assertEquals("second_out", outputs[0].output)
        assertEquals("echo first", outputs[1].command)
        assertEquals("first_out", outputs[1].output)

        // Verify eraseInLine(0) at col 0 resets wrappedFromPrev so rewritten line stays separate
        val wrapBuf = Vt100TerminalBuffer(initialRows = 6, initialCols = 20)
        wrapBuf.append("12345678901234567890abc") // soft-wraps row 0 (20 cols) -> row 1
        wrapBuf.append("\r\u001b[KNEWLINE") // erase row 1 from col 0 and rewrite
        assertEquals("12345678901234567890\nNEWLINE", wrapBuf.allPlainText())
    }
}
