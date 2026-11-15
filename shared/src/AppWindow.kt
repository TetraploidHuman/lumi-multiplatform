package org.tetraploid.lumimultiplatform

/**
 * 窗口控制。
 *
 * 这一处**确实**是平台差异（桌面能最小化窗口，浏览器与 Android 不能），
 * 因此用 `expect`/`actual` 而不是注入：全应用只需要一份实现，
 * 也不存在「同一进程里两种窗口行为」的需求。
 *
 * 不支持的操作留空实现即可——界面据此决定要不要显示这些按钮，
 * 见 [supportsWindowControls]。
 */
expect object AppWindow {
    /** 当前平台是否能控制窗口（只有桌面端为 true）。 */
    val supportsControls: Boolean

    fun minimize()
    fun toggleMaximize()
    fun close()
}
