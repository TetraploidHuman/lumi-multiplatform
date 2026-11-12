package org.tetraploid.lumimultiplatform.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.BasicText
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiDimens
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography
import org.tetraploid.lumimultiplatform.ui.design.tappable
import org.tetraploid.lumimultiplatform.ui.design.rememberInteractionState
import org.tetraploid.lumimultiplatform.ui.design.restingBackground
import org.tetraploid.lumimultiplatform.ui.icons.LumiIcon

/**
 * 文字按钮：默认透明底，悬停出现底色，用于命令栏与对话框。
 */
@Composable
fun LumiTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    accent: Boolean = false,
    horizontalPadding: Dp = 12.dp,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val dimens = LocalLumiDimens.current
    val interaction = rememberInteractionState()

    val contentColor = when {
        !enabled -> colors.textTertiary
        accent -> colors.accent
        else -> colors.textPrimary
    }
    val background = when {
        !enabled -> Color.Transparent
        accent -> if (interaction.pressed) colors.accentPressed else colors.accent
        else -> interaction.restingBackground()
    }
    val foreground = if (accent && enabled) colors.onAccent else contentColor

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = dimens.touchTarget.dp)
            .tappable(interaction, background, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) {
            LumiIcon(icon = icon, contentDescription = null, tint = foreground)
        }
        BasicText(
            text = text,
            style = typography.button.copy(color = foreground),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 图标按钮：命令栏专用，命中区域 40dp，图标恒定 16dp。
 */
@Composable
fun LumiIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    size: Dp = 40.dp,
) {
    val colors = LocalLumiColors.current
    val interaction = rememberInteractionState()

    val iconTint = when {
        !enabled -> colors.textTertiary
        tint != null -> tint
        else -> colors.textPrimary
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = size, minHeight = size)
            .tappable(
                interaction,
                background = if (enabled) interaction.restingBackground() else Color.Transparent,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        LumiIcon(icon = icon, contentDescription = contentDescription, tint = iconTint)
    }
}

/**
 * 强调色实心按钮：Metro 里唯一允许“实心”的元素，用于主操作（运行）。
 */
@Composable
fun LumiAccentButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val interaction = rememberInteractionState()

    val background = when {
        !enabled -> colors.layerAlt
        interaction.pressed -> colors.accentPressed
        else -> colors.accent
    }
    val foreground = if (enabled) colors.onAccent else colors.textTertiary

    Row(
        modifier = modifier
            .height(40.dp)
            .tappable(interaction, background, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) {
            LumiIcon(icon = icon, contentDescription = null, tint = foreground)
        }
        BasicText(text = text, style = typography.button.copy(color = foreground), maxLines = 1)
    }
}

/**
 * 切换按钮：用于“只读/换行”这类开关型命令，选中态用强调色下划线标记。
 */
@Composable
fun LumiToggleIconButton(
    icon: ImageVector,
    contentDescription: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLumiColors.current
    val interaction = rememberInteractionState()

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
            .tappable(
                interaction,
                background = if (checked) colors.accentSubtle else interaction.restingBackground(),
                role = Role.Checkbox,
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center,
    ) {
        LumiIcon(
            icon = icon,
            contentDescription = contentDescription,
            tint = if (checked) colors.accent else colors.textPrimary,
        )
        if (checked) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(16.dp)
                    .height(2.dp)
                    .background(colors.accent),
            )
        }
    }
}
