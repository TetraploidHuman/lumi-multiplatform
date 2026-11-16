package org.tetraploid.lumimultiplatform

import androidx.compose.ui.Modifier

/**
 * 浏览器不给页面关闭自己窗口的权限（`window.close()` 只能关掉脚本自己打开的
 * 窗口），也无法最小化宿主窗口。
 *
 * 因此这里声明「不支持」，界面据此隐藏这三个按钮——
 * 显示一排点了没反应的按钮比不显示更糟。
 */
actual object AppWindow {
    actual val supportsControls: Boolean get() = false

    actual val isMaximized: Boolean get() = false

    actual val drawsOwnCaption: Boolean get() = false

    actual fun minimize() = Unit
    actual fun toggleMaximize() = Unit
    actual fun close() = Unit

    /** 没有自绘标题栏，也就没有需要交给系统的拖动区。 */
    actual fun captionDragRegion(modifier: Modifier): Modifier = modifier
}
