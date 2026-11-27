package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.AnnotatedString
import org.tetraploid.lumimultiplatform.ui.design.LumiColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 折叠后的显示文本，以及它与行号槽的换算依据。
 *
 * 曾经这里有一对 `visibleSourceLines` / `displayLineOf`，它们自己推算「哪些行被藏了」，
 * 而真正送进文本域的那份文本由 [LumiCodeTransformation] 另一套代码生成——两边差一行，
 * 折叠之后行号整体上移、末尾几个行号挤在同一行。
 *
 * 现在唯一的依据是 [LumiCodeTransformation] 的输出。测试因此直接对它断言：
 * 行号槽看到的行，必须与文本域实际渲染的行完全一致。
 */
class FoldLineMappingTest {

    private val colors = LumiColors.dark()

    /** 5 行文本，第 1..3 行构成一个可折叠块。 */
    private val text = """
        val a = 1
        val b = {
            2
        }
        val c = 3
    """.trimIndent()

    private fun regions() = findFoldRegions(text, LumiKeywordsRules).also {
        assertTrue(it.isNotEmpty(), "示例里应当有可折叠块")
    }

    /** 折叠后真正交给文本域的文本。 */
    private fun display(folded: Set<Int>): String = LumiCodeTransformation(
        rules = LumiKeywordsRules,
        colors = colors,
        foldRegions = regions(),
        folded = folded,
    ).filter(AnnotatedString(text)).text.text

    private fun linesOf(s: String): List<String> = s.split('\n')

    @Test
    fun 不折叠时显示文本与原文完全相同() {
        assertEquals(text, display(emptySet()))
    }

    @Test
    fun 折叠后结束行并进折叠行而不是另起一行() {
        // 折叠块必须压成**同一个显示行**，形如 `val b = {...}`。
        val shown = display(setOf(0))
        val lines = linesOf(shown).filter { it.isNotEmpty() }
        val merged = lines.firstOrNull { it.contains("...") }

        assertTrue(merged != null, "折叠后应出现占位符：\n$shown")
        assertTrue(merged.contains("{") && merged.contains("}"), "折叠行应是完整的一对花括号：$merged")
        assertEquals(1, lines.count { it.contains("...") }, "只应有一行是折叠行：\n$shown")
    }

    @Test
    fun 折叠后的行数等于源码行数减掉被藏的行() {
        val region = regions().single()
        val shown = display(setOf(0))
        // 折叠把 startLine+1 .. endLine 整段收进起始行。
        val hidden = region.endLine - region.startLine
        assertEquals(
            linesOf(text).size - hidden,
            linesOf(shown).size,
            "显示行数与预期不符：\n$shown",
        )
    }

    @Test
    fun 折叠块之后的行落在显示文本的最后一行() {
        val shown = display(setOf(0))
        val lines = linesOf(shown)
        assertEquals("val c = 3", lines.last().trim(), "最后一行应是折叠块之后的那行：\n$shown")
    }

    @Test
    fun 两个折叠块各自折叠时不互相吞并() {
        // 用单行源文本，行号一眼可数：0 `val a = {`、1 载荷、2 `}`、3 `val b = {`、4 载荷、5 `}`。
        val two = "val a = {\n    1\n}\nval b = {\n    2\n}\n"
        val regions = findFoldRegions(two, LumiKeywordsRules)
        assertEquals(2, regions.size, "示例里应当有两个可折叠块：$regions")

        val shown = LumiCodeTransformation(
            rules = LumiKeywordsRules,
            colors = colors,
            foldRegions = regions,
            folded = setOf(0, 1),
        ).filter(AnnotatedString(two)).text.text

        // 每个块压成一行 `val x = {...}`，因此正好两行。
        val lines = linesOf(shown).filter { it.isNotEmpty() }
        assertEquals(2, lines.size, "两个块折叠后应剩 2 行：\n$shown")
        assertTrue(lines[0].contains("val a") && lines[0].contains("..."), "第 1 行应是块 a 的折叠行：${lines[0]}")
        assertTrue(lines[1].contains("val b") && lines[1].contains("..."), "第 2 行应是块 b 的折叠行：${lines[1]}")
    }
}
