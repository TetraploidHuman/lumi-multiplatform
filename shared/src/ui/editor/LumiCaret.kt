package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.delay

/** 光标停止移动多久后开始闪烁。 */
internal const val CaretBlinkDelay = 500L

/**
 * 光标闪烁的不透明度。
 *
 * 编辑区与对话框输入框共用这一个实现，两处的节奏因此完全一致：
 * 遇到过的反馈是「弹窗光标不闪、颜色粗细也跟编辑器不一样」，
 * 根因就是两处各写了一套。
 *
 * 规则与主流编辑器一致：
 * - **光标位置或文本一变，就立刻恢复常亮**，并从那一刻重新计时——
 *   否则用户按方向键时，光标正好处在「灭」的那半秒，会以为移动没生效；
 * - 停手 [CaretBlinkDelay] 毫秒后开始闪烁，一秒钟一个循环、各占一半；
 * - 失焦时常亮（由调用方决定画得淡一些）。
 *
 * @param isFocused 编辑器是否持有焦点
 * @param selection 光标位置；变化时重新点亮
 * @param text 文本内容；变化时重新点亮
 * @return 当前不透明度 0..1
 */
@Composable
fun rememberCaretBlink(
    isFocused: Boolean,
    selection: TextRange,
    text: String,
): Float {
    val blink = remember { Animatable(1f) }
    LaunchedEffect(isFocused, selection, text) {
        // 任何移动／输入都先把光标点亮，再重新等待。
        blink.snapTo(1f)
        if (!isFocused) return@LaunchedEffect
        delay(CaretBlinkDelay)
        blink.animateTo(
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = 1000
                    1f at 0
                    1f at 499
                    0f at 500
                    0f at 999
                },
            ),
        )
    }
    // `drawBehind` 读取的必须是 Compose 状态，否则动画帧不会触发重绘；
    // `Animatable.value` 本身是快照状态，直接读即可。
    return blink.value
}
