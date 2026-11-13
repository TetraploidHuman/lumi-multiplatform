package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiDimens
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography

/** 代码文本左侧的统一内边距；行号槽与文本都用它对齐。 */
private val TextPaddingStart = 12.dp

/** 行号与代码之间的间距。 */
private val GutterGap = 10.dp

/**
 * 可编辑的代码区：左侧行号槽 + 右侧真正的文本输入。
 *
 * 排版上有三条硬性约束，都来自踩过的坑（参考 LumiCode 编辑器的结论）：
 *
 * 1. **行号与代码共用同一档 `mono` 样式**。字号或行高不同，基线就差一两个像素，
 *    整列看起来「每行都偏了一点」。
 * 2. **行高从文本布局里实测**（[TextLayoutResult.getLineTop] 的差值），
 *    而不是用字号推算——字体自身的 ascent/descent 只有布局知道。
 * 3. **选中行高亮的位置跟着实测行高走**，并用 [Animatable] 平滑移动：
 *    换行时高亮条滑过去，而不是瞬间跳。
 *
 * 文本域用 `softWrap = false` 保持一行一换行；行号只负责显示，不参与输入。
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
    val density = LocalDensity.current

    val textStyle = typography.mono
    val lines = remember(value.text) { value.text.split('\n') }
    val lineCount = lines.size

    // 首帧的估值，随后由 onTextLayout 换成实测值。
    var lineHeightPx by remember { mutableFloatStateOf(with(density) { 20.dp.toPx() }) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    // 光标行（从 1 开始）：数一遍光标之前有几个换行。
    val caretLine = remember(value.selection, value.text) {
        value.text.take(value.selection.end.coerceIn(0, value.text.length)).count { it == '\n' } + 1
    }

    val gutterDigits = lineCount.toString().length.coerceAtLeast(2)
    val gutterWidth: Dp = (dimens.gutterWidth + (gutterDigits - 2) * 8).dp

    // 选中行的纵向位置：优先取文本布局的真实行框，取不到时按实测行高推算。
    val activeTop = layout?.let { result ->
        val index = (caretLine - 1).coerceIn(0, (result.lineCount - 1).coerceAtLeast(0))
        result.getLineTop(index)
    } ?: ((caretLine - 1) * lineHeightPx)

    // 高亮条的动画位置：只在相邻行之间滑动，跨越大段距离时直接吸附，
    // 避免一次跳几百行时看到一条飞速掠过的条。
    val highlightTop = remember { Animatable(activeTop) }
    var highlightHeight by remember { mutableFloatStateOf(lineHeightPx) }
    LaunchedEffect(activeTop, lineHeightPx) {
        highlightHeight = lineHeightPx
        val delta = abs(activeTop - highlightTop.value)
        if (delta > lineHeightPx * 8f) {
            highlightTop.snapTo(activeTop)
        } else {
            highlightTop.animateTo(activeTop, tween(140, easing = FastOutSlowInEasing))
        }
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
        // 行号槽：只显示，不可交互。纵向滚动与代码共享，因此永远同步。
        // 顶部内边距必须与文本域完全相同（TextPaddingStart），
        // 否则整列会系统性偏移一个 padding 的高度。
        Column(
            modifier = Modifier
                .width(gutterWidth)
                .fillMaxHeight()
                .background(colors.gutterBackground)
                .verticalScroll(verticalScrollState)
                .padding(top = TextPaddingStart),
            horizontalAlignment = Alignment.End,
        ) {
            androidx.compose.foundation.text.BasicText(
                text = gutterText,
                style = textStyle,
                maxLines = Int.MAX_VALUE,
                modifier = Modifier.padding(end = GutterGap),
            )
        }

        // 文本域：自己处理换行与滚动，高亮由 visualTransformation 叠加。
        // 选中行底色画在它背后，用 drawBehind 只读动画值，因此换行时不触发重组。
        BasicTextField(
            value = value,
            onValueChange = { updated ->
                onValueChange(updated)
                val before = updated.text.take(updated.selection.end.coerceIn(0, updated.text.length))
                val line = before.count { it == '\n' } + 1
                val column = before.length - before.lastIndexOf('\n')
                onCursorChange(line, column)
            },
            textStyle = textStyle.copy(color = colors.syntax.plain),
            cursorBrush = SolidColor(colors.caret),
            visualTransformation = LumiVisualTransformation(rules, colors),
            onTextLayout = { result ->
                layout = result
                // 实测行高：第二行与第一行的 top 之差就是真实行距。
                val measured = when {
                    result.lineCount >= 2 -> result.getLineTop(1) - result.getLineTop(0)
                    result.lineCount == 1 -> result.getLineBottom(0) - result.getLineTop(0)
                    else -> 0f
                }
                if (measured > 1f && abs(measured - lineHeightPx) > 0.01f) {
                    lineHeightPx = measured
                }
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(verticalScrollState)
                .horizontalScroll(horizontalScrollState)
                .drawBehind {
                    // 选中行底色：位置来自动画值，因此换行时平滑移动。
                    drawRect(
                        color = colors.currentLine,
                        topLeft = Offset(0f, highlightTop.value),
                        size = Size(size.width, highlightHeight),
                    )
                }
                .padding(start = TextPaddingStart, top = TextPaddingStart, end = 32.dp),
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
