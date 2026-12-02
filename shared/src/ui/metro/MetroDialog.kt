package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography
import org.tetraploid.lumimultiplatform.ui.design.rememberInteractionState
import org.tetraploid.lumimultiplatform.ui.design.selectionBackground
import org.tetraploid.lumimultiplatform.ui.design.tappable

/**
 * Metro 风格的对话窗。
 *
 * 直角、无阴影、无圆角，与其余外壳一致：整屏压一层暗色，
 * 中间是一块不透明的面板，底部右对齐两个文字按钮。
 *
 * **不用 `androidx.compose.ui.window.Dialog`**：那个 API 会开一个独立的原生窗口，
 * 于是出现了两个问题——遮罩只能盖住它自己那个小窗口，背后的应用界面（尤其是
 * 左侧亚克力导航栏）根本不暗；窗口还会带一圈系统投影，和直角无阴影的外壳格格不入。
 * 这里改成应用内的覆盖层：一整屏半透明遮罩 + 居中面板，视觉完全可控。
 *
 * 进出场由调用方（`MetroDialogHost`）用 [AnimatedVisibility] 做：
 * 状态一变，对话框会先淡出再卸载，不会硬切换。
 *
 * 打开时 [content] 里的输入框自动获得焦点，回车等同于点主按钮，Esc 取消。
 */
@Composable
fun MetroDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    // 覆盖层要有焦点才能收到 Esc；打开时先抢过来，输入框随后会再抢一次。
    val scrimFocus = remember { FocusRequester() }
    LaunchedEffect(scrimFocus) { scrimFocus.requestFocus() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Scrim)
            .focusRequester(scrimFocus)
            .focusable()
            // 点遮罩等于取消，与原生对话框的「点外面关闭」一致。
            .tappable(
                state = rememberInteractionState(),
                background = Color.Transparent,
                onClick = onDismiss,
            )
            // Esc 取消：原来由原生窗口代劳，换成覆盖层后要自己接管。
            // 用 preview 阶段，先于输入框的按键处理。
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    onDismiss()
                    true
                } else {
                    false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // 面板的进场动画：从 0.94 放大到 1，同时淡入。
        // 遮罩由外层的 AnimatedVisibility 负责淡入淡出，缩放只加在面板上，
        // 否则全屏遮罩会一起缩小、边缘露出一圈没压暗的界面。
        val appearance = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            appearance.animateTo(1f, tween(durationMillis = 150, easing = FastOutSlowInEasing))
        }
        val scale = 0.94f + 0.06f * appearance.value

        Column(
            modifier = Modifier
                .width(360.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = appearance.value
                }
                .background(Metro.ChromeBg)
                // 面板自己吞掉点击，否则点在面板上会被遮罩当成「点外面」而关闭。
                .tappable(
                    state = rememberInteractionState(),
                    background = Color.Transparent,
                    onClick = {},
                ),
        ) {
            // 标题条：与内容区略深一层，和标题栏同一语汇。
            Box(Modifier.fillMaxWidth().background(Metro.TileGlyphBg).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(title, style = Metro.BodyText)
            }

            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                content()
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DialogButton("取消", primary = false, enabled = true, onClick = onDismiss)
                DialogButton(confirmLabel, primary = true, enabled = confirmEnabled, onClick = onConfirm)
            }
        }
    }
}

/**
 * 模态遮罩。
 *
 * 比常见的 0x80000000 稍淡：这套界面底色本来就深，压太重会让背后的内容
 * 完全消失，用户会失去「我在哪一页」的上下文。
 */
private val Scrim = Color(0x59000000)

/** 对话窗底部的一个文字按钮；主按钮用强调色实心。 */
@Composable
private fun DialogButton(
    label: String,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = rememberInteractionState()
    val background = when {
        !enabled -> Metro.TileGlyphBg
        primary -> Metro.Accent
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .height(32.dp)
            .tappable(interaction, background, enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Metro.BodyText)
    }
}

/**
 * 对话窗里的多行输入框，用于粘贴导入文本。
 *
 * 与单行版同一套下划线语汇，只是高度更高并允许内部换行；
 * 等宽字体让导入的格式一眼可读。
 */
@Composable
fun MetroTextArea(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    minLines: Int = 6,
) {
    val interaction = rememberInteractionState()
    val underline = if (interaction.hovered) Metro.Accent else Metro.TextMuted
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current

    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = (minLines * 18).dp)
                .verticalScroll(rememberScrollState()),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = typography.monoSmall.copy(color = Metro.TextMuted),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = typography.monoSmall.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(Metro.Accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(underline))
    }
}

/**
 * 对话窗里的单行输入框。
 *
 * Metro 的输入框没有圆角和浮起：一条 1dp 下划线，获得焦点时变成强调色。
 */
@Composable
fun MetroTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSubmit: (() -> Unit)? = null,
) {
    val focusRequester = remember { FocusRequester() }
    val interaction = rememberInteractionState()
    val underline = if (interaction.hovered) Metro.Accent else Metro.TextMuted

    Column(modifier.fillMaxWidth()) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = Metro.BodyText,
            cursorBrush = SolidColor(Metro.Accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSubmit?.invoke() }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                // 回车提交，Esc 交给外层 Dialog 的 onDismissRequest 处理。
                .onKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                        onSubmit?.invoke()
                        true
                    } else {
                        false
                    }
                }
                .padding(vertical = 6.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = Metro.BodyText.copy(color = Metro.TextMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(underline))
    }

    // 打开对话窗就聚焦到输入框，省去一次点击。
    LaunchedEffect(focusRequester) {
        focusRequester.requestFocus()
    }
}
