package org.tetraploid.lumimultiplatform.ui.editor

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 折叠状态下的「源码行 ⇄ 显示行」换算。
 *
 * 行号槽、当前行高亮与折叠标记都按显示行定位，但它们拿到的都是源码行，
 * 因此这套换算错一格，界面上就会整体错位——而错位很难靠肉眼归因。
 * 这里直接钉住换算结果。
 */
class FoldLineMappingTest {

    /** 一个 6 行、第 1..3 行可折叠的块。 */
    private val text = """
        val a = 1
        val b = {
            2
        }
        val c = 3
    """.trimIndent()

    private fun regions() = findFoldRegions(text, LumiKeywordsRules)

    private fun lineCount() = text.split('\n').size

    @Test
    fun 没有折叠时显示行就是源码行() {
        val visible = visibleSourceLines(lineCount(), regions(), emptySet())
        assertEquals((0 until lineCount()).toList(), visible)
    }

    @Test
    fun 折叠后中间行从可见列表里消失() {
        val regions = regions()
        assertEquals(1, regions.size, "示例里应当只有一个可折叠块：$regions")
        val region = regions.single()

        val visible = visibleSourceLines(lineCount(), regions, setOf(0))
        // 起始行仍在（压成 `{ … }` 一行），中间行全部消失。
        assertEquals(listOf(0, region.startLine, region.endLine + 1), visible)
    }

    @Test
    fun 被折叠的行映射到折叠块首行() {
        val regions = regions()
        val region = regions.single()
        val visible = visibleSourceLines(lineCount(), regions, setOf(0))

        // 折叠块内部的行（不含首行）都应该落到首行的显示位置。
        val startDisplay = displayLineOf(region.startLine, visible)
        for (line in region.startLine + 1..region.endLine) {
            assertEquals(startDisplay, displayLineOf(line, visible), "第 $line 行应落在折叠块首行")
        }
    }

    @Test
    fun 折叠块之后的源码行映射到压缩后的显示行() {
        val regions = regions()
        val region = regions.single()
        val visible = visibleSourceLines(lineCount(), regions, setOf(0))

        val after = region.endLine + 1
        // 折叠把中间行藏掉了，因此显示行号小于源码行号。
        assertEquals(after, displayLineOf(after, visible).let { visible[it] })
        assertEquals(2, displayLineOf(after, visible), "折叠块之后的第一个可见行应是显示第 3 行")
    }

    @Test
    fun 越界与空列表不会崩() {
        assertEquals(0, displayLineOf(99, listOf(0)))
        assertEquals(0, displayLineOf(5, emptyList()))
        assertEquals(0, displayLineOf(-3, listOf(0, 1)))
    }
}
