package org.tetraploid.lumimultiplatform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinUser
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

    /** 窗口最大化状态；由窗口过程在 `WM_SIZE` 时更新，标题栏据此换图标。 */
    private var maximized by mutableStateOf(false)

    actual val supportsControls: Boolean get() = true

    /** 只有 Windows 会去掉原生标题栏——只有它能在窗口背后合成模糊。 */
    actual val drawsOwnCaption: Boolean get() = WindowsAcrylic.isAvailable

    actual val isMaximized: Boolean
        get() = maximized

    /** 桌面入口在窗口创建后调用一次。 */
    fun attach(target: ComposeWindow) {
        window = target
        if (WindowsAcrylic.isAvailable) {
            WindowsAcrylic.install(target, onMaximizeChanged = { maximized = it })
        }
    }

    actual fun minimize() {
        window?.let { it.extendedState = it.extendedState or Frame.ICONIFIED }
    }

    actual fun toggleMaximize() {
        val target = window ?: return
        // 无边框窗口上改 extendedState 不生效（窗口过程被我们接管了），
        // 直接问 Win32 更可靠：ShowWindow 的两条命令正是标题栏按钮要做的事。
        val handle = HWND(Pointer(target.windowHandle))
        if (handle.isZoomed()) {
            User32Ex.INSTANCE.ShowWindow(handle, WinUser.SW_RESTORE)
        } else {
            User32Ex.INSTANCE.ShowWindow(handle, WinUser.SW_SHOWMAXIMIZED)
        }
        maximized = handle.isZoomed()
    }

    actual fun close() {
        window?.dispose()
    }

    /**
     * 标记拖动区。
     *
     * `boundsInWindow()` 返回的是 dp，而命中测试拿到的是物理像素，所以要按
     * [androidx.compose.ui.layout.LayoutCoordinates.density] 换算成像素之后再记下来。
     * 真正让它变成拖动区的是 [WindowsAcrylic] 装上的窗口过程——它在这块区域里把按下
     * 交给系统的移动循环，之后拖动、双击最大化、贴边吸附都由系统完成。
     * 其它平台没有这层接管，原样返回。
     */
    actual fun captionDragRegion(modifier: Modifier): Modifier = modifier.captionRegionTracker { bounds, density ->
        WindowsAcrylic.setCaptionRegion(
            Rect(
                left = bounds.left * density,
                top = bounds.top * density,
                right = bounds.right * density,
                bottom = bounds.bottom * density,
            ),
        )
    }
}

/**
 * 把这块区域的窗口内边界按密度换算成物理像素后回报。
 *
 * `boundsInWindow()` 给的是 dp，而 Win32 的命中测试用的是物理像素，
 * 两者在 100% 缩放下恰好相同，在 200% 下差一倍——不换算就会出现
 * 「标题栏看起来能拖，实际拖不动」。
 */
private fun Modifier.captionRegionTracker(
    onBounds: (Rect, Float) -> Unit,
): Modifier = composed {
    val density = LocalDensity.current.density
    onGloballyPositioned { onBounds(it.boundsInWindow(), density) }
}
