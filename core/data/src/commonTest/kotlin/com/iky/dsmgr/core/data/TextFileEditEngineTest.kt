package com.iky.dsmgr.core.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TextFileEditEngineTest {

    @Test
    fun findAndReplaceMatchesSupportsCaseSensitivityAndAll() {
        val text = "Port=8080\nport=8080\nPORT=9090"
        val ciMatches = TextFileEditEngine.findAllMatches(text, "port", ignoreCase = true)
        assertEquals(3, ciMatches.size)
        val csMatches = TextFileEditEngine.findAllMatches(text, "port", ignoreCase = false)
        assertEquals(1, csMatches.size)

        val single = TextFileEditEngine.replaceSingleMatch(text, csMatches.first(), "listen_port")
        assertEquals("Port=8080\nlisten_port=8080\nPORT=9090", single)

        val (allReplaced, count) = TextFileEditEngine.replaceAllMatches(text, "8080", "8443", ignoreCase = false)
        assertEquals(2, count)
        assertEquals("Port=8443\nport=8443\nPORT=9090", allReplaced)
    }

    @Test
    fun sliceLinesSupportsLineRangeLineNumbersAndTruncation() {
        val content = (1..10).joinToString("\n") { "line-$it" }
        val slice = TextFileEditEngine.sliceLines(
            content = content,
            startLine = 3,
            endLine = 5,
            showLineNumbers = true,
        )
        assertEquals(10, slice.totalLines)
        assertEquals(3, slice.startLine)
        assertEquals(5, slice.endLine)
        assertTrue(slice.hasMoreLines)
        assertFalse(slice.truncatedByChars)
        assertEquals("3: line-3\n4: line-4\n5: line-5", slice.text)

        val plainTail = TextFileEditEngine.sliceLines(
            content = content,
            startLine = 9,
            endLine = 20,
            showLineNumbers = false,
        )
        assertEquals(9, plainTail.startLine)
        assertEquals(10, plainTail.endLine)
        assertFalse(plainTail.hasMoreLines)
        assertEquals("line-9\nline-10", plainTail.text)

        val charLimited = TextFileEditEngine.sliceLines(
            content = content,
            startLine = 1,
            endLine = 10,
            showLineNumbers = true,
            maxChars = 24,
        )
        assertTrue(charLimited.truncatedByChars)
        assertTrue(charLimited.hasMoreLines)
        assertTrue(charLimited.text.length <= 24)
    }

    @Test
    fun applyEditsHandlesSequentialMultiEditsAndValidation() {
        val original = "services:\r\n  web:\r\n    image: nginx:1.25\r\n    restart: no\r\n  worker:\r\n    restart: no\r\n"

        // Ambiguous non-unique match must fail unless replaceAll=true
        val ambiguous = TextFileEditEngine.applyEdits(
            original,
            listOf(TextEditOperation(oldText = "restart: no", newText = "restart: always")),
        )
        assertTrue(ambiguous.isFailure)
        assertTrue(ambiguous.exceptionOrNull()?.message.orEmpty().contains("matched 2 locations"))

        // Sequential multi-edit with unique match + replaceAll + deletion (empty newText)
        val ok = TextFileEditEngine.applyEdits(
            original,
            listOf(
                TextEditOperation(oldText = "image: nginx:1.25", newText = "image: nginx:1.27"),
                TextEditOperation(oldText = "restart: no", newText = "restart: unless-stopped", replaceAll = true),
            ),
        )
        assertTrue(ok.isSuccess)
        val outcome = ok.getOrThrow()
        assertEquals(3, outcome.replacementsCount)
        assertTrue(outcome.updatedContent.contains("image: nginx:1.27"))
        assertEquals(2, TextFileEditEngine.findAllMatches(outcome.updatedContent, "restart: unless-stopped", ignoreCase = false).size)
        assertTrue(outcome.unifiedDiff.contains("-    image: nginx:1.25"))
        assertTrue(outcome.unifiedDiff.contains("+    image: nginx:1.27"))

        // Deletion via empty newText is allowed
        val deleted = TextFileEditEngine.applyEdits(
            "a=1\nb=2\nc=3\n",
            listOf(TextEditOperation(oldText = "b=2\n", newText = "")),
        )
        assertTrue(deleted.isSuccess)
        assertEquals("a=1\nc=3\n", deleted.getOrThrow().updatedContent)

        // Error cases: empty edits, empty oldText, no-op, not found, cancelling edits
        assertTrue(TextFileEditEngine.applyEdits("abc", emptyList()).isFailure)
        assertTrue(TextFileEditEngine.applyEdits("abc", listOf(TextEditOperation("", "x"))).isFailure)
        assertTrue(TextFileEditEngine.applyEdits("abc", listOf(TextEditOperation("abc", "abc"))).isFailure)
        assertTrue(TextFileEditEngine.applyEdits("abc", listOf(TextEditOperation("zzz", "x"))).isFailure)
        assertTrue(
            TextFileEditEngine.applyEdits(
                "abc",
                listOf(
                    TextEditOperation("abc", "xyz"),
                    TextEditOperation("xyz", "abc"),
                ),
            ).isFailure,
        )
    }

    @Test
    fun sliceLinesHandlesEmptyAndOversizedSingleLine() {
        val empty = TextFileEditEngine.sliceLines("")
        assertEquals(0, empty.totalLines)
        assertFalse(empty.hasMoreLines)
        assertFalse(empty.singleLineTruncated)

        val hugeSingleLine = "x".repeat(500)
        val sliced = TextFileEditEngine.sliceLines(hugeSingleLine, maxChars = 100)
        assertEquals(1, sliced.totalLines)
        assertEquals(1, sliced.endLine)
        assertTrue(sliced.singleLineTruncated)
        assertFalse(sliced.hasMoreLines)
        assertEquals(100, sliced.text.length)
    }

    @Test
    fun buildCompactUnifiedDiffPreventsIntOverflowOnHugeLineRange() {
        val lines = (1..50_000).map { "row-$it" }
        val oldDoc = lines.joinToString("\n")
        val modified = lines.toMutableList()
        modified[0] = "row-1-changed"
        modified[modified.lastIndex] = "row-50000-changed"
        val newDoc = modified.joinToString("\n")

        val diff = TextFileEditEngine.buildCompactUnifiedDiff(oldDoc, newDoc, maxChars = 500)
        assertTrue(diff.contains("-row-1"))
        assertTrue(diff.contains("... [diff truncated]"))
    }
}
