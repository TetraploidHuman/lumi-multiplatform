package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import org.tetraploid.lumimultiplatform.ui.design.LumiColors

/**
 * 把「语法高亮」与「代码折叠」合成一次变换。
 *
 * 为什么折叠必须走 [VisualTransformation] 而不是直接换掉文本：
 * 文本域持有的仍是完整原文，光标、选区、撤销历史全部以原文的偏移为准。
 * 折叠只在渲染时少画几行，再通过 [OffsetMapping] 把偏移在两个坐标系之间翻译，
 * 因此「折叠状态下打字」不会把内容写到错误的位置。
 *
 * 偏移映射的做法：折叠区间的中间行整体消失，落在这些行里的偏移一律吸附到
 * 可见区间末尾（也就是折叠块那一行的结尾）——这正是用户看到的效果。
 */
class LumiCodeTransformation(
    private val rules: LumiSyntaxRules,
    private val colors: LumiColors,
    private val foldRegions: List<FoldRegion> = emptyList(),
    private val folded: Set<Int> = emptySet(),
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val original = text.text
        val hiddenRanges = hiddenRanges(original)

        // 先按折叠后的文本做语法着色，再交给文本域排版。
        val collapsed = buildCollapsed(original, hiddenRanges)
        val spans = rules.tokenize(collapsed)
        val highlighted = buildAnnotatedString {
            append(collapsed)
            spans.forEach { span ->
                addStyle(
                    style = SpanStyle(color = colors.colorFor(span.kind)),
                    start = span.start.coerceIn(0, collapsed.length),
                    end = span.end.coerceIn(0, collapsed.length),
                )
            }
        }

        return TransformedText(highlighted, mapping(original, hiddenRanges))
    }

    /** 每段被折叠掉的字符区间（左闭右开），按起点排序且互不重叠。 */
    private fun hiddenRanges(text: String): List<IntRange> {
        if (folded.isEmpty()) return emptyList()
        val lineStarts = buildList {
            add(0)
            text.forEachIndexed { i, c -> if (c == '\n') add(i + 1) }
        }
        val lineEndOf = { line: Int ->
            when {
                line + 1 < lineStarts.size -> lineStarts[line + 1] - 1
                else -> text.length
            }
        }

        return foldRegions.mapIndexedNotNull { index, region ->
            if (index !in folded) return@mapIndexedNotNull null
            // 从折叠块起始行的行尾换行开始，删到结束行的行首 —— 但结束行的 `}` 要留下，
            // 因此实际保留结束行，只隐藏中间那些行。
            val from = lineEndOf(region.startLine) + 1
            val to = lineStarts.getOrNull(region.endLine) ?: return@mapIndexedNotNull null
            if (to > from) from until to else null
        }.sortedBy { it.first }
    }

    /** 按 [hiddenRanges] 拼出折叠后的文本，折叠处插一个 `…` 标记。 */
    private fun buildCollapsed(text: String, hiddenRanges: List<IntRange>): String {
        if (hiddenRanges.isEmpty()) return text
        val builder = StringBuilder(text.length)
        var cursor = 0
        hiddenRanges.forEach { range ->
            val start = range.first.coerceIn(cursor, text.length)
            val end = range.last.plus(1).coerceIn(start, text.length)
            builder.append(text, cursor, start)
            // 一个省略号，让用户知道这里藏了内容。
            builder.append("…")
            cursor = end
        }
        builder.append(text, cursor, text.length)
        return builder.toString()
    }

    /**
     * 原文偏移 ⇄ 显示偏移。
     *
     * 折叠区间的字符在显示文本里被一个 `…` 取代，因此：
     * - 原文 → 显示：落在折叠区间内的偏移吸附到那个 `…` 的位置；
     * - 显示 → 原文：`…` 的位置映射回折叠区间的起点（光标放回去仍是块首）。
     */
    private fun mapping(original: String, hiddenRanges: List<IntRange>): OffsetMapping {
        if (hiddenRanges.isEmpty()) return OffsetMapping.Identity

        // 依次累计「每段折叠省掉了多少字符」，再减去省略号本身占的 1 个。
        val shifts = hiddenRanges.map { range ->
            val length = range.last.plus(1) - range.first
            range.first to (length - 1)
        }

        return object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, original.length)
                var removed = 0
                shifts.forEach { (start, delta) ->
                    val end = start + delta
                    // 偏移落在折叠区间内部时，吸附到省略号处。
                    removed += when {
                        clamped >= end -> delta
                        clamped > start -> clamped - start - 1
                        else -> 0
                    }
                }
                return (clamped - removed).coerceIn(0, (original.length - shifts.sumOf { it.second }))
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, original.length)
                var added = 0
                shifts.forEach { (start, delta) ->
                    val transformedStart = start - added
                    if (clamped > transformedStart) added += delta
                }
                return (clamped + added).coerceIn(0, original.length)
            }
        }
    }

    override fun equals(other: Any?): Boolean =
        other is LumiCodeTransformation &&
            other.rules === rules &&
            other.colors == colors &&
            other.foldRegions == foldRegions &&
            other.folded == folded

    override fun hashCode(): Int {
        var result = rules.hashCode()
        result = 31 * result + colors.hashCode()
        result = 31 * result + foldRegions.hashCode()
        result = 31 * result + folded.hashCode()
        return result
    }
}
