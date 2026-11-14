package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.background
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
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
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(360.dp)
                .background(Metro.ChromeBg),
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
