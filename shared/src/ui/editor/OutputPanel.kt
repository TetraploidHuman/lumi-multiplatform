package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.components.LumiDivider
import org.tetraploid.lumimultiplatform.ui.components.LumiIconButton
import org.tetraploid.lumimultiplatform.ui.components.LumiPivot
import org.tetraploid.lumimultiplatform.ui.components.LumiPivotItem
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography
import org.tetraploid.lumimultiplatform.ui.icons.LumiIcon
import org.tetraploid.lumimultiplatform.ui.icons.LumiIcons

/**
 * 输出区：Pivot 切换四个通道，日志用等宽字体与 Metro 的符号前缀表达级别。
 */
@Composable
fun OutputPanel(
    state: LumiEditorState,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current

    // 角标只对「问题」和「字节码」有意义；问题通道有错误时用强调色。
    val items = LumiOutputChannel.entries.map { channel ->
        LumiPivotItem(
            key = channel.name,
            title = channel.title,
            badge = channel.countIn(state).takeIf { it > 0 }?.toString(),
            accentBadge = channel == LumiOutputChannel.Problems &&
                state.problems.any { it.level == LumiLogLevel.Error },
        )
    }

    Column(modifier = modifier.fillMaxSize().background(colors.surface)) {
        LumiDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LumiPivot(
                items = items,
                selectedKey = state.outputChannel.name,
                onSelect = { key ->
                    LumiOutputChannel.entries.firstOrNull { it.name == key }?.let {
                        state.outputChannel = it
                    }
                },
                modifier = Modifier.weight(1f),
            )
            LumiIconButton(
                icon = LumiIcons.Refresh,
                contentDescription = "清空",
                onClick = state::clearOutput,
            )
            Spacer(Modifier.padding(horizontal = 2.dp))
        }
        LumiDivider()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (state.outputChannel.isEmpty(state)) {
                BasicText(
                    text = "暂无内容。编译或运行后可在此查看结果。",
                    style = typography.body.copy(color = colors.textTertiary),
                )
            } else {
                ChannelRows(state)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** 当前通道的全部条目；四个通道的渲染方式各自不同，因此在这里分派。 */
@Composable
private fun ChannelRows(state: LumiEditorState) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current

    when (state.outputChannel) {
        LumiOutputChannel.Output -> state.output.forEach { LogRow(it) }
        LumiOutputChannel.Problems -> state.problems.forEach { ProblemRow(it) }
        LumiOutputChannel.VmLog -> state.vmLog.forEach { LogRow(it) }
        LumiOutputChannel.Bytecode -> state.bytecode.forEach { line ->
            BasicText(
                text = line,
                style = typography.monoSmall.copy(color = colors.syntax.plain),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 该通道当前的条目数，0 表示空。 */
private fun LumiOutputChannel.countIn(state: LumiEditorState): Int = when (this) {
    LumiOutputChannel.Output -> state.output.size
    LumiOutputChannel.Problems -> state.problems.size
    LumiOutputChannel.Bytecode -> state.bytecode.size
    LumiOutputChannel.VmLog -> state.vmLog.size
}

private fun LumiOutputChannel.isEmpty(state: LumiEditorState): Boolean = countIn(state) == 0

/** 日志级别对应的符号与文字色。诊断用的图标色另见 [diagnosticTint]。 */
@Composable
private fun LumiLogLevel.marker(): Pair<String, Color> = symbol() to diagnosticTint()

/** 级别符号；纯数据，与主题无关。 */
private fun LumiLogLevel.symbol(): String = when (this) {
    LumiLogLevel.Info -> "·"
    LumiLogLevel.Success -> "✓"
    LumiLogLevel.Warning -> "!"
    LumiLogLevel.Error -> "×"
}

/** 级别对应的颜色：错误与警告用语义色，其余用次要文字色。 */
@Composable
private fun LumiLogLevel.diagnosticTint(): Color = when (this) {
    LumiLogLevel.Error -> LocalLumiColors.current.error
    LumiLogLevel.Warning -> LocalLumiColors.current.warning
    else -> LocalLumiColors.current.textSecondary
}

@Composable
private fun LogRow(line: LumiLogLine) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val (symbol, color) = line.level.marker()

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(text = symbol, style = typography.mono.copy(color = color))
        BasicText(
            text = line.text,
            style = typography.mono.copy(color = colors.textPrimary),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ProblemRow(diagnostic: LumiDiagnostic) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val color = diagnostic.level.diagnosticTint()
    // 位置串只在真正有字段时才出现，因此逐段拼接而不是硬性拼 `:null`。
    val location = listOfNotNull(diagnostic.file, diagnostic.line, diagnostic.column)
        .joinToString(":")

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LumiIcon(
            icon = if (diagnostic.level == LumiLogLevel.Error) LumiIcons.Error else LumiIcons.Warning,
            contentDescription = null,
            tint = color,
            size = 12.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = diagnostic.message,
                style = typography.body.copy(color = colors.textPrimary),
            )
            if (location.isNotEmpty()) {
                BasicText(
                    text = location,
                    style = typography.caption.copy(color = colors.textTertiary),
                )
            }
        }
    }
}
