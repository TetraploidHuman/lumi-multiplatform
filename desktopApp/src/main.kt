package org.tetraploid.lumimultiplatform

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.awt.SwingWindow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

/**
 * 桌面入口。
 *
 * Windows 上去掉原生标题栏、由应用自绘，背景交给 [WindowsAcrylic] 向 DWM 申请；
 * 其它平台没有能在窗口背后合成的合成器，保持原生标题栏与不透明背景。
 *
 * 亚克力必须依赖**透明窗口**：只有带 `WS_EX_LAYERED` 的窗口才能让系统在背后合成
 * 模糊（实测非分层窗口只会得到一片纯黑）。`transparent` 由 Compose 管好 Skia 的
 * alpha 通道，应用不再直接碰 `SkiaLayer.transparency`。
 *
 * 尺寸写 [InitialWidth] x [InitialHeight] 这组 **dp**：Compose 的 `WindowState.size`
 * 与窗口位置一样是 dp，缩放由它自己按屏幕密度换算，因此高 DPI 下也只会得到
 * 同样大的窗口，而不是被放大一倍。
 */
private val InitialWidth = 1174.dp
private val InitialHeight = 832.dp

@OptIn(ExperimentalComposeUiApi::class)
fun main() = application {
    val acrylic = AppWindow.drawsOwnCaption

    SwingWindow(
        onCloseRequest = ::exitApplication,
        state = rememberWindowState(size = DpSize(InitialWidth, InitialHeight)),
        title = "Lumi Multiplatform",
        // 只有真能画出亚克力时才自绘标题栏，否则去掉原生标题栏就没有标题栏可用了。
        decoration = if (acrylic) WindowDecoration.Undecorated() else WindowDecoration.SystemDefault,
        transparent = acrylic,
        init = { window: ComposeWindow ->
            // 窗口引用要在内容组合之前交进去：标题栏按钮与拖动区都靠它。
            AppWindow.attach(window)
        },
    ) {
        App()
    }
}
