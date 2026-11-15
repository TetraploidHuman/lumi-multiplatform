package org.tetraploid.lumimultiplatform

import androidx.compose.ui.awt.ComposeWindow
import java.awt.Frame

/**
 * 桌面端的窗口控制。
 *
 * Compose Desktop 没有直接暴露当前窗口的 API，因此这里用「最近获得焦点的
 * 应用窗口」这一约定：宿主在 `Window` 的 `LaunchedEffect` 里通过 [attach]
 * 把窗口交进来，之后按钮就能操作它。
 *
 * 拿不到窗口时所有操作都是空操作——预览、测试与无头环境下不会崩。
 */
actual object AppWindow {

    /** 由桌面入口注入的窗口引用。 */
    private var window: ComposeWindow? = null

    actual val supportsControls: Boolean get() = true

    /** 桌面入口在窗口创建后调用一次。 */
    fun attach(target: ComposeWindow) {
        window = target
    }

    actual fun minimize() {
        window?.let { it.extendedState = it.extendedState or Frame.ICONIFIED }
    }

    actual fun toggleMaximize() {
        val target = window ?: return
        val maximized = target.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH
        target.extendedState = if (maximized) {
            target.extendedState and Frame.MAXIMIZED_BOTH.inv()
        } else {
            target.extendedState or Frame.MAXIMIZED_BOTH
        }
    }

    actual fun close() {
        window?.dispose()
    }
}
