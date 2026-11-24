package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.tetraploid.lumimultiplatform.ui.design.LumiEditorMetrics
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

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
    fun 缩进宽度设置真的改变Tab步进() {
        // 设置页把 tabSize 传给 LumiEditorMetrics；这里守住「传进去确实生效」。
        val two = LumiEditorMetrics(tabSize = 2, indentSize = 2)
        val eight = LumiEditorMetrics(tabSize = 8, indentSize = 8)

        // 光标在第 3 列（0 基 3）时，推进量随制表宽度而变。
        val atThree = TextFieldValue("abc", selection = TextRange(3))
        assertEquals("abc ", atThree.insertTab(two).text)
        assertEquals("abc ", atThree.insertTab(metrics).text)
        assertEquals("abc     ", atThree.insertTab(eight).text)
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

    @Test
    fun backspaceAtFullIndentRemovesWholeLevel() {
        // 光标停在四个空格之后：一次退格应退回行首。
        val value = TextFieldValue("    a", selection = TextRange(4))
        val result = assertNotNull(value.deleteIndent(metrics))
        assertEquals("a", result.text)
        assertEquals(0, result.selection.end)
    }

    @Test
    fun backspaceStepsBackToThePreviousTabStopNotAFixedWidth() {
        // Tab 缩进到 4 列后又手动敲了 2 个空格（共 6 列）：退格应退回 4 列，
        // 而不是固定删掉一层 4 个。这是「按列对齐」与「固定宽度」的分界。
        val value = TextFieldValue("      a", selection = TextRange(6))
        val result = assertNotNull(value.deleteIndent(metrics))
        assertEquals("    a", result.text)
        assertEquals(4, result.selection.end)

        // 再从 4 列退回行首。
        val back = assertNotNull(result.deleteIndent(metrics))
        assertEquals("a", back.text)
        assertEquals(0, back.selection.end)
    }

    @Test
    fun backspaceBelowOneTabStopGoesToLineStart() {
        // 只有两个空格、不足一个制表位：退回行首（列 0），不留半层。
        val value = TextFieldValue("  a", selection = TextRange(2))
        val result = assertNotNull(value.deleteIndent(metrics))
        assertEquals("a", result.text)
        assertEquals(0, result.selection.end)
    }

    @Test
    fun backspaceRemovesOneTabCharacter() {
        val value = TextFieldValue("\ta", selection = TextRange(1))
        val result = assertNotNull(value.deleteIndent(metrics))
        assertEquals("a", result.text)
        assertEquals(0, result.selection.end)
    }

    @Test
    fun backspaceInTextIsNotAnIndentDeletion() {
        // 光标前不是纯空白：交回普通退格。
        val value = TextFieldValue("    ab", selection = TextRange(6))
        assertNull(value.deleteIndent(metrics))
    }

    @Test
    fun backspaceRightAfterNewlineIsNotAnIndentDeletion() {
        val value = TextFieldValue("a\n", selection = TextRange(2))
        assertNull(value.deleteIndent(metrics))
    }

    @Test
    fun backspaceWithSelectionIsNotAnIndentDeletion() {
        val value = TextFieldValue("    a", selection = TextRange(0, 4))
        assertNull(value.deleteIndent(metrics))
    }

    @Test
    fun tabThenBackspaceReturnsToStart() {
        // Tab 与退格互为逆操作，这是本次修改的核心诉求。
        // 先在一行行首敲 Tab 缩进，再退格应回到行首。
        val start = TextFieldValue("", selection = TextRange(0))
        val indented = start.insertTab(metrics)
        assertEquals("    ", indented.text)
        val back = assertNotNull(indented.deleteIndent(metrics))
        assertEquals("", back.text)
        assertEquals(0, back.selection.end)
    }
}
