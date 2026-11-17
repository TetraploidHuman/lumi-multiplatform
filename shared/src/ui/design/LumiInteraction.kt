package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role

/**
 * 一个控件的悬停/按下状态。
 *
 * Metro 的反馈只有底色变化：没有涟漪、没有浮起。因此两套界面共用这一份状态，
 * 各自用 [restingBackground] 或自己的色板取色。
 */
@Stable
class InteractionState(
    val source: MutableInteractionSource,
    val hovered: Boolean,
    val pressed: Boolean,
)

@Composable
fun rememberInteractionState(): InteractionState {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val pressed by source.collectIsPressedAsState()
    return remember(source, hovered, pressed) { InteractionState(source, hovered, pressed) }
}

/**
 * 交互底色：按下 > 悬停 > 透明。
 */
@Composable
fun InteractionState.restingBackground(
    hoverColor: Color = LocalLumiColors.current.hover,
    pressedColor: Color = LocalLumiColors.current.pressed,
): Color = when {
    pressed -> pressedColor
    hovered -> hoverColor
    else -> Color.Transparent
}

/**
 * 无涟漪的可点击修饰符，悬停/按下事件经由 [state] 上报。
 *
 * 需要显式 `hoverable` 的控件（Metro 的按钮在禁用时也要有悬停反馈）自行叠加，
 * 其余控件依赖 `clickable` 自带的悬停事件即可，避免同一事件被重复分发。
 */
fun Modifier.pressable(
    state: InteractionState,
    enabled: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier = clickable(
    interactionSource = state.source,
    indication = null,
    enabled = enabled,
    role = role,
    onClickLabel = onClickLabel,
    onClick = onClick,
)

/**
 * 组件库统一的点击外观：底色 + 无涟漪点击 + 手型光标。
 *
 * 这一串修饰符在列表项、标签页、命令栏里被重复了十几次，收在一处后
 * 各控件只需给出当前底色。
 *
 * 底色做插值：这些控件大多会在悬停/选中之间换色，直接跳变在深色底上很扎眼。
 */
@Composable
fun Modifier.tappable(
    state: InteractionState,
    background: Color,
    enabled: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier {
    val tint by animateColorAsState(
        targetValue = background,
        animationSpec = tween(durationMillis = 120),
        label = "tappableTint",
    )
    return this
        .background(tint)
        .pressable(state, enabled = enabled, role = role, onClickLabel = onClickLabel, onClick = onClick)
        .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
}

/**
 * 「选中压过悬停」的底色。
 *
 * Metro 里所有列表项、标签页、图块、分段控件的优先级都一样：
 * 选中时保持实心 [selectedColor]，否则悬停时铺 [hoverColor]，再否则透明。
 * 这条规则原先在四个文件里各写了一遍，现在只有这一处。
 */
fun InteractionState.selectionBackground(
    selected: Boolean,
    selectedColor: Color,
    hoverColor: Color,
): Color = when {
    selected -> selectedColor
    hovered -> hoverColor
    pressed -> hoverColor
    else -> Color.Transparent
}
