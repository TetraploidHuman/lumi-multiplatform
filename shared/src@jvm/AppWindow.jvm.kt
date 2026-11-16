package org.tetraploid.lumimultiplatform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import java.awt.Frame

/**
 * 桌面端的窗口控制。
 *
 * Compose Desktop 没有直接暴露当前窗口的 API，因此这里用「宿主在窗口创建后交进来」
 * 这一约定：桌面入口在 `SwingWindow` 的 `init` 里调用 [attach]，
 * 之后按钮就能操作它。
 *
 * 拿不到窗口时所有操作都是空操作——预览、测试与无头环境下不会崩。
 */
actual object AppWindow {

    /** 由桌面入口注入的窗口引用。 */
    private var window: ComposeWindow? = null

    /** 窗口最大化状态；标题栏据此在最大化与还原之间换图标。 */
    private var maximized by mutableStateOf(false)

    actual val supportsControls: Boolean get() = true

    /** 只有 Windows 会去掉原生标题栏——只有它能在窗口背后合成模糊。 */
    actual val drawsOwnCaption: Boolean get() = WindowsAcrylic.isAvailable

    actual val isMaximized: Boolean
        get() = maximized

    /** 桌面入口在窗口创建后调用一次。 */
    fun attach(target: ComposeWindow) {
        window = target
        maximized = isZoomed(target)

        // AWT 自己会派发最大化/还原，包括贴边吸附与双击标题栏触发的那些，
        // 因此状态跟着组件事件走，而不是每处调用点各记一遍。
        target.addWindowStateListener {
            maximized = isZoomed(target)
        }
        if (WindowsAcrylic.isAvailable) {
            WindowsAcrylic.install(
                target,
                onMaximizeChanged = { maximized = it },
                onCaptionDoubleClick = { toggleMaximize() },
            )
        }
    }

    actual fun minimize() {
        window?.let { it.extendedState = it.extendedState or Frame.ICONIFIED }
    }

    actual fun toggleMaximize() {
        val target = window ?: return
        target.extendedState = if (isZoomed(target)) {
            target.extendedState and Frame.MAXIMIZED_BOTH.inv()
        } else {
            target.extendedState or Frame.MAXIMIZED_BOTH
        }
        maximized = isZoomed(target)
    }

    actual fun close() {
        window?.dispose()
    }

    /** AWT 的最大化标志；无边框窗口同样支持（实测能正确最大化并还原）。 */
    private fun isZoomed(target: ComposeWindow): Boolean =
        target.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH

    /**
     * 标记拖动区。
     *
     * `boundsInWindow()` 已经是窗口物理像素（桌面端的密度就是显示器缩放），
     * 而 Win32 的命中测试用的也是物理像素，两者单位一致，不需要再换算。
     * 真正让它变成拖动区的是 [WindowsAcrylic] 装上的窗口过程——它在这块区域里把按下
     * 交给系统的移动循环，之后拖动、双击最大化、贴边吸附都由系统完成。
     * 其它平台没有这层接管，原样返回。
     */
    actual fun captionDragRegion(modifier: Modifier): Modifier =
        modifier.onGloballyPositioned {
            WindowsAcrylic.setCaptionRegion(it.boundsInWindow())
        }
}
