package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import org.tetraploid.lumimultiplatform.ui.design.LumiColors

/**
 * 折叠占位符。
 *
 * 用三个点而不是单个 `…`：它与代码共用等宽字体，宽度稳定，
 * 也不会在某些中文字体下被渲染成全角，导致折叠行的列宽忽宽忽窄。
 */
internal const val ELLIPSIS = "..."

/**
 * 把「语法高亮」「代码折叠」与「查找命中」合成一次变换。
 *
 * 为什么折叠必须走 [VisualTransformation] 而不是直接换掉文本：
 * 文本域持有的仍是完整原文，光标、选区、撤销历史全部以原文的偏移为准。
 * 折叠只在渲染时少画几行，再通过 [OffsetMapping] 把偏移在两个坐标系之间翻译，
 * 因此「折叠状态下打字」不会把内容写到错误的位置。
 *
 * 偏移映射的做法：折叠区间的中间行整体消失，落在这些行里的偏移一律吸附到
 * 可见区间末尾（也就是折叠块那一行的结尾）——这正是用户看到的效果。
 *
 * 查找命中也在这一层上色：它必须在折叠**之后**的坐标里画，否则折叠块下方的
 * 命中会整体错位。着色顺序是「语法色 → 命中底色 → 当前命中底色」，后面的覆盖前面的。
 */
class LumiCodeTransformation(
    private val rules: LumiSyntaxRules,
    private val colors: LumiColors,
    private val foldRegions: List<FoldRegion> = emptyList(),
    private val folded: Set<Int> = emptySet(),
    /** 原文坐标里的查找命中。空表示没有进行中的查找。 */
    private val matches: List<FindMatch> = emptyList(),
    /** 当前选中的那一处命中的下标；越界表示没有。 */
    private val currentMatch: Int = -1,
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val original = text.text
        val hiddenRanges = hiddenRanges(original)

        // 先按折叠后的文本做语法着色，再交给文本域排版。
        val collapsed = buildCollapsed(original, hiddenRanges)
        val spans = rules.tokenize(collapsed)

        // 折叠会改变偏移，因此命中的区间必须先翻译到显示坐标再加底色。
        // 落在折叠区间内部的命中要**整体丢掉**：那些字符已经看不见了，
        // 硬涂上去只会把占位符 `...` 的一部分染成高亮，看起来像是占位符出了错。
        val mapping = mapping(original, hiddenRanges)
        val displayMatches = matches.mapNotNull { match ->
            if (hiddenRanges.any { match.start >= it.first && match.start <= it.last }) {
                return@mapNotNull null
            }
            val start = mapping.originalToTransformed(match.start)
            val end = mapping.originalToTransformed(match.end)
            if (end > start) start until end else null
        }

        val highlighted = buildAnnotatedString {
            append(collapsed)
            spans.forEach { span ->
                addStyle(
                    style = SpanStyle(color = colors.colorFor(span.kind)),
                    start = span.start.coerceIn(0, collapsed.length),
                    end = span.end.coerceIn(0, collapsed.length),
                )
            }
            // 命中底色排在语法色之后：后加的 SpanStyle 覆盖先加的，因此
            // 当前命中那块也压得住同区间上的语法色。
            highlightMatches(this, collapsed, displayMatches)
        }

        return TransformedText(highlighted, mapping)
    }

    /**
     * 给命中的区间铺底色。
     *
     * 用 `SpanStyle(background = …)` 而不是自绘矩形：文本域自己负责换行与滚动，
     * 只有 `AnnotatedString` 才知道每一段字符落在哪一行——手算矩形会在折行处画歪。
     */
    private fun highlightMatches(
        builder: androidx.compose.ui.text.AnnotatedString.Builder,
        collapsed: String,
        ranges: List<IntRange>,
    ) {
        ranges.forEachIndexed { index, range ->
            val start = range.first.coerceIn(0, collapsed.length)
            val end = range.last.plus(1).coerceIn(start, collapsed.length)
            // 折叠后的 `…` 可能把区间压成空区间，跳过即可。
            if (end <= start) return@forEachIndexed
            val isCurrent = index == currentMatch
            val style = if (isCurrent) {
                SpanStyle(background = colors.findCurrent, color = colors.findCurrentText)
            } else {
                SpanStyle(background = colors.findMatch)
            }
            builder.addStyle(style, start, end)
        }
    }

    /** 每段被折叠掉的字符区间（左闭右开），按起点排序且互不重叠。 */
    private fun hiddenRanges(text: String): List<IntRange> {
        if (folded.isEmpty()) return emptyList()
        val lineStarts = buildList {
            add(0)
            text.forEachIndexed { i, c -> if (c == '\n') add(i + 1) }
        }
        val lineStartOf = { line: Int -> lineStarts.getOrNull(line) ?: text.length }
        // 起始行去掉尾部空白之后的终点：折叠后这一段会被 `...` 取代，
        // 因此 `{` 与 `...` 之间不该留下缩进空格。
        val contentEndOf = { line: Int ->
            val from = lineStartOf(line)
            val to = if (line + 1 < lineStarts.size) lineStarts[line + 1] - 1 else text.length
            var at = to
            while (at > from && text[at - 1] == ' ') at--
            at
        }

        return foldRegions.mapIndexedNotNull { index, region ->
            if (index !in folded) return@mapIndexedNotNull null
            // 从起始行的正文末尾一路藏到结束行的行首（不含）：这样折叠结果落在
            // **同一个显示行**上，形如 `val main = {...}`，而不是把 `...` 挤到下一行。
            // 结束行的 `}` 与它前面的缩进由插进去的 `...` 直接顶替。
            val from = contentEndOf(region.startLine)
            val to = lineStartOf(region.endLine)
            if (to > from) from until to else null
        }.sortedBy { it.first }
    }

    /** 按 [hiddenRanges] 拼出折叠后的文本，折叠处插一个 `...` 标记。 */
    private fun buildCollapsed(text: String, hiddenRanges: List<IntRange>): String {
        if (hiddenRanges.isEmpty()) return text
        val builder = StringBuilder(text.length)
        var cursor = 0
        hiddenRanges.forEach { range ->
            val start = range.first.coerceIn(cursor, text.length)
            val end = range.last.plus(1).coerceIn(start, text.length)
            builder.append(text, cursor, start)
            // 三个点表示这里有内容被收起来了。用 ASCII 而不是 `…`：
            // 它与代码同一套等宽字体，宽度稳定，也不会在中文字体下被渲染成全角。
            builder.append(ELLIPSIS)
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

        // 依次累计「每段折叠省掉了多少字符」，再减去占位符本身占的长度。
        val shifts = hiddenRanges.map { range ->
            val length = range.last.plus(1) - range.first
            range.first to (length - ELLIPSIS.length)
        }

        return object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, original.length)
                var removed = 0
                shifts.forEach { (start, delta) ->
                    val end = start + delta
                    // 偏移落在折叠区间内部时，吸附到占位符处。
                    removed += when {
                        clamped >= end -> delta
                        clamped > start -> clamped - start - ELLIPSIS.length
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
            other.folded == folded &&
            other.matches == matches &&
            other.currentMatch == currentMatch

    override fun hashCode(): Int {
        var result = rules.hashCode()
        result = 31 * result + colors.hashCode()
        result = 31 * result + foldRegions.hashCode()
        result = 31 * result + folded.hashCode()
        result = 31 * result + matches.hashCode()
        result = 31 * result + currentMatch
        return result
    }
}
