package org.tetraploid.lumimultiplatform.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiDimens
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography

/**
 * 1dp 分隔线。Metro 只用线，不用投影和边框。
 */
@Composable
fun LumiDivider(
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    color: Color = LocalLumiColors.current.divider,
) {
    if (vertical) {
        Box(modifier.width(1.dp).background(color))
    } else {
        Box(modifier.fillMaxWidth().height(1.dp).background(color))
    }
}

/**
 * 导航或列表条目：左侧 4dp 强调色竖条 + 半透明底表示选中，与截图里的资源管理器一致。
 */
@Composable
fun LumiListItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    selected: Boolean = false,
    emphasize: Boolean = false,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val dimens = LocalLumiDimens.current
    val interaction = rememberLumiInteraction()

    val background = when {
        selected -> colors.accentSubtle
        else -> interaction.restingBackground()
    }
    val contentColor = when {
        selected -> colors.accent
        emphasize -> colors.textPrimary
        else -> colors.textSecondary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .background(background)
            .clickable(
                interactionSource = interaction.source,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .pointerHoverIcon(PointerIcon.Hand),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(dimens.accentStripe.dp)
                .height(48.dp)
                .background(if (selected) colors.accent else Color.Transparent),
        )
        Spacer(Modifier.width(12.dp))
        if (leading != null) {
            leading()
            Spacer(Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = text,
                style = typography.body.copy(color = contentColor),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                BasicText(
                    text = subtitle,
                    style = typography.caption.copy(color = colors.textTertiary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
        Spacer(Modifier.width(12.dp))
    }
}

/**
 * Metro 拨动开关：直角滑块，打开时整条填充强调色。
 */
@Composable
fun LumiToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: String? = null,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val interaction = rememberLumiInteraction()

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clickable(
                interactionSource = interaction.source,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .background(if (interaction.hovered) colors.hover else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(18.dp)
                .background(
                    if (enabled && checked) colors.accent else colors.layerAlt,
                    RoundedCornerShape(0.dp),
                ),
        ) {
            Box(
                modifier = Modifier
                    .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 3.dp)
                    .size(12.dp)
                    .background(
                        when {
                            !enabled -> colors.textTertiary
                            checked -> colors.onAccent
                            else -> colors.textSecondary
                        },
                        RoundedCornerShape(0.dp),
                    ),
            )
        }
        if (label != null) {
            BasicText(
                text = label,
                style = typography.body.copy(
                    color = if (enabled) colors.textPrimary else colors.textTertiary,
                ),
            )
        }
    }
}

/**
 * Flyout 菜单项：比列表项更紧凑，供溢出菜单使用。
 */
@Composable
fun LumiFlyoutItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    selected: Boolean = false,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val interaction = rememberLumiInteraction()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(
                when {
                    selected -> colors.accentSubtle
                    else -> interaction.restingBackground()
                },
            )
            .clickable(
                interactionSource = interaction.source,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (leading != null) leading()
        BasicText(
            text = text,
            style = typography.body.copy(
                color = if (selected) colors.accent else colors.textPrimary,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 浮出菜单容器：直角、无阴影，桌面端可点外部关闭。
 */
@Composable
fun LumiFlyout(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    minWidth: Int = 200,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    val colors = LocalLumiColors.current

    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, 4),
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            modifier = modifier
                .width(minWidth.dp)
                .background(colors.layer)
                .padding(vertical = 4.dp),
            content = content,
        )
    }
}

/**
 * 分段控件（Metro 的 RadioButtons 变体），用于主题这类互斥选择。
 */
@Composable
fun <T> LumiSegmented(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current

    Row(modifier = modifier.background(colors.layerAlt)) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .background(if (isSelected) colors.accent else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.RadioButton,
                        onClick = { onSelect(option) },
                    )
                    .pointerHoverIcon(PointerIcon.Hand),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = label(option),
                    style = typography.captionStrong.copy(
                        color = if (isSelected) colors.onAccent else colors.textSecondary,
                    ),
                )
            }
        }
    }
}

/**
 * 可折叠分组标题：全大写小字 + 右侧加减号，Metro 的 Groups 语义。
 */
@Composable
fun LumiGroupHeader(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val interaction = rememberLumiInteraction()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .background(interaction.restingBackground())
            .clickable(
                interactionSource = interaction.source,
                indication = null,
                role = Role.Button,
                onClick = onToggle,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = title.uppercase(),
            style = typography.captionStrong.copy(color = colors.textTertiary),
        )
        Spacer(Modifier.weight(1f))
        BasicText(
            text = if (expanded) "-" else "+",
            style = typography.caption.copy(color = colors.textTertiary),
        )
    }
}

/**
 * 状态栏一段文本，供外壳底部复用。
 */
@Composable
fun LumiStatusText(
    text: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    BasicText(
        text = text,
        modifier = modifier,
        style = typography.caption.copy(
            color = if (accent) colors.accent else colors.textTertiary,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
