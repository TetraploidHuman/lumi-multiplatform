package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.tetraploid.lumimultiplatform.ui.design.LumiEditorMetrics

/**
 * 编辑器的缩进操作，全部写成 [TextFieldValue] → [TextFieldValue] 的纯函数。
 *
 * 这样它们既能被输入事件直接调用，也能在测试里脱离 Compose 环境直接验证。
 * 参数（制表宽度、缩进宽度、续行缩进）一律来自 [LumiEditorMetrics]，
 * 与 IntelliJ IDEA 的默认设置保持一致。
 */

/** 一行的起始偏移（该行第一个字符在整篇文本里的下标）。 */
private fun lineStart(text: String, offset: Int): Int {
    if (offset <= 0) return 0
    val index = text.lastIndexOf('\n', offset - 1)
    return if (index < 0) 0 else index + 1
}

/** 一行的结束偏移（不含换行符）。 */
private fun lineEnd(text: String, offset: Int): Int =
    text.indexOf('\n', offset).let { if (it < 0) text.length else it }

/** 一行开头的空白长度。 */
private fun leadingWhitespace(text: String, start: Int): Int {
    var i = start
    while (i < text.length && (text[i] == ' ' || text[i] == '\t')) i++
    return i - start
}

/** 一行可以被删掉的缩进量：一个制表符，或至多 [indentSize] 个空格。 */
private fun removableIndent(line: String, indentSize: Int): Int = when {
    line.startsWith('\t') -> 1
    else -> {
        var n = 0
        while (n < indentSize && n < line.length && line[n] == ' ') n++
        n
    }
}

/**
 * 退格：光标前全是空白时，一次退回上一个制表位。
 *
 * 与 [insertTab] 严格对称：Tab 前进到下一个制表位，退格退回上一个制表位。
 * 对称性必须按**列**算，而不是固定删一层：
 *
 * - 空行按 Tab（列 0→4），退格要删 4 个；
 * - 已缩进 2 列再按 Tab（列 2→4），退格只该删 2 个；
 * - 缩进 4 列后又手动敲了 2 个空格（列 6），退格应退到列 4 而不是列 2。
 *
 * 只有「光标到行首全是空白」时才接管，其余情况返回 null 交回普通退格，
 * 这样在正文中间删字不受影响。
 */
fun TextFieldValue.deleteIndent(metrics: LumiEditorMetrics): TextFieldValue? {
    if (!selection.collapsed) return null
    val caret = selection.end.coerceIn(0, text.length)
    if (caret == 0) return null
    if (text[caret - 1] == '\n') return null

    val start = lineStart(text, caret)
    val prefix = text.substring(start, caret)
    // 光标前必须是纯空白，否则用户是在删正文，交给普通退格。
    if (prefix.any { it != ' ' && it != '\t' }) return null

    // 行尾是制表符就吃掉它：制表符本身就代表「一层」。
    if (prefix.endsWith('\t')) {
        val next = text.removeRange(caret - 1, caret)
        return copy(text = next, selection = TextRange(caret - 1))
    }

    // 其余情况按列算：退回到上一个制表位，但不越过行首。
    val tabSize = metrics.tabSize.coerceAtLeast(1)
    val column = prefix.length
    val target = (column - 1) / tabSize * tabSize
    val cut = column - target
    if (cut <= 0) return null

    val next = text.removeRange(caret - cut, caret)
    return copy(text = next, selection = TextRange(caret - cut))
}

/**
 * Tab：把选区替换成「到下一个制表位」的空格。
 *
 * 用空格而不是制表符，与 IDEA 默认的「用空格缩进」一致：
 * 混入制表符后，各编辑器按各自宽度展开，对齐就会散开。
 */
fun TextFieldValue.insertTab(metrics: LumiEditorMetrics): TextFieldValue {
    val start = selection.min.coerceIn(0, text.length)
    val end = selection.max.coerceIn(0, text.length)
    val column = start - lineStart(text, start)
    val spaces = " ".repeat(metrics.spacesToNextTabStop(column))
    val next = text.replaceRange(start, end, spaces)
    return copy(text = next, selection = TextRange(start + spaces.length))
}

/**
 * Shift+Tab：把选区覆盖的每一行各去掉一层缩进。
 *
 * 删除只发生在各行行首，因此光标位置只需减去「它之前发生的删除量」，
 * 不必逐字符跟踪。
 */
fun TextFieldValue.unindent(metrics: LumiEditorMetrics): TextFieldValue {
    val selStart = selection.min.coerceIn(0, text.length)
    val selEnd = selection.max.coerceIn(0, text.length)
    val blockStart = lineStart(text, selStart)
    val blockEnd = lineEnd(text, selEnd)

    val builder = StringBuilder()
    // 每次删除的原始位置与删除量，用于修正光标。
    val deletions = mutableListOf<Pair<Int, Int>>()
    var original = blockStart

    text.substring(blockStart, blockEnd).split('\n').forEachIndexed { index, line ->
        if (index > 0) {
            builder.append('\n')
            original += 1
        }
        val cut = removableIndent(line, metrics.indentSize)
        if (cut > 0) deletions += original to cut
        builder.append(line.substring(cut))
        original += line.length
    }

    val next = text.replaceRange(blockStart, blockEnd, builder.toString())
    /** 光标之前被删掉的字符数。 */
    fun shiftFor(caret: Int): Int = deletions.filter { it.first < caret }.sumOf { it.second }

    return copy(
        text = next,
        selection = TextRange(
            (selStart - shiftFor(selStart)).coerceIn(blockStart, next.length),
            (selEnd - shiftFor(selEnd)).coerceIn(blockStart, next.length),
        ),
    )
}

/**
 * 换行：保留当前行的缩进，行尾是开括号时再多缩一层。
 *
 * 这是 IDEA 默认的「智能缩进」——写块结构时不用每次手动敲空格。
 * 有选区时不接管，交回普通换行逻辑。
 */
fun TextFieldValue.newlineWithIndent(metrics: LumiEditorMetrics): TextFieldValue {
    if (!selection.collapsed) return this
    val caret = selection.end.coerceIn(0, text.length)
    val start = lineStart(text, caret)
    val prefix = text.substring(start, start + leadingWhitespace(text, start))

    val beforeCaret = text.substring(start, caret).trimEnd()
    val extra = if (beforeCaret.endsWith('{') || beforeCaret.endsWith('(')) {
        " ".repeat(metrics.continuationIndent)
    } else {
        ""
    }

    val inserted = "\n$prefix$extra"
    return copy(
        text = text.replaceRange(caret, caret, inserted),
        selection = TextRange(caret + inserted.length),
    )
}
