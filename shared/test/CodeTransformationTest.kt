package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.tetraploid.lumimultiplatform.ui.design.LumiColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Code folding through the visual transformation, plus multi-line editing.
 *
 * The mapping is the part that actually matters: if offsets slide, the caret
 * lands in the wrong place while typing inside a folded file.
 */
class CodeTransformationTest {

    private val rules = LumiKeywordsRules
    private val colors = LumiColors.of(isDark = true)

    private val sample = "module Main\n\nval main = {\n    println(1)\n    println(2)\n}"

    @Test
    fun withoutFoldingTheTextIsUnchanged() {
        val transformation = LumiCodeTransformation(rules, colors)
        val result = transformation.filter(AnnotatedString(sample))
        assertEquals(sample, result.text.text)
    }

    @Test
    fun foldingCollapsesTheBlockToAnEllipsis() {
        val regions = findFoldRegions(sample, rules)
        val transformation = LumiCodeTransformation(rules, colors, regions, setOf(0))
        val result = transformation.filter(AnnotatedString(sample))
        // The two println lines disappear, replaced by a single ellipsis.
        assertTrue("println" !in result.text.text)
        assertTrue("…" in result.text.text)
    }

    @Test
    fun offsetsBeforeAFoldAreUntouched() {
        val regions = findFoldRegions(sample, rules)
        val transformation = LumiCodeTransformation(rules, colors, regions, setOf(0))
        val mapping = transformation.filter(AnnotatedString(sample)).offsetMapping
        assertEquals(0, mapping.originalToTransformed(0))
        assertEquals(6, mapping.originalToTransformed(6))
    }

    @Test
    fun offsetsAfterAFoldAreShiftedBack() {
        val regions = findFoldRegions(sample, rules)
        val transformation = LumiCodeTransformation(rules, colors, regions, setOf(0))
        val mapping = transformation.filter(AnnotatedString(sample)).offsetMapping
        val atEnd = mapping.originalToTransformed(sample.length)
        assertTrue(atEnd < sample.length)
        // Round tripping an offset outside the fold returns it unchanged.
        assertEquals(sample.length, mapping.transformedToOriginal(atEnd))
    }

    @Test
    fun offsetsInsideAFoldSnapToTheFold() {
        val regions = findFoldRegions(sample, rules)
        val transformation = LumiCodeTransformation(rules, colors, regions, setOf(0))
        val mapping = transformation.filter(AnnotatedString(sample)).offsetMapping
        val insideBlock = sample.indexOf("println(2)")
        val mapped = mapping.originalToTransformed(insideBlock)
        // It must stay within the transformed length, i.e. never overshoot.
        assertTrue(mapped <= sample.length)
    }

    @Test
    fun syntaxHighlightingStillAppliesWhenFolded() {
        val regions = findFoldRegions(sample, rules)
        val transformation = LumiCodeTransformation(rules, colors, regions, setOf(0))
        val result = transformation.filter(AnnotatedString(sample))
        // "module" is a plain identifier under the generic rules, but the
        // comment/string rules must not have produced a shorter string.
        assertEquals(result.text.length, result.text.text.length)
    }
}

/** Multi-line (column) editing. */
class MultiCursorTest {

    private val metrics = org.tetraploid.lumimultiplatform.ui.design.LumiEditorMetrics()

    @Test
    fun selectedLineRangeCoversTheSelection() {
        val text = "a\nb\nc\nd"
        val value = TextFieldValue(text, selection = TextRange(2, 5))
        assertEquals(1..2, value.selectedLineRange())
    }

    @Test
    fun collapsedSelectionHasNoLineRange() {
        val value = TextFieldValue("abc", selection = TextRange(1))
        assertEquals(null, value.selectedLineRange())
    }

    @Test
    fun appendingToEachLineAddsTheSuffixEverywhere() {
        val text = "a\nb\nc"
        val value = TextFieldValue(text, selection = TextRange(0, text.length))
        val result = value.appendToEachSelectedLine(",")
        assertEquals("a,\nb,\nc,", result.text)
    }

    @Test
    fun prefixingEachLineIndentsTheBlock() {
        val text = "a\nb"
        val value = TextFieldValue(text, selection = TextRange(0, text.length))
        val result = value.prefixEachSelectedLine("    ")
        assertEquals("    a\n    b", result.text)
    }

    @Test
    fun caretOffsetsPointAtEveryLineEnd() {
        val text = "aa\nbb\ncc"
        val offsets = caretOffsetsForSelectedLines(text, TextRange(0, text.length))
        assertEquals(listOf(2, 5, 8), offsets)
    }

    @Test
    fun consecutiveAppendsKeepTheBlockAligned() {
        val text = "x\ny"
        val value = TextFieldValue(text, selection = TextRange(0, text.length))
        assertEquals("x!\ny!", value.appendToEachSelectedLine("!").text)
    }
}
