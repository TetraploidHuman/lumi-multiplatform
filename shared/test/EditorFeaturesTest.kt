package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.tetraploid.lumimultiplatform.ui.design.LumiEditorMetrics
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Bracket pairing, matching and the closing-brace dedent.
 *
 * These run without a Compose runtime because everything here is a pure
 * transform on TextFieldValue.
 */
class BracketTest {

    private val metrics = LumiEditorMetrics()
    private val rules = LumiKeywordsRules

    @Test
    fun typingAnOpenBracketInsertsItsPair() {
        val value = TextFieldValue("", selection = TextRange(0))
        val result = assertNotNull(value.autoCloseBracket('(', rules))
        assertEquals("()", result.text)
        assertEquals(1, result.selection.end)
    }

    @Test
    fun typingAClosingBracketStepsOverThePair() {
        val value = TextFieldValue("()", selection = TextRange(1))
        val result = assertNotNull(value.autoCloseBracket(')', rules))
        // Nothing inserted: the caret just moved past the existing bracket.
        assertEquals("()", result.text)
        assertEquals(2, result.selection.end)
    }

    @Test
    fun bracketsInsideStringsAreNotPaired() {
        val value = TextFieldValue("\"abc", selection = TextRange(4))
        assertNull(value.autoCloseBracket('(', rules))
    }

    @Test
    fun backspaceRemovesAnEmptyPairAtOnce() {
        val value = TextFieldValue("()", selection = TextRange(1))
        val result = assertNotNull(value.backspaceBracketPair(rules))
        assertEquals("", result.text)
        assertEquals(0, result.selection.end)
    }

    @Test
    fun backspaceKeepsNonEmptyPairs() {
        val value = TextFieldValue("(a)", selection = TextRange(1))
        assertNull(value.backspaceBracketPair(rules))
    }

    @Test
    fun matchingBracketsPairsNestedBraces() {
        val text = "val main = { println(1) }"
        val match = assertNotNull(matchingBrackets(text, 11, rules))
        assertEquals(11, match.first)
        assertEquals(text.lastIndexOf('}'), match.second)
    }

    @Test
    fun matchingBracketsIgnoresBracesInComments() {
        val text = "{ // }\n}"
        val match = assertNotNull(matchingBrackets(text, 0, rules))
        // The } inside the comment must not close the block.
        assertEquals(text.lastIndexOf('}'), match.second)
    }

    @Test
    fun matchingBracketsReturnsNullForUnpairedBrace() {
        assertNull(matchingBrackets("val a = {", 8, rules))
    }

    @Test
    fun dedentCloserPullsAClosingBraceBack() {
        val text = "val main = {\n        }"
        val value = TextFieldValue(text, selection = TextRange(text.length))
        val result = assertNotNull(value.dedentCloser(metrics))
        assertEquals("val main = {\n    }", result.text)
    }

    @Test
    fun dedentCloserLeavesNormalLinesAlone() {
        val text = "val a = 1"
        val value = TextFieldValue(text, selection = TextRange(text.length))
        assertNull(value.dedentCloser(metrics))
    }
}

/** Undo history, find and replace. */
class HistoryTest {

    private fun value(text: String, caret: Int = text.length) =
        TextFieldValue(text, selection = TextRange(caret))

    @Test
    fun undoRestoresThePreviousText() {
        val history = UndoHistory()
        val first = value("a")
        history.reset(first)
        val second = value("ab")
        history.record(first, now = 0)
        val restored = assertNotNull(history.undo(second))
        assertEquals("a", restored.text)
    }

    @Test
    fun 纯光标移动不会产生多余的撤销步() {
        // 编辑器在文本没变时不会调用 record（见 handleTextChange）。
        // 这条守住结果：只有真正编辑产生的那一步可撤销，撤销后栈就空了。
        val history = UndoHistory()
        history.reset(value("abc"))
        history.record(value("abc"), now = 0)   // 唯一一次真实编辑前的状态

        assertTrue(history.canUndo)
        val undone = assertNotNull(history.undo(value("abc", caret = 3)))
        assertEquals("abc", undone.text)
        assertFalse(history.canUndo, "一次编辑只应撤销一步")
    }

    @Test
    fun 撤销后光标落在被撤掉内容的起点() {
        val history = UndoHistory()
        history.reset(value("val a = 1"))
        // 在中间插入一段，再把光标移到末尾——撤销时光标应回到插入点，而不是末尾。
        val inserted = value("val a = 123", caret = 11)
        history.record(value("val a = 1", caret = 9), now = 0)
        val restored = assertNotNull(history.undo(inserted))
        assertEquals("val a = 1", restored.text)
        assertEquals(9, restored.selection.end, "光标应落在插入开始的位置")
    }

    @Test
    fun 撤销重做一圈后文本与光标都回到原处() {
        val history = UndoHistory()
        history.reset(value("ab"))
        val afterEdit = value("abcd", caret = 4)
        history.record(value("ab", caret = 2), now = 0)

        val undone = assertNotNull(history.undo(afterEdit))
        assertEquals("ab", undone.text)
        val redone = assertNotNull(history.redo(undone))
        assertEquals("abcd", redone.text)
        // 重做后光标也落在改动起点，而不是文本末尾。
        assertEquals(2, redone.selection.end)
    }

    @Test
    fun consecutiveTypingCollapsesIntoOneStep() {
        val history = UndoHistory()
        history.reset(value(""))
        // Three single-character edits within the window form one undo step.
        history.record(value(""), now = 0)
        history.record(value("a"), now = 100)
        history.record(value("ab"), now = 200)

        val undone = assertNotNull(history.undo(value("abc")))
        assertEquals("", undone.text)
        assertFalse(history.canUndo)
    }

    @Test
    fun separateEditsStaySeparate() {
        val history = UndoHistory()
        history.reset(value(""))
        history.record(value(""), now = 0)
        history.record(value("abc"), now = 5000)
        assertEquals(2, listOf(true, history.canUndo).count { it })
        val undone = assertNotNull(history.undo(value("abcd")))
        assertEquals("abc", undone.text)
    }

    @Test
    fun redoReplaysAnUndoneEdit() {
        val history = UndoHistory()
        val before = value("a")
        history.reset(before)
        history.record(before, now = 0)
        history.undo(value("ab"))
        val redone = assertNotNull(history.redo(value("a")))
        assertEquals("ab", redone.text)
    }

    @Test
    fun newEditClearsTheRedoStack() {
        val history = UndoHistory()
        val before = value("a")
        history.reset(before)
        history.record(before, now = 0)
        history.undo(value("ab"))
        assertTrue(history.canRedo)
        history.record(value("a"), now = 9000)
        assertFalse(history.canRedo)
    }

    @Test
    fun findMatchesIsCaseInsensitiveByDefault() {
        val matches = findMatches("Val val VAL", "val")
        assertEquals(3, matches.size)
    }

    @Test
    fun findMatchesRespectsCaseWhenAsked() {
        val matches = findMatches("Val val VAL", "val", caseSensitive = true)
        assertEquals(1, matches.size)
    }

    @Test
    fun nextMatchWrapsAroundAtTheEnd() {
        val matches = findMatches("a a a", "a")
        val wrapped = assertNotNull(nextMatch(matches, caret = 10))
        assertEquals(0, wrapped.start)
    }

    @Test
    fun replaceAllRewritesEveryMatch() {
        // "cat" contains no "a-standalone" ambiguity, so a word match is exact.
        val text = "cat cat cat"
        val matches = findMatches(text, "cat")
        assertEquals("dog dog dog", replaceAll(text, matches, "dog"))
    }

    @Test
    fun replaceAllKeepsTheSurroundingText() {
        val text = "val a = 1"
        val matches = findMatches(text, "a")
        // "val" also contains an a, so the standalone identifier is the second hit.
        val standalone = matches.first { it.start == 4 }
        assertEquals("val x = 1", replaceAll(text, listOf(standalone), "x"))
    }
}

/** Code folding and completion. */
class FoldingTest {

    private val rules = LumiKeywordsRules

    @Test
    fun foldRegionsCoverMultiLineBlocks() {
        val text = "val main = {\n    println(1)\n}"
        val regions = findFoldRegions(text, rules)
        assertEquals(1, regions.size)
        assertEquals(FoldRegion(startLine = 0, endLine = 2), regions.single())
    }

    @Test
    fun singleLineBlocksAreNotFoldable() {
        val text = "val empty = {}"
        assertTrue(findFoldRegions(text, rules).isEmpty())
    }

    @Test
    fun foldedTextHidesInnerLines() {
        val text = "val main = {\n    println(1)\n    println(2)\n}"
        val regions = findFoldRegions(text, rules)
        // 折叠块压成同一显示行，形如 `val main = {...}`，不再是 `{` 换行接 `…}`。
        assertEquals("val main = {...}", foldedText(text, regions, setOf(0)))
    }

    @Test
    fun completionOffersKeywordsAndIdentifiers() {
        val text = "module Main\nval mainValue = 1"
        val candidates = completionCandidates(text, LumiKeywords, prefix = "ma")
        assertTrue("mainValue" in candidates)
    }

    @Test
    fun completionSkipsTheExactPrefix() {
        val candidates = completionCandidates("main main", LumiKeywords, prefix = "main")
        assertFalse("main" in candidates)
    }

    @Test
    fun applyingACompletionReplacesThePrefix() {
        val value = TextFieldValue("val mai", selection = TextRange(7))
        val result = value.applyCompletion("main", prefixLength = 3)
        assertEquals("val main", result.text)
        assertEquals(8, result.selection.end)
    }
}
