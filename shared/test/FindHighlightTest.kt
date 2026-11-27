package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TransformedText
import org.tetraploid.lumimultiplatform.ui.design.LumiColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 查找命中在文本域里的着色。
 *
 * 关键点不是「有没有画上了」，而是**画在正确的字符上**：折叠会改变渲染文本的偏移，
 * 命中区间必须跟着翻译。这里直接读 `AnnotatedString` 的 span 区间来核对，
 * 不需要 Compose 运行时。
 */
class FindHighlightTest {

    private val colors = LumiColors.dark()

    private fun transform(
        text: String,
        query: String,
        foldRegions: List<FoldRegion> = emptyList(),
        folded: Set<Int> = emptySet(),
        current: Int = -1,
    ): TransformedText = LumiCodeTransformation(
        rules = LumiKeywordsRules,
        colors = colors,
        foldRegions = foldRegions,
        folded = folded,
        matches = findMatches(text, query),
        currentMatch = current,
    ).filter(AnnotatedString(text))

    /** 命中底色覆盖到的字符区间（按 `findMatch` / `findCurrent` 两种颜色分开）。 */
    private fun highlightedRanges(transformed: TransformedText): Map<String, List<String>> {
        val text = transformed.text.text
        val buckets = linkedMapOf<String, MutableList<String>>()
        transformed.text.spanStyles.forEach { span ->
            val key = when (span.item.background) {
                colors.findCurrent -> "current"
                colors.findMatch -> "match"
                else -> null
            } ?: return@forEach
            val slice = text.substring(span.start, span.end)
            buckets.getOrPut(key) { mutableListOf() }.add(slice)
        }
        return buckets
    }

    @Test
    fun 每处命中都铺上底色() {
        // 注意别用 `a` 之类会出现在关键字里的字面量：`val` 里的 `a` 也是一处命中。
        val out = highlightedRanges(transform("let x = 1\nlet y = x\nlet z = x", "x"))
        assertEquals(listOf("x", "x", "x"), out["match"])
    }

    @Test
    fun 当前命中用另一套配色() {
        val out = highlightedRanges(transform("a b a b a", "a", current = 1))
        assertEquals(listOf("a", "a"), out["match"])
        assertEquals(listOf("a"), out["current"])
    }

    @Test
    fun 当前命中带可读的文字色() {
        val transformed = transform("a b a", "a", current = 0)
        val current = transformed.text.spanStyles.first { it.item.background == colors.findCurrent }
        assertEquals(colors.findCurrentText, current.item.color)
        // 非当前命中只改底色，不该动文字色。
        val other = transformed.text.spanStyles.first { it.item.background == colors.findMatch }
        assertTrue(other.item.color == androidx.compose.ui.graphics.Color.Unspecified)
    }

    @Test
    fun 当前命中下标越界时全都算普通命中() {
        val out = highlightedRanges(transform("a a", "a", current = 99))
        assertEquals(listOf("a", "a"), out["match"])
        assertTrue(out["current"] == null)
    }

    @Test
    fun 没有查询时不加任何底色() {
        val out = highlightedRanges(transform("val a = 1", ""))
        assertTrue(out.isEmpty(), out.toString())
    }

    @Test
    fun 折叠后命中跟着翻译到显示坐标() {
        // 折叠第 2 行（下标 1）起的块，命中落在折叠块之后。
        val text = """
            val a = 1
            val b = {
                a
                a
            }
            val c = a
        """.trimIndent()
        val regions = findFoldRegions(text, LumiKeywordsRules)
        assertTrue(regions.isNotEmpty(), "示例里应当能识别出折叠块")

        val transformed = transform(text, "a", foldRegions = regions, folded = setOf(0))
        val display = transformed.text.text
        val out = highlightedRanges(transformed)

        assertTrue(display.contains("..."), "折叠后应出现占位符：$display")
        // 折叠块内部的命中已随内容一起被藏起来，只剩块外的那些；
        // 它们必须仍然精确盖住 `a`，而不是被偏移映射带歪。
        val matches = out["match"].orEmpty()
        assertTrue(matches.isNotEmpty(), "折叠后至少应保留折叠块外的命中")
        matches.forEach { slice -> assertEquals("a", slice, "命中底色应盖住字符 `a`") }

        // 关键：折叠块内部原本有两处 `a`，它们必须不再出现——
        // 要么被丢弃，要么被压进占位符里，总之不能把 `...` 的一部分染成高亮。
        assertTrue(out["current"] == null, "没有指定当前命中时不该有 current：${out["current"]}")
        val ellipsisAt = display.indexOf("...")
        val covered = transformed.text.spanStyles.filter {
            it.item.background == colors.findMatch &&
                it.start < ellipsisAt + 3 && it.end > ellipsisAt
        }
        assertTrue(covered.isEmpty(), "占位符不该被命中底色覆盖：$display")
    }

    @Test
    fun 命中区间不越过折叠产生的省略号() {
        val text = "aaa\nval b = {\n  aaa\n  aaa\n}\n"
        val regions = findFoldRegions(text, LumiKeywordsRules)
        if (regions.isEmpty()) return
        val transformed = transform(text, "aaa", foldRegions = regions, folded = setOf(0))
        val display = transformed.text.text
        transformed.text.spanStyles
            .filter { it.item.background == colors.findMatch }
            .forEach { span ->
                val slice = display.substring(span.start, span.end)
                assertTrue(slice == "aaa", "底色应恰好盖住一处命中，实际是 `$slice`")
            }
    }
}
