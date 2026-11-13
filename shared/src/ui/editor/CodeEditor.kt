package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiDimens
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography

/**
 * 代码文本左侧的统一内边距。
 *
 * 点击换算列号时需要它，因此提成常量，避免两处各写一个 16.dp 而漂移。
 */
private val TextPaddingStart = 16.dp

/**
 * 代码区的静态外壳：左侧行号槽 + 右侧逐行高亮文本。
 *
 * 逐行渲染的好处是行号与代码天然对齐，后续把透明的
 * [androidx.compose.foundation.text.BasicTextField] 叠加时会共享同一行高，
 * 不需要手工测量。
 *
 * 目前还不是可输入的编辑器，但点击某一行会把光标移到那里并通过
 * [onCursorMove] 上报，底部栏因此能显示真实的行列读数。
 */
@Composable
fun CodeEditor(
    source: String,
    modifier: Modifier = Modifier,
    rules: LumiSyntaxRules = LumiKeywordsRules,
    currentLine: Int = 0,
    onCursorMove: (line: Int, column: Int) -> Unit = { _, _ -> },
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val dimens = LocalLumiDimens.current

    val lines = remember(source) { source.split('\n') }
    val highlighted = remember(source, colors) {
        val spans = rules.tokenize(source)
        // 每行在整篇文档里的起始偏移：前缀和一次算完。
        val lineStarts = lines.runningFold(0) { offset, line -> offset + line.length + 1 }
        lines.mapIndexed { index, line ->
            buildHighlightedText(line, spans.clippedTo(lineStarts[index], line.length), colors)
        }
    }

    val gutterDigits = lines.size.toString().length.coerceAtLeast(2)
    val gutterWidth: Dp = (dimens.gutterWidth + (gutterDigits - 2) * 8).dp

    // 点击换算成列号需要的两个像素量：左边距与一个字符的推进宽度。
    // 等宽字体的字符宽度与字号成正比，13.5sp 在常见密度下约 8.1dp。
    val density = LocalDensity.current
    val textPaddingStartPx = with(density) { TextPaddingStart.toPx() }
    val charWidthPx = with(density) { (typography.mono.fontSize.value * 0.6f).dp.toPx() }

    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()

    Row(modifier = modifier.fillMaxSize().background(colors.editorBackground)) {
        Column(
            modifier = Modifier
                .width(gutterWidth)
                .fillMaxHeight()
                .background(colors.gutterBackground)
                .verticalScroll(verticalScrollState)
                .padding(vertical = 8.dp, horizontal = 0.dp),
            horizontalAlignment = Alignment.End,
        ) {
            lines.forEachIndexed { index, _ ->
                BasicText(
                    text = (index + 1).toString(),
                    style = typography.mono.copy(
                        color = if (index == currentLine) colors.accent else colors.textTertiary,
                    ),
                    maxLines = 1,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(verticalScrollState)
                .padding(vertical = 8.dp),
        ) {
            BoxWithConstraints {
                val viewportWidth = maxWidth
                Box(modifier = Modifier.horizontalScroll(horizontalScrollState)) {
                    Column {
                        lines.forEachIndexed { index, line ->
                            Box(
                                modifier = Modifier
                                    .widthIn(min = viewportWidth)
                                    .background(
                                        if (index == currentLine) colors.currentLine else colors.editorBackground,
                                    )
                                    // 等宽字体下每列宽度固定，因此把点击的水平偏移
                                    // 换算成列号即可；左内边距一并扣除。
                                    .pointerInput(index, line) {
                                        detectTapGestures { offset ->
                                            val column = 1 + ((offset.x - textPaddingStartPx) / charWidthPx)
                                                .toInt()
                                                .coerceIn(0, line.length)
                                            onCursorMove(index + 1, column)
                                        }
                                    },
                            ) {
                                BasicText(
                                    text = highlighted[index],
                                    // mono 只描述字体；颜色必须显式给出，
                                    // 否则未被子句法规则覆盖的代码会用 BasicText 的默认黑，
                                    // 在深色背景上完全看不见。
                                    style = typography.mono.copy(color = colors.syntax.plain),
                                    softWrap = false,
                                    overflow = TextOverflow.Visible,
                                    maxLines = 1,
                                    modifier = Modifier.padding(start = TextPaddingStart, end = 32.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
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
