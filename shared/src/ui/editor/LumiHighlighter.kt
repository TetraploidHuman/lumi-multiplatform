package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import org.tetraploid.lumimultiplatform.ui.design.LumiColors

/**
 * 语法着色类别。真正的高亮规则由 [LumiSyntaxRules] 提供，
 * UI 只依赖这个枚举，等 Lumi 关键字清单确定后无需改动画层。
 */
enum class LumiTokenKind {
    Plain,
    Keyword,
    String,
    Number,
    Comment,
    Function,
    Type,
    Operator,
    Annotation,
}

/**
 * 一段被标记的文本区间，[start]/[end] 为相对整篇文档的 Char 偏移。
 */
data class LumiTokenSpan(
    val start: Int,
    val end: Int,
    val kind: LumiTokenKind,
)

/**
 * 高亮规则的唯一入口。等关键字清单到位后，实现一个基于
 * `lang/LumiLexer` 的版本替换 [LumiKeywordsRules] 即可，UI 不用改。
 */
fun interface LumiSyntaxRules {
    fun tokenize(text: String): List<LumiTokenSpan>
}

/**
 * 临时占位规则：只做注释、字符串、数字的通用识别，不含具体关键字。
 * 关键字/类型/函数名等待清单提供后再补。
 */
object LumiKeywordsRules : LumiSyntaxRules {
    override fun tokenize(text: String): List<LumiTokenSpan> = scanGeneric(text)
}

/**
 * 扫描通用 token：注释、字符串、数字。
 *
 * 每次只回答「从 [index] 开始的下一个 token 是什么」，扫描过程因此是一串纯函数，
 * 没有可变累加器。
 */
internal fun scanGeneric(text: String): List<LumiTokenSpan> {
    tailrec fun loop(index: Int, acc: List<LumiTokenSpan>): List<LumiTokenSpan> {
        if (index >= text.length) return acc
        val span = tokenAt(text, index)
        return if (span == null) loop(index + 1, acc) else loop(span.end, acc + span)
    }
    return loop(0, emptyList())
}

/** 识别 [index] 处开始的 token；不是 token 起点时返回 null。 */
private fun tokenAt(text: String, index: Int): LumiTokenSpan? {
    val c = text[index]
    val next = text.getOrNull(index + 1)
    return when {
        c == '/' && next == '/' -> {
            val end = text.indexOf('\n', index).let { if (it < 0) text.length else it }
            LumiTokenSpan(index, end, LumiTokenKind.Comment)
        }

        c == '/' && next == '*' -> {
            val end = text.indexOf("*/", index + 2).let { if (it < 0) text.length else it + 2 }
            LumiTokenSpan(index, end, LumiTokenKind.Comment)
        }

        c == '"' || c == '\'' -> LumiTokenSpan(index, stringEnd(text, index, c), LumiTokenKind.String)

        c.isDigit() -> LumiTokenSpan(index, numberEnd(text, index), LumiTokenKind.Number)

        else -> null
    }
}

/**
 * 字符串字面量的结束位置（不含换行；反斜杠转义跳过下一个字符）。
 *
 * 从 [cursor] 往后找 [quote]，遇到换行即中止；尾递归因此不需要可变游标。
 */
private tailrec fun stringEnd(text: String, start: Int, quote: Char, cursor: Int = start + 1): Int {
    if (cursor >= text.length) return text.length
    return when (text[cursor]) {
        '\\' -> stringEnd(text, start, quote, cursor + 2)
        quote -> cursor + 1
        '\n' -> cursor
        else -> stringEnd(text, start, quote, cursor + 1)
    }
}

/** 数字字面量的结束位置：允许小数点、下划线分隔与十六进制字母。 */
private tailrec fun numberEnd(text: String, cursor: Int): Int {
    if (cursor >= text.length) return cursor
    if (!isNumberChar(text[cursor])) return cursor
    return numberEnd(text, cursor + 1)
}

private fun isNumberChar(c: Char): Boolean =
    c.isDigit() || c in "._xXaAbBcCdDeEfF"

/**
 * 把 token 转成可直接绘制的 [AnnotatedString]，颜色来自当前主题。
 */
fun buildHighlightedText(
    text: String,
    spans: List<LumiTokenSpan>,
    colors: LumiColors,
): AnnotatedString = buildAnnotatedString {
    append(text)
    spans.forEach { span ->
        val color = when (span.kind) {
            LumiTokenKind.Plain -> colors.syntax.plain
            LumiTokenKind.Keyword -> colors.syntax.keyword
            LumiTokenKind.String -> colors.syntax.string
            LumiTokenKind.Number -> colors.syntax.number
            LumiTokenKind.Comment -> colors.syntax.comment
            LumiTokenKind.Function -> colors.syntax.function
            LumiTokenKind.Type -> colors.syntax.type
            LumiTokenKind.Operator -> colors.syntax.operator
            LumiTokenKind.Annotation -> colors.syntax.annotation
        }
        addStyle(
            style = SpanStyle(color = color),
            start = span.start.coerceIn(0, text.length),
            end = span.end.coerceIn(0, text.length),
        )
    }
}
