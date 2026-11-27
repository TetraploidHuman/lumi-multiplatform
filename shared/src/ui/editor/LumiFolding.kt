package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * 代码折叠：找出可以被收起的块。
 *
 * 只做「花括号块」这一种——它覆盖了 Lumi 里全部结构（module、val、
 * 嵌套的 lambda），不做语言无关的多行注释折叠，避免规则一多就误判。
 */
data class FoldRegion(
    /** 开 `{` 所在的行（0 基）。 */
    val startLine: Int,
    /** 闭 `}` 所在的行（0 基）。 */
    val endLine: Int,
) {
    /** 至少跨两行才值得折叠；单行的 `{}` 折叠后反而更难读。 */
    val isFoldable: Boolean get() = endLine > startLine
}

/**
 * 扫描出所有可折叠的花括号块。
 *
 * 字符串与注释里的括号不算结构，因此先取一次 token 再判断。
 * 每一对跨行的 `{}` 都会记录，嵌套块因此也能单独折叠；
 * 折叠外层时内层自然被藏起来，不需要额外处理。
 */
fun findFoldRegions(text: String, rules: LumiSyntaxRules): List<FoldRegion> {
    if (text.isEmpty()) return emptyList()
    val spans = rules.tokenize(text)
    val isCode = { i: Int ->
        spans.none { s ->
            i in s.start until s.end &&
                (s.kind == LumiTokenKind.String || s.kind == LumiTokenKind.Comment)
        }
    }

    // 行首下标表，把字符下标换成行号只要一次二分。
    val lineStarts = buildList {
        add(0)
        text.forEachIndexed { i, c -> if (c == '\n') add(i + 1) }
    }
    val lineOf = { index: Int ->
        var lo = 0
        var hi = lineStarts.lastIndex
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (lineStarts[mid] <= index) lo = mid else hi = mid - 1
        }
        lo
    }

    val regions = mutableListOf<FoldRegion>()
    val stack = ArrayDeque<Int>()

    text.forEachIndexed { index, c ->
        if (!isCode(index)) return@forEachIndexed
        when (c) {
            '{' -> stack.addLast(index)
            '}' -> stack.removeLastOrNull()?.let { open ->
                val region = FoldRegion(lineOf(open), lineOf(index))
                if (region.isFoldable) regions += region
            }
        }
    }
    // 按起始行排序，折叠条的标记因此自上而下排列。
    return regions.sortedBy { it.startLine }
}

/**
 * 折叠后的可见文本：把每个折叠区间压成一行，形如 `val main = {...}`。
 *
 * 保留结束行的 `}`，是因为完全藏掉闭括号会让块看起来不闭合；折叠只是渲染层的隐藏，
 * 原文不动，光标位置因此仍然有效。
 *
 * 与 [LumiCodeTransformation] 里送进文本域的那一份**必须产出相同的形状**：
 * 那份决定屏幕上真正看到什么，这份供测试与其它需要纯文本预览的地方使用。
 */
fun foldedText(
    text: String,
    regions: List<FoldRegion>,
    folded: Set<Int>,
): String {
    if (folded.isEmpty() || regions.isEmpty()) return text
    val lines = text.split('\n')

    // 行号 → 折叠后的替代内容；以及需要隐藏的行。
    val merged = mutableMapOf<Int, String>()
    val hidden = mutableSetOf<Int>()

    regions.forEachIndexed { index, region ->
        if (index !in folded) return@forEachIndexed
        if (region.startLine in hidden) return@forEachIndexed
        if (region.endLine !in lines.indices) return@forEachIndexed

        // 起始行去尾空白 + 占位符 + 结束行的闭括号：整块因此压成同一显示行。
        merged[region.startLine] =
            lines[region.startLine].trimEnd() + ELLIPSIS + lines[region.endLine].trim()
        for (line in region.startLine + 1..region.endLine) hidden += line
    }

    return lines.indices
        .filter { it !in hidden }
        .joinToString("\n") { merged[it] ?: lines[it] }
}

/**
 * 自动补全：从当前文件里收集候选符号。
 *
 * 只取「看起来像标识符」的单词：字母或下划线开头，长度 ≥ 2，
 * 排除语言关键字——关键字单独作为固定候选，避免重复。
 */
fun completionCandidates(
    text: String,
    keywords: List<String>,
    prefix: String,
    limit: Int = 20,
): List<String> {
    val identifiers = Regex("[A-Za-z_][A-Za-z0-9_]*")
        .findAll(text)
        .map { it.value }
        .filter { it.length >= 2 }
        .toSet()

    val fixed = keywords.filter { it.length >= 2 }
    return (fixed + identifiers)
        .filter { candidate -> candidate.startsWith(prefix, ignoreCase = false) }
        .filter { prefix.isEmpty() || it != prefix }
        .distinct()
        .sortedWith(compareBy({ it.length }, { it }))
        .take(limit)
}

/**
 * 把 [candidate] 补全到光标处：替换掉光标前已经打出来的 [prefix]。
 */
fun TextFieldValue.applyCompletion(candidate: String, prefixLength: Int): TextFieldValue {
    val caret = selection.end.coerceIn(0, text.length)
    val start = (caret - prefixLength).coerceAtLeast(0)
    val next = text.replaceRange(start, caret, candidate)
    return copy(
        text = next,
        selection = TextRange(start + candidate.length),
    )
}

/** Lumi 的关键字，供自动补全作为固定候选。 */
val LumiKeywords: List<String> = listOf(
    "module", "val", "var", "fun", "if", "else", "while", "for", "return",
    "true", "false", "null", "println", "print", "import", "type",
)
