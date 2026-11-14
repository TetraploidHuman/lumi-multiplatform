package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * 多光标：在若干位置同时插入或删除同样的内容。
 *
 * 之所以在当前阶段的实现是「批量按列编辑」而不是真正的多插入点文本域：
 * Compose 的 `BasicTextField` 只支持一个选区，要做出真正的多光标需要自己
 * 实现整套输入、命中测试与绘制。这里提供的是多光标里最实用的一种——
 * **在选中区域的每一行同时做同样的修改**（IDE 里叫「列编辑 / 逐行编辑」），
 * 它在键盘上就能完成，不需要额外的输入管线。
 *
 * 所有操作都是纯函数，因此可以脱离 Compose 直接测试。
 */

/**
 * 第 [line] 行（0 基）的行首偏移；越界时夹到文本边界。
 */
private fun lineStartOffset(text: String, line: Int): Int {
    if (line <= 0) return 0
    var current = 0
    var seen = 0
    while (current < text.length && seen < line) {
        val next = text.indexOf('\n', current)
        if (next < 0) return text.length
        current = next + 1
        seen++
    }
    return current
}

/** 选区覆盖的行区间（含首尾）。 */
fun TextFieldValue.selectedLineRange(): IntRange? {
    if (selection.collapsed) return null
    val start = selection.min.coerceIn(0, text.length)
    val end = selection.max.coerceIn(0, text.length)
    val first = text.take(start).count { it == '\n' }
    val last = text.take(end).count { it == '\n' }
    return first..last
}

/**
 * 在选区的每一行末尾插入 [suffix]（例如补一个逗号）。
 *
 * 从最后一行往前改，前面的偏移就不会被后续插入挤动。
 */
fun TextFieldValue.appendToEachSelectedLine(suffix: String): TextFieldValue {
    val lines = selectedLineRange() ?: return this
    var next = text
    for (line in lines.reversed()) {
        val start = lineStartOffset(next, line)
        val end = next.indexOf('\n', start).let { if (it < 0) next.length else it }
        next = next.replaceRange(end, end, suffix)
    }
    return copy(text = next, selection = TextRange(selection.min, selection.max + (lines.last - lines.first + 1) * suffix.length))
}

/**
 * 给选区的每一行统一加上 [prefix]（例如缩进一层）。
 */
fun TextFieldValue.prefixEachSelectedLine(prefix: String): TextFieldValue {
    val lines = selectedLineRange() ?: return this
    var next = text
    for (line in lines.reversed()) {
        val start = lineStartOffset(next, line)
        next = next.replaceRange(start, start, prefix)
    }
    return copy(
        text = next,
        selection = TextRange(
            selection.min + prefix.length,
            selection.max + prefix.length * (lines.last - lines.first + 1),
        ),
    )
}

/**
 * 多光标补全时常用的候选位置：选中区域每行的行尾。
 *
 * 返回的是相对**原文**的偏移，供界面决定要不要画出额外光标。
 */
fun caretOffsetsForSelectedLines(text: String, selection: TextRange): List<Int> {
    if (selection.collapsed) return emptyList()
    val start = selection.min.coerceIn(0, text.length)
    val end = selection.max.coerceIn(0, text.length)
    val first = text.take(start).count { it == '\n' }
    val last = text.take(end).count { it == '\n' }
    return (first..last).map { line ->
        val lineStart = lineStartOffset(text, line)
        text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
    }
}
