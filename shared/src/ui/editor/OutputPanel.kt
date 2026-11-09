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

    val items = LumiOutputChannel.entries.map { channel ->
        LumiPivotItem(
            key = channel.name,
            title = channel.title,
            badge = when (channel) {
                LumiOutputChannel.Problems -> state.problems.size.takeIf { it > 0 }?.toString()
                LumiOutputChannel.Bytecode -> state.bytecode.size.takeIf { it > 0 }?.toString()
                else -> null
            },
            accentBadge = channel == LumiOutputChannel.Problems && state.problems.any {
                it.level == LumiLogLevel.Error
            },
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
            when (state.outputChannel) {
                LumiOutputChannel.Output -> state.output.forEach { LogRow(it) }
                LumiOutputChannel.Problems -> state.problems.forEach { ProblemRow(it) }
                LumiOutputChannel.Bytecode -> state.bytecode.forEach { line ->
                    BasicText(
                        text = line,
                        style = typography.monoSmall.copy(color = colors.syntax.plain),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                LumiOutputChannel.VmLog -> state.vmLog.forEach { LogRow(it) }
            }
            if (state.isOutputEmpty()) {
                BasicText(
                    text = "暂无内容。编译或运行后可在此查看结果。",
                    style = typography.body.copy(color = colors.textTertiary),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun LumiEditorState.isOutputEmpty(): Boolean = when (outputChannel) {
    LumiOutputChannel.Output -> output.isEmpty()
    LumiOutputChannel.Problems -> problems.isEmpty()
    LumiOutputChannel.Bytecode -> bytecode.isEmpty()
    LumiOutputChannel.VmLog -> vmLog.isEmpty()
}

@Composable
private fun LogRow(line: LumiLogLine) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val (symbol, color) = when (line.level) {
        LumiLogLevel.Info -> "·" to colors.textSecondary
        LumiLogLevel.Success -> "✓" to colors.success
        LumiLogLevel.Warning -> "!" to colors.warning
        LumiLogLevel.Error -> "×" to colors.error
    }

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
    val color = when (diagnostic.level) {
        LumiLogLevel.Error -> colors.error
        LumiLogLevel.Warning -> colors.warning
        else -> colors.textSecondary
    }
    val location = buildString {
        diagnostic.file?.let { append(it) }
        diagnostic.line?.let { if (isNotEmpty()) append(':') ; append(it) }
        diagnostic.column?.let { if (isNotEmpty()) append(':') ; append(it) }
    }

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
