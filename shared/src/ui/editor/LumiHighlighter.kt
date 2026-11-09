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

internal fun scanGeneric(text: String): List<LumiTokenSpan> {
    val spans = mutableListOf<LumiTokenSpan>()
    var index = 0
    while (index < text.length) {
        val c = text[index]
        when {
            c == '/' && index + 1 < text.length && text[index + 1] == '/' -> {
                val end = text.indexOf('\n', index).let { if (it < 0) text.length else it }
                spans += LumiTokenSpan(index, end, LumiTokenKind.Comment)
                index = end
            }

            c == '/' && index + 1 < text.length && text[index + 1] == '*' -> {
                val end = text.indexOf("*/", index + 2).let {
                    if (it < 0) text.length else it + 2
                }
                spans += LumiTokenSpan(index, end, LumiTokenKind.Comment)
                index = end
            }

            c == '"' || c == '\'' -> {
                var end = index + 1
                while (end < text.length) {
                    if (text[end] == '\\') {
                        end += 2
                        continue
                    }
                    if (text[end] == c) {
                        end++
                        break
                    }
                    if (text[end] == '\n') break
                    end++
                }
                spans += LumiTokenSpan(index, minOf(end, text.length), LumiTokenKind.String)
                index = minOf(end, text.length)
            }

            c.isDigit() -> {
                var end = index
                while (end < text.length && (text[end].isDigit() || text[end] == '.' ||
                        text[end] == '_' || text[end] in "xXaAbBcCdDeEfF")
                ) {
                    end++
                }
                spans += LumiTokenSpan(index, end, LumiTokenKind.Number)
                index = end
            }

            else -> index++
        }
    }
    return spans
}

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
