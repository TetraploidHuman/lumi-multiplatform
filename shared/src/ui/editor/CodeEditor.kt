package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiDimens
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography

/**
 * 代码区的静态外壳：左侧行号槽 + 右侧逐行高亮文本。
 *
 * 逐行渲染的好处是行号与代码天然对齐，后续把透明的
 * [androidx.compose.foundation.text.BasicTextField] 叠加时会共享同一行高，
 * 不需要手工测量。
 */
@Composable
fun CodeEditor(
    source: String,
    modifier: Modifier = Modifier,
    rules: LumiSyntaxRules = LumiKeywordsRules,
    currentLine: Int = 0,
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
                        lines.forEachIndexed { index, _ ->
                            Box(
                                modifier = Modifier
                                    .widthIn(min = viewportWidth)
                                    .background(
                                        if (index == currentLine) colors.currentLine else colors.editorBackground,
                                    ),
                            ) {
                                BasicText(
                                    text = highlighted[index],
                                    style = typography.mono,
                                    softWrap = false,
                                    overflow = TextOverflow.Visible,
                                    maxLines = 1,
                                    modifier = Modifier.padding(start = 16.dp, end = 32.dp),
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

/**
 * 仅渲染行号，供拆分布局或轻量预览复用。
 */
@Composable
fun LumiGutter(
    lineCount: Int,
    modifier: Modifier = Modifier,
    currentLine: Int = 0,
    width: Dp = LocalLumiDimens.current.gutterWidth.dp,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current

    Column(
        modifier = modifier
            .width(width)
            .fillMaxHeight()
            .background(colors.gutterBackground)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.End,
    ) {
        repeat(lineCount) { index ->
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
}
