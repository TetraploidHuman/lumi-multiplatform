package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiDimens
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiEditorMetrics
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography
import org.tetraploid.lumimultiplatform.ui.design.LumiEditorMetrics

/** 代码区左侧内边距。 */
private val CodePaddingStart = 12.dp

/** 代码区右侧内边距，留出光标行尾的余量。 */
private val CodePaddingEnd = 32.dp

/** 代码区顶部内边距；行号 Canvas 与文本域必须用同一个值。 */
private val CodePaddingTop = 10.dp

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
    metrics: LumiEditorMetrics = LocalLumiEditorMetrics.current,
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

    /**
     * 第 [line]（0 基）行的顶部坐标。
     *
     * 这是行号、高亮条与代码行共用的**唯一**纵向事实来源：
     * 布局就绪时直接问它，未就绪时按行高推算。
     */
    fun lineTop(line: Int): Float =
        layout?.takeIf { it.lineCount > 0 }
            ?.let { it.getLineTop(line.coerceIn(0, it.lineCount - 1)) }
            ?: (line * lineHeightPx)

    // 光标行（从 1 开始）：数一遍光标之前有几个换行。
    val caretLine = remember(value.selection, value.text) {
        value.text.take(value.selection.end.coerceIn(0, value.text.length)).count { it == '\n' } + 1
    }

    val gutterDigits = lineCount.toString().length.coerceAtLeast(2)
    val gutterWidth: Dp = (dimens.gutterWidth + (gutterDigits - 2) * 8).dp

    // 高亮条的动画位置：只在相邻行之间滑动，跨越大段距离时直接吸附，
    // 避免一次跳几百行时看到一条飞速掠过的条。
    val highlightTop = remember { Animatable(0f) }
    var highlightHeight by remember { mutableFloatStateOf(lineHeightPx) }
    LaunchedEffect(layout, caretLine, lineHeightPx) {
        val target = lineTop(caretLine - 1)
        highlightHeight = lineHeightPx
        val delta = abs(target - highlightTop.value)
        if (delta > lineHeightPx * 8f) {
            highlightTop.snapTo(target)
        } else {
            highlightTop.animateTo(target, tween(140, easing = FastOutSlowInEasing))
        }
    }

    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()

    // 行号不用组合式文本排版，而是在 Canvas 上逐行 drawText：
    // 纵向坐标直接取自 lineTop()，与代码行共用同一份几何数据。
    val gutterMeasurer = rememberTextMeasurer()

    // 单个字符的宽度，用于把「列」换算成像素（右边距参考线）。
    // 等宽字体里所有 ASCII 字符同宽，因此量一个即可。
    val charWidthPx: Float = remember(textStyle) {
        gutterMeasurer.measure(AnnotatedString("M"), textStyle).size.width.toFloat()
    }

    /** 统一的上报出口：内容与光标位置每次变化都走这里。 */
    fun emit(updated: TextFieldValue) {
        onValueChange(updated)
        val before = updated.text.take(updated.selection.end.coerceIn(0, updated.text.length))
        onCursorChange(
            before.count { it == '\n' } + 1,
            before.length - before.lastIndexOf('\n'),
        )
    }

    /** Tab / Shift+Tab / 回车：按 IDEA 的缩进规则改写文本；未处理时交回默认行为。 */
    fun handleIndentKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        return when {
            event.key == Key.Tab && event.isShiftPressed -> {
                emit(value.unindent(metrics))
                true
            }

            event.key == Key.Tab -> {
                emit(value.insertTab(metrics))
                true
            }

            event.key == Key.Enter && !event.isCtrlPressed && !event.isMetaPressed -> {
                emit(value.newlineWithIndent(metrics))
                true
            }

            else -> false
        }
    }

    Row(modifier.fillMaxSize().background(colors.editorBackground)) {
        // 行号槽：固定在左侧，不参与滚动；绘制时手动减去纵向滚动偏移。
        // 不与文本域共享滚动容器，坐标系只有一层，绝不会叠加错位。
        Canvas(
            modifier = Modifier
                .width(gutterWidth)
                .fillMaxHeight()
                .background(colors.gutterBackground),
        ) {
            val padEnd = 10.dp.toPx()
            val padTop = CodePaddingTop.toPx()
            val scrollY = verticalScrollState.value.toFloat()
            val viewportHeight = size.height
            val measurer = gutterMeasurer
            for (index in 0 until lineCount) {
                val top = padTop + lineTop(index) - scrollY
                // 只画落在视口里的行，长文件里省下大量无效绘制。
                if (top > viewportHeight || top + lineHeightPx < 0f) continue
                val label = measurer.measure(
                    AnnotatedString((index + 1).toString()),
                    textStyle.copy(
                        // 当前行用强调色，其余用弱化的三级文字色。
                        color = if (index + 1 == caretLine) colors.accent else colors.textTertiary,
                    ),
                )
                drawText(
                    textLayoutResult = label,
                    topLeft = Offset(size.width - padEnd - label.size.width, top),
                )
            }
        }

        // 文本区：视口 + 可滚动的内容。选中行底色与右边距参考线画在**视口**层
        // （不参与滚动），宽度天然等于视口宽度，不会退化成最长一行的宽度。
        Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    color = colors.currentLine,
                    topLeft = Offset(
                        0f,
                        CodePaddingTop.toPx() + highlightTop.value - verticalScrollState.value,
                    ),
                    size = Size(size.width, highlightHeight),
                )
                // 右边距参考线：IDEA 默认在 120 列处提示折行。
                // 位置由「一个字符的宽度 × 列数」算出，因此与代码字形严格同步。
                val charWidth = charWidthPx
                if (charWidth > 0f) {
                    val x = CodePaddingStart.toPx() + charWidth * metrics.rightMargin -
                        horizontalScrollState.value
                    if (x >= 0f && x <= size.width) {
                        drawLine(
                            color = colors.textTertiary.copy(alpha = 0.4f),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = dimens.hairline.toFloat(),
                        )
                    }
                }
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScrollState)
                    .horizontalScroll(horizontalScrollState),
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = ::emit,
                    textStyle = textStyle.copy(color = colors.syntax.plain),
                    cursorBrush = SolidColor(colors.caret),
                    visualTransformation = LumiVisualTransformation(rules, colors),
                    onTextLayout = { result: TextLayoutResult ->
                        layout = result
                        // 实测行高：第二行与第一行的顶部之差就是真实行距。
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
                        .fillMaxWidth()
                        // Tab / Shift+Tab / 回车按 IDEA 的缩进规则处理，
                        // 否则文本域默认会把 Tab 当焦点切换键，回车也只插入裸换行。
                        .onPreviewKeyEvent { event -> handleIndentKey(event) }
                        .padding(
                            start = CodePaddingStart,
                            top = CodePaddingTop,
                            end = CodePaddingEnd,
                        ),
                )
            }
        }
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
