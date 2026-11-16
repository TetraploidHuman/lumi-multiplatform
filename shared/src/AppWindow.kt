package org.tetraploid.lumimultiplatform

import androidx.compose.ui.Modifier

/**
 * 窗口控制。
 *
 * 这一处**确实**是平台差异（桌面能最小化窗口，浏览器与 Android 不能），
 * 因此用 `expect`/`actual` 而不是注入：全应用只需要一份实现，
 * 也不存在「同一进程里两种窗口行为」的需求。
 *
 * 不支持的操作留空实现即可——界面据此决定要不要显示这些按钮，
 * 见 [supportsControls]。
 */
expect object AppWindow {
    /** 当前平台是否能控制窗口（只有桌面端为 true）。 */
    val supportsControls: Boolean

    /** 窗口当前是否最大化，标题栏据此在最大化与还原之间换图标。 */
    val isMaximized: Boolean

    /** 当前平台是否去掉了原生标题栏、改由应用自绘（只有 Windows 桌面为 true）。 */
    val drawsOwnCaption: Boolean

    fun minimize()
    fun toggleMaximize()
    fun close()

    /**
     * 把这块区域声明成标题栏的拖动区。
     *
     * 支持的平台会交给系统处理：按住拖动、双击最大化、拖到屏幕边缘吸附
     * 都变成原生行为，应用里不需要再写手势。其余平台原样返回。
     */
    fun captionDragRegion(modifier: Modifier): Modifier
}

/** [AppWindow.captionDragRegion] 的前缀写法，调用点读起来像一个修饰符。 */
fun Modifier.captionDragRegion(): Modifier = AppWindow.captionDragRegion(this)
