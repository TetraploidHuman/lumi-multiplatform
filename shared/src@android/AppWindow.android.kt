package org.tetraploid.lumimultiplatform

import androidx.compose.ui.Modifier

/**
 * Android 没有「窗口按钮」这种概念：应用总是占满 Activity，
 * 最小化／最大化由系统手势负责。
 *
 * 因此这里声明「不支持」，界面据此隐藏这三个按钮，
 * 不留点了没反应的死按钮。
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
