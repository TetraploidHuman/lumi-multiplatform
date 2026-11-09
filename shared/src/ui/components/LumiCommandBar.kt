package org.tetraploid.lumimultiplatform.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiDimens
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography
import org.tetraploid.lumimultiplatform.ui.icons.LumiIcon
import org.tetraploid.lumimultiplatform.ui.icons.LumiIcons

/**
 * 命令栏动作描述。Metro 的命令栏是“图标 + 文字”的扁平行，
 * 只有 [primary] 动作允许使用强调色实心。
 */
data class LumiCommand(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val primary: Boolean = false,
)

/**
 * Metro 命令栏：左侧导航，中间面包屑，右侧命令与溢出菜单。
 * 高度固定 48dp，与 Windows 10 Mobile 的 CommandBar 一致。
 */
@Composable
fun LumiCommandBar(
    modifier: Modifier = Modifier,
    onNavigationClick: (() -> Unit)? = null,
    canGoBack: Boolean = false,
    onBackClick: (() -> Unit)? = null,
    breadcrumb: List<String> = emptyList(),
    onBreadcrumbClick: ((Int) -> Unit)? = null,
    commands: List<LumiCommand> = emptyList(),
    overflow: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = LocalLumiColors.current
    val dimens = LocalLumiDimens.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(dimens.commandBarHeight.dp)
            .background(colors.layer)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onNavigationClick != null) {
            LumiIconButton(
                icon = LumiIcons.Menu,
                contentDescription = "导航",
                onClick = onNavigationClick,
            )
        }
        if (onBackClick != null) {
            LumiIconButton(
                icon = LumiIcons.Back,
                contentDescription = "后退",
                onClick = onBackClick,
                enabled = canGoBack,
            )
        }

        Spacer(Modifier.width(8.dp))
        LumiBreadcrumb(
            segments = breadcrumb,
            onSegmentClick = onBreadcrumbClick,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            commands.forEach { command ->
                if (command.primary) {
                    CommandBarPrimary(command = command)
                } else {
                    CommandBarAction(command = command)
                }
            }
            if (overflow != null) {
                overflow()
            }
        }
    }
}

/**
 * 命令栏普通动作：图标在上、文字在下，紧凑排列。
 */
@Composable
private fun CommandBarAction(command: LumiCommand) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val interaction = rememberLumiInteraction()

    Column(
        modifier = Modifier
            .width(64.dp)
            .fillMaxHeight()
            .background(interaction.restingBackground())
            .clickable(
                interactionSource = interaction.source,
                indication = null,
                enabled = command.enabled,
                role = Role.Button,
                onClickLabel = command.label,
                onClick = command.onClick,
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LumiIcon(
            icon = command.icon,
            contentDescription = command.label,
            tint = if (command.enabled) colors.textPrimary else colors.textTertiary,
        )
        Spacer(Modifier.height(2.dp))
        BasicText(
            text = command.label,
            style = typography.caption.copy(
                color = if (command.enabled) colors.textPrimary else colors.textTertiary,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 命令栏主操作：强调色实心块，Metro 中唯一高对比元素。
 */
@Composable
private fun CommandBarPrimary(command: LumiCommand) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val interaction = rememberLumiInteraction()

    Row(
        modifier = Modifier
            .height(36.dp)
            .background(
                when {
                    !command.enabled -> colors.layerAlt
                    interaction.pressed -> colors.accentPressed
                    else -> colors.accent
                },
            )
            .clickable(
                interactionSource = interaction.source,
                indication = null,
                enabled = command.enabled,
                role = Role.Button,
                onClickLabel = command.label,
                onClick = command.onClick,
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val foreground = if (command.enabled) colors.onAccent else colors.textTertiary
        LumiIcon(icon = command.icon, contentDescription = null, tint = foreground)
        BasicText(
            text = command.label,
            style = typography.button.copy(color = foreground),
            maxLines = 1,
        )
    }
}

/**
 * 面包屑：可点击逐级回退，最后一段用主色强调。
 */
@Composable
fun LumiBreadcrumb(
    segments: List<String>,
    modifier: Modifier = Modifier,
    onSegmentClick: ((Int) -> Unit)? = null,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        segments.forEachIndexed { index, segment ->
            if (index > 0) {
                BasicText(
                    text = ">",
                    style = typography.caption.copy(color = colors.textTertiary),
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
            val isLast = index == segments.lastIndex
            val interaction = rememberLumiInteraction()
            BasicText(
                text = segment,
                style = typography.body.copy(
                    color = if (isLast) colors.textPrimary else colors.textSecondary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .background(interaction.restingBackground())
                    .clickable(
                        interactionSource = interaction.source,
                        indication = null,
                        enabled = onSegmentClick != null && !isLast,
                        role = Role.Button,
                        onClick = { onSegmentClick?.invoke(index) },
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * 命令栏内的溢出按钮，配合 [LumiFlyout] 使用。
 */
@Composable
fun RowScope.LumiOverflowButton(
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    LumiIconButton(
        icon = LumiIcons.More,
        contentDescription = "更多",
        onClick = onToggle,
        tint = if (expanded) LocalLumiColors.current.accent else null,
    )
}

/**
 * 空的占位色块，用于代码编辑区尚未接通时保持布局稳定。
 */
@Composable
fun LumiPlaceholderBlock(
    modifier: Modifier = Modifier,
    color: Color = LocalLumiColors.current.layerAlt,
) {
    Box(modifier = modifier.background(color))
}
