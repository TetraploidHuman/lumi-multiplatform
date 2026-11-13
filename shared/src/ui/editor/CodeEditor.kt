package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiDimens
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography

/** 代码文本左侧的统一内边距；行号槽与文本都用它对齐。 */
private val TextPaddingStart = 16.dp

/**
 * 可编辑的代码区：左侧行号槽 + 右侧真正的文本输入。
 *
 * 用 [BasicTextField] 承载输入，语法着色交给 [LumiVisualTransformation]：
 * 这样光标、选区、删改、输入法全部由系统文本域负责，
 * 高亮只是在渲染时叠加的样式，两者不会互相干扰。
 *
 * 文本域用 `softWrap = false` 保持一行一换行，与行号槽天然对齐；
 * 行号只负责显示，不参与输入。
 *
 * @param onCursorChange 每次光标移动都上报当前位置的行列（都从 1 开始）
 */
@Composable
fun CodeEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    rules: LumiSyntaxRules = LumiKeywordsRules,
    onCursorChange: (line: Int, column: Int) -> Unit = { _, _ -> },
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val dimens = LocalLumiDimens.current

    val lines = remember(value.text) { value.text.split('\n') }
    val lineCount = lines.size
    val gutterDigits = lineCount.toString().length.coerceAtLeast(2)
    val gutterWidth: Dp = (dimens.gutterWidth + (gutterDigits - 2) * 8).dp

    // 当前行由光标偏移推出：数一遍光标之前有几个换行。
    val caretLine = remember(value.selection) {
        value.text.take(value.selection.end.coerceIn(0, value.text.length)).count { it == '\n' } + 1
    }

    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()

    // 行号整列渲染成一个 AnnotatedString，而不是每行一个 BasicText。
    //
    // 之前每行单独一个 BasicText，与文本域是两条不同的测量路径，
    // 行高算出来不一致，于是行号与代码整体错位。
    // 合成一段文本后，字体、行高、对齐全部由同一次排版决定，天然对齐。
    // 当前行的强调色通过逐段样式给出，效果与逐行渲染相同。
    val gutterText = remember(lineCount, caretLine, colors) {
        buildAnnotatedString {
            repeat(lineCount) { index ->
                if (index > 0) append('\n')
                withStyle(
                    SpanStyle(
                        color = if (index + 1 == caretLine) colors.accent else colors.textTertiary,
                    ),
                ) {
                    append((index + 1).toString())
                }
            }
        }
    }

    Row(modifier.fillMaxSize().background(colors.editorBackground)) {
        // 行号槽：只显示，不可交互。
        Column(
            modifier = Modifier
                .width(gutterWidth)
                .fillMaxHeight()
                .background(colors.gutterBackground)
                .verticalScroll(verticalScrollState)
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            androidx.compose.foundation.text.BasicText(
                text = gutterText,
                style = typography.mono,
                maxLines = Int.MAX_VALUE,
                modifier = Modifier.padding(end = 12.dp),
            )
        }

        // 文本域：自己处理换行与滚动，高亮由 visualTransformation 叠加。
        BasicTextField(
            value = value,
            onValueChange = { updated ->
                onValueChange(updated)
                val before = updated.text.take(updated.selection.end.coerceIn(0, updated.text.length))
                val line = before.count { it == '\n' } + 1
                val column = before.length - before.lastIndexOf('\n')
                onCursorChange(line, column)
            },
            textStyle = typography.mono.copy(color = colors.syntax.plain),
            cursorBrush = SolidColor(colors.caret),
            visualTransformation = LumiVisualTransformation(rules, colors),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(verticalScrollState)
                .horizontalScroll(horizontalScrollState)
                .padding(start = TextPaddingStart, top = 8.dp, end = 32.dp),
        )
    }
}

/**
 * 取出与 [start] 起、长 [length] 的这一行相交的区间，并把偏移换算成行内偏移。
 */
private fun List<LumiTokenSpan>.clippedTo(start: Int, length: Int): List<LumiTokenSpan> {
    val end = start + length
    return filter { it.start < end && it.end > start }
        .map {
            it.copy(
                start = (it.start - start).coerceAtLeast(0),
                end = (it.end - start).coerceAtMost(length),
            )
        }
}
