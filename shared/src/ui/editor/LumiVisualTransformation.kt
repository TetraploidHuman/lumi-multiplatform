package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import org.tetraploid.lumimultiplatform.ui.design.LumiColors

/**
 * 把语法高亮做成 [VisualTransformation]。
 *
 * 这是「可编辑 + 有高亮」最干净的做法：
 * 文本域持有原始字符串，负责光标、选区与输入法；
 * 每次渲染时才把 token 颜色叠加成 [AnnotatedString]。
 *
 * 变换只改样式、不增删字符，因此 1:1 偏移映射即可——
 * 对真实的编辑器来说这既是性能上的好事，也避免了光标错位。
 */
class LumiVisualTransformation(
    private val rules: LumiSyntaxRules,
    private val colors: LumiColors,
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val spans = rules.tokenize(text.text)
        val highlighted = buildAnnotatedString {
            append(text.text)
            spans.forEach { span ->
                addStyle(
                    style = SpanStyle(color = colors.colorFor(span.kind)),
                    start = span.start.coerceIn(0, text.length),
                    end = span.end.coerceIn(0, text.length),
                )
            }
        }
        // 只着色、不增删字符，因此偏移可以直接一一对应。
        return TransformedText(highlighted, OffsetMapping.Identity)
    }

    // 变换依赖 token 结果，文本变了就应该重新计算。
    override fun equals(other: Any?): Boolean =
        other is LumiVisualTransformation && other.rules === rules && other.colors == colors

    override fun hashCode(): Int = 31 * rules.hashCode() + colors.hashCode()
}

/** token 类别到颜色的映射；集中在这里，避免两处各写一份 when。 */
fun LumiColors.colorFor(kind: LumiTokenKind): androidx.compose.ui.graphics.Color = when (kind) {
    LumiTokenKind.Plain -> syntax.plain
    LumiTokenKind.Keyword -> syntax.keyword
    LumiTokenKind.String -> syntax.string
    LumiTokenKind.Number -> syntax.number
    LumiTokenKind.Comment -> syntax.comment
    LumiTokenKind.Function -> syntax.function
    LumiTokenKind.Type -> syntax.type
    LumiTokenKind.Operator -> syntax.operator
    LumiTokenKind.Annotation -> syntax.annotation
}
