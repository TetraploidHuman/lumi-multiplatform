package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.tetraploid.lumimultiplatform.ui.design.LumiEditorMetrics
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Indentation behaviour, matching IntelliJ IDEA's defaults (4-space indent,
 * 4-column tab stops, 8-space continuation indent).
 *
 * These are pure functions on TextFieldValue, so they need no Compose runtime.
 */
class IndentationTest {

    private val metrics = LumiEditorMetrics()

    @Test
    fun tabAdvancesToTheNextStop() {
        val value = TextFieldValue("ab", selection = TextRange(2))
        val result = value.insertTab(metrics)
        // Column 2 -> stop 4, so two spaces.
        assertEquals("ab  ", result.text)
        assertEquals(4, result.selection.end)
    }

    @Test
    fun tabOnAStopIndentsAFullLevel() {
        val value = TextFieldValue("abcd", selection = TextRange(4))
        val result = value.insertTab(metrics)
        assertEquals("abcd    ", result.text)
        assertEquals(4, metrics.spacesToNextTabStop(4))
    }

    @Test
    fun tabReplacesSelection() {
        val value = TextFieldValue("abcdef", selection = TextRange(1, 5))
        val result = value.insertTab(metrics)
        // Caret was at column 1, so three spaces fill to the next stop at 4.
        assertEquals("a   f", result.text)
    }

    @Test
    fun unindentRemovesOneLevelFromEverySelectedLine() {
        val text = "    a\n    b\n    c"
        val value = TextFieldValue(text, selection = TextRange(0, text.length))
        val result = value.unindent(metrics)
        assertEquals("a\nb\nc", result.text)
    }

    @Test
    fun unindentOnlyTouchesLinesTouchedBySelection() {
        val text = "keep\n    remove\nkeep"
        val start = text.indexOf("    remove")
        val value = TextFieldValue(text, selection = TextRange(start + 4))
        val result = value.unindent(metrics)
        assertEquals("keep\nremove\nkeep", result.text)
    }

    @Test
    fun unindentStopsAtLineStart() {
        val text = "  a"
        val value = TextFieldValue(text, selection = TextRange(2))
        val result = value.unindent(metrics)
        // Only two spaces existed, so both go and the caret lands at column 0.
        assertEquals("a", result.text)
        assertEquals(0, result.selection.end)
    }

    @Test
    fun newlineKeepsCurrentIndentation() {
        val text = "    val a = 1"
        val value = TextFieldValue(text, selection = TextRange(text.length))
        val result = value.newlineWithIndent(metrics)
        assertEquals("    val a = 1\n    ", result.text)
        assertEquals(result.text.length, result.selection.end)
    }

    @Test
    fun newlineAfterOpenBraceAddsContinuationIndent() {
        val text = "    val main = {"
        val value = TextFieldValue(text, selection = TextRange(text.length))
        val result = value.newlineWithIndent(metrics)
        // 4 spaces of line indent plus the 8-space continuation indent.
        assertEquals("    val main = {\n            ", result.text)
    }

    @Test
    fun newlineLeavesSelectionUntouched() {
        val text = "abc"
        val value = TextFieldValue(text, selection = TextRange(0, 3))
        val result = value.newlineWithIndent(metrics)
        assertEquals(value, result)
    }
}
