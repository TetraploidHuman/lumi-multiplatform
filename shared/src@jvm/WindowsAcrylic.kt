package org.tetraploid.lumimultiplatform

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.geometry.Rect
import com.sun.jna.CallbackReference
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.LPARAM
import com.sun.jna.platform.win32.WinDef.LRESULT
import com.sun.jna.platform.win32.WinDef.POINT
import com.sun.jna.platform.win32.WinDef.RECT
import com.sun.jna.platform.win32.WinDef.UINT
import com.sun.jna.platform.win32.WinDef.WPARAM
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.platform.win32.WinUser.WindowProc
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import kotlin.math.abs

/**
 * Windows 上的亚克力背景与自绘标题栏。
 *
 * **模糊必须靠分层窗口。** 实测（Windows 10 19045）：非分层窗口上叠加 DWM 玻璃与
 * 亚克力 accent 只会得到一片纯黑，模糊画不出来；只有带 `WS_EX_LAYERED` 的透明窗口
 * 才能让系统在窗口背后合成真正的模糊。而 Compose 的 `transparent = true` 只允许
 * 用于无边框窗口，因此窗口去掉原生标题栏、由应用自绘。
 *
 * **留空的区域会点击穿透**（同样实测），所以亚克力区域统一垫一层 alpha=1 的底
 * （见 `Modifier.acrylicSurface`）：肉眼仍是模糊，点击照常命中原生窗口。
 *
 * **拖动交给系统。** 标题栏区域在 `WM_NCHITTEST` 里回答 `HTCAPTION`，系统随即
 * 接管拖动、双击最大化与贴边吸附——应用里不需要写任何手势。
 * 这条在分层窗口上同样成立（实测系统移动循环正常工作），前提是命中测试真的
 * 返回 `HTCAPTION`。
 */
internal object WindowsAcrylic {

    val isAvailable: Boolean get() = WindowsAcrylicSupport.isAvailable

    private var frameProc: FrameProc? = null

    private var canvasProc: CanvasProc? = null

    /** 接管后的窗口句柄，主题切换时用来重铺 tint。 */
    @Volatile
    private var installedHandle: HWND? = null

    /**
     * 更新亚克力 tint 并立即重铺。
     *
     * 主题切换时要重新调用一次：accent policy 是一次性写进窗口的，
     * 不会自己跟着界面走。窗口尚未接管时只记住取值，`install` 会用上。
     */
    fun setTint(argb: Int) {
        AcrylicTint = argb
        installedHandle?.let(::applyBackdrop)
    }

    /**
     * 标题栏区域，客户区物理像素坐标。
     *
     * Compose 的 `boundsInWindow()` 已经是像素（桌面端密度取显示器缩放），
     * 命中测试经 `ScreenToClient` 换算后也是像素，两者可以直接比较。
     */
    @Volatile
    private var captionRect: Rect = Rect.Zero

    /** Compose 侧量出新的拖动区时调用。 */
    fun setCaptionRegion(rect: Rect) {
        captionRect = rect
    }

    /**
     * 窗口能显示之后接管它，并铺上亚克力。
     *
     * `init` 回调发生在窗口显示之前，那时 `windowHandle` 还取不到，所以等
     * `windowOpened`——它由 AWT 在窗口真正显示后派发，比轮询更准也更省。
     */
    fun install(
        window: ComposeWindow,
        onMaximizeChanged: (Boolean) -> Unit,
    ) {
        if (!isAvailable) return

        val takeOver: (ComposeWindow) -> Unit = { target ->
            val handle = HWND(Pointer(target.windowHandle))
            onMaximizeChanged(handle.isZoomed())

            // 顶层窗口负责边缘拉伸；画布负责把标题栏上的按下交给系统移动循环。
            // 两者都要接管：Skia 画布盖满了客户区，鼠标先命中它，
            // 顶层窗口的 WM_NCHITTEST 根本不会被问到。
            installedHandle = handle
            frameProc = FrameProc(handle, onMaximizeChanged).also { it.install() }
            handle.firstChild()?.let { canvas ->
                canvasProc = CanvasProc(canvas, handle).also { it.install() }
            }

            // Compose 的无边框窗口是 WS_POPUP，没有 WS_THICKFRAME。
            // 系统据此判断「这个窗口能不能被拖动吸附」，缺了它贴边分屏就不生效，
            // 因此补一个——窗口尺寸仍由 Compose 管，这里只是让系统认账。
            enableSnapping(handle)

            applyBackdrop(handle)
        }

        if (window.isDisplayable && window.windowHandle != 0L) {
            takeOver(window)
            return
        }

        window.addWindowListener(
            object : WindowAdapter() {
                override fun windowOpened(e: WindowEvent) {
                    window.removeWindowListener(this)
                    takeOver(window)
                }
            },
        )
    }

    /**
     * 让系统接受贴边吸附。
     *
     * Aero Snap 只对「可调整边框」的窗口生效，而 Compose 的无边框窗口是 `WS_POPUP`，
     * 没有 `WS_THICKFRAME`。补上这个标志即可——真正的边框仍然不画，
     * 因为窗口依旧是无边框窗口，只是系统肯为它跑吸附了。
     */
    private fun enableSnapping(handle: HWND) {
        val style = User32Ex.INSTANCE.GetWindowLong(handle, WinUser.GWL_STYLE)
        if (style and WinUser.WS_THICKFRAME != 0) return
        User32Ex.INSTANCE.SetWindowLong(
            handle,
            WinUser.GWL_STYLE,
            style or WinUser.WS_THICKFRAME or WinUser.WS_MAXIMIZEBOX,
        )
    }

    /**
     * 把整个客户区标成玻璃，并打开亚克力 accent。
     *
     * `DwmExtendFrameIntoClientArea` 让 DWM 把客户区当成窗框的一部分，
     * accent policy 才真正画出模糊与 tint。两步缺一不可：
     * 只有前者会得到一块纯黑，只有后者不会模糊窗口后面的桌面。
     */
    private fun applyBackdrop(handle: HWND) {
        Dwmapi.INSTANCE.DwmExtendFrameIntoClientArea(handle, WindowMargins())

        val accent = AccentPolicy(
            accentState = WindowComposition.ACCENT_ENABLE_BLURBEHIND,
            accentFlags = WindowComposition.ACCENT_FLAG_DRAW_ALL_BORDERS,
            gradientColor = AcrylicTint.toAbgr(),
        ).apply { write() }

        val data = WindowCompositionAttributeData(
            attribute = WindowComposition.WCA_ACCENT_POLICY,
            data = accent.pointer,
            sizeOfData = accent.size(),
        ).apply { write() }

        WindowComposition.INSTANCE.SetWindowCompositionAttribute(handle, data)
    }

    /** 客户区物理像素某点是否落在标题栏内。 */
    fun isInCaption(x: Int, y: Int): Boolean {
        val rect = captionRect
        if (rect.width <= 0f || rect.height <= 0f) return false
        return x >= rect.left && x < rect.right && y >= rect.top && y < rect.bottom
    }

    /**
     * 把已最大化的窗口摆正到显示器工作区。
     *
     * 客户区被声明成铺满整个窗口（见 `WM_NCCALCSIZE`）之后，系统原本按
     * 「工作区 + 边框」给窗口算最大化尺寸，四周各溢出一圈：标题栏被顶到屏幕外，
     * 任务栏也被盖住。这里在尺寸落地之后直接改成工作区矩形。
     */
    private fun fitMaximizedToWorkArea(hwnd: HWND) {
        val monitor = User32Ex.INSTANCE.MonitorFromWindow(hwnd, WinUser.MONITOR_DEFAULTTONEAREST)
            ?: return
        val info = WinUser.MONITORINFO().apply { cbSize = size() }
        if (!User32Ex.INSTANCE.GetMonitorInfo(monitor, info).booleanValue()) return

        val work = info.rcWork
        val width = work.right - work.left
        val height = work.bottom - work.top

        val bounds = RECT()
        if (!User32Ex.INSTANCE.GetWindowRect(hwnd, bounds)) return
        if (bounds.left == work.left && bounds.top == work.top &&
            bounds.right - bounds.left == width && bounds.bottom - bounds.top == height
        ) {
            return
        }

        // SWP_NOZORDER | SWP_NOACTIVATE：只改位置与尺寸，不打断当前激活状态。
        User32Ex.INSTANCE.SetWindowPos(
            hwnd,
            null,
            work.left,
            work.top,
            width,
            height,
            0x0004 or 0x0010,
        )
    }

    /**
     * 把最大化的目标尺寸与位置压回显示器工作区。
     *
     * 正常情况下 `WM_GETMINMAXINFO` 就能解决；这套窗口上那条消息不会到达我们这层，
     * 因此作为兜底保留。字段按月结构体的固定偏移写入：`ptMaxPosition` 在 8，
     * `ptMaxSize` 在 16。
     */
    private fun clampMaximizedToWorkArea(hwnd: HWND, lParam: LPARAM) {
        val monitor = User32Ex.INSTANCE.MonitorFromWindow(hwnd, WinUser.MONITOR_DEFAULTTONEAREST)
            ?: return
        val monitorInfo = WinUser.MONITORINFO().apply { cbSize = size() }
        if (!User32Ex.INSTANCE.GetMonitorInfo(monitor, monitorInfo).booleanValue()) return

        val work = monitorInfo.rcWork
        val screen = monitorInfo.rcMonitor
        val info = lParam.toPointer()
        info.setInt(8L, work.left - screen.left)
        info.setInt(12L, work.top - screen.top)
        info.setInt(16L, work.right - work.left)
        info.setInt(20L, work.bottom - work.top)
    }

    /** `WM_NCHITTEST` 的 `lParam` 是打包的屏幕坐标，换算成客户区坐标。 */
    fun screenPoint(hwnd: HWND, lParam: LPARAM): POINT {
        val packed = lParam.toInt()
        val point = POINT(packed.toShort().toInt(), (packed shr 16).toShort().toInt())
        User32Ex.INSTANCE.ScreenToClient(hwnd, point)
        return point
    }

    /**
     * 客户区四边与四角属于哪一格拉伸区；不在边缘就返回 null。
     *
     * 画布铺满客户区，系统拿到的第一个答案来自它，所以这一层必须作答；
     * 顶层窗口也问同样的函数，两处结果因此永远一致。
     */
    fun resizeEdge(hwnd: HWND, point: POINT): HitTest? {
        val bounds = RECT()
        if (!User32Ex.INSTANCE.GetClientRect(hwnd, bounds)) return null
        val width = bounds.right
        val height = bounds.bottom
        if (width <= 0 || height <= 0) return null

        // 边框宽度取系统窗框，跟随 DPI。
        val border = User32Ex.INSTANCE
            .GetSystemMetricsForDpi(WinUser.SM_CXFRAME, UINT(hwnd.dpi().toLong()))
            .coerceAtLeast(4)

        val left = point.x < border
        val right = point.x >= width - border
        val top = point.y < border
        val bottom = point.y >= height - border

        return when {
            top && left -> HitTest.HTTOPLEFT
            top && right -> HitTest.HTTOPRIGHT
            bottom && left -> HitTest.HTBOTTOMLEFT
            bottom && right -> HitTest.HTBOTTOMRIGHT
            top -> HitTest.HTTOP
            bottom -> HitTest.HTBOTTOM
            left -> HitTest.HTLEFT
            right -> HitTest.HTRIGHT
            else -> null
        }
    }

    /**
     * 装在顶层窗口上的窗口过程。
     *
     * 只改写需要的消息，其余原样转给被替换掉的窗口过程，AWT 与 Skiko 的行为因此不变。
     */
    private class FrameProc(
        private val target: HWND,
        private val onMaximizeChanged: (Boolean) -> Unit,
    ) : WindowProc {

        private var original: Pointer? = null

        fun install() {
            // User32 里的 SetWindowLongPtr 只收 Pointer，所以先把窗口过程转成函数指针；
            // 装完拿回被替换掉的那个，后面所有消息都转发给它。
            original = User32Ex.INSTANCE.SetWindowLongPtr(
                target,
                WinUser.GWL_WNDPROC,
                CallbackReference.getFunctionPointer(this),
            )
        }

        override fun callback(hwnd: HWND, msg: Int, wParam: WPARAM, lParam: LPARAM): LRESULT {
            return when (msg) {
                // 加了 WS_THICKFRAME（贴边吸附需要它）之后，系统开始给窗口算一圈可调边框，
                // 客户区因此比窗口小 12px 左右，四周露出一条深色底。
                // 回答 0 表示「客户区就是整个窗口」，边框不再占位；
                // 拉伸区仍由 WM_NCHITTEST 自己回答，所以缩放不受影响。
                WinMsg.WM_NCCALCSIZE -> {
                    if (wParam.toInt() != 0) LRESULT(0) else callOriginal(hwnd, msg, wParam, lParam)
                }

                // 客户区铺满整个窗口之后，最大化会把系统给的那圈边框也算进窗口，
                // 于是内容四周各溢出一截（标题栏被顶到屏幕外、任务栏被盖住）。
                // 在这里把最大化的目标尺寸压回工作区，窗口就不会超出可用范围。
                WinMsg.WM_GETMINMAXINFO -> {
                    clampMaximizedToWorkArea(hwnd, lParam)
                    callOriginal(hwnd, msg, wParam, lParam)
                }

                WinMsg.WM_NCHITTEST -> {
                    val point = WindowsAcrylic.screenPoint(hwnd, lParam)
                    WindowsAcrylic.resizeEdge(hwnd, point)?.let { return it.toLResult() }
                    if (WindowsAcrylic.isInCaption(point.x, point.y)) {
                        HitTest.HTCAPTION.toLResult()
                    } else {
                        callOriginal(hwnd, msg, wParam, lParam)
                    }
                }

                // 移动与拉伸的循环都由系统跑，但入口不同：
                // `HTCAPTION` 交给被替换掉的 AWT 过程（它本来就能驱动移动与贴边吸附），
                // 边框码交给 DefWindowProc（AWT 不认识它们，直接丢掉）。
                WinMsg.WM_NCLBUTTONDOWN -> {
                    if (wParam.toInt() == HitTest.HTCAPTION.value) {
                        callOriginal(hwnd, msg, wParam, lParam)
                    } else {
                        User32.INSTANCE.DefWindowProc(hwnd, msg, wParam, lParam)
                    }
                }

                WinMsg.WM_NCLBUTTONDBLCLK -> callOriginal(hwnd, msg, wParam, lParam)

                // 吸附、双击标题栏都会让系统自己改变窗口状态，标题栏按钮据此换图标。
                WinUser.WM_SIZE -> {
                    onMaximizeChanged(hwnd.isZoomed())
                    // 客户区被声明成铺满整个窗口之后，系统按「工作区 + 边框」算出的
                    // 最大化尺寸会让四周各溢出一圈，标题栏被顶到屏幕外、任务栏被盖住。
                    // `WM_GETMINMAXINFO` 在这套窗口上到不了，所以在尺寸确定后直接纠正。
                    if (hwnd.isZoomed()) fitMaximizedToWorkArea(hwnd)
                    callOriginal(hwnd, msg, wParam, lParam)
                }

                else -> callOriginal(hwnd, msg, wParam, lParam)
            }
        }

        private fun callOriginal(hwnd: HWND, msg: Int, wParam: WPARAM, lParam: LPARAM): LRESULT {
            val proc = original ?: return LRESULT(0)
            return User32Ex.INSTANCE.CallWindowProc(proc, hwnd, msg, wParam, lParam)
        }
    }
}

/**
 * 装在 Skia 画布上的窗口过程。
 *
 * 画布盖满客户区，系统先问它，所以「哪里是标题栏、哪里是窗口边框」必须在这里回答。
 * 一旦回答 `HTCAPTION` 或某个边框码，系统就会把这次按下改写成
 * `WM_NCLBUTTONDOWN` / `WM_NCLBUTTONDBLCLK` 发回来，并自己跑移动、拉伸、
 * 贴边吸附、双击最大化——这些行为一律由 Windows 提供，应用不写一行手势代码。
 *
 * 画布唯一要做的是把这两条消息转交给**顶层窗口**：那些循环只认顶层窗口。
 */
private class CanvasProc(
    private val target: HWND,
    private val frame: HWND,
) : WindowProc {

    private var original: Pointer? = null

    fun install() {
        original = User32Ex.INSTANCE.SetWindowLongPtr(
            target,
            WinUser.GWL_WNDPROC,
            CallbackReference.getFunctionPointer(this),
        )
    }

    override fun callback(hwnd: HWND, msg: Int, wParam: WPARAM, lParam: LPARAM): LRESULT {
        when (msg) {
            WinMsg.WM_NCHITTEST -> {
                val point = WindowsAcrylic.screenPoint(hwnd, lParam)
                WindowsAcrylic.resizeEdge(hwnd, point)?.let { return it.toLResult() }
                if (WindowsAcrylic.isInCaption(point.x, point.y)) {
                    return HitTest.HTCAPTION.toLResult()
                }
                return forward(hwnd, msg, wParam, lParam)
            }

            // 系统按上面报告的命中码把按下改写成非客户区消息；移动与拉伸循环
            // 都只能由顶层窗口跑，因此原样转交。
            //
            // 用 PostMessage 而不是 SendMessage：这些循环会阻塞到鼠标松开，
            // SendMessage 会连同当前这层窗口过程一起卡住，拖动刚开始就死锁。
            // 双击同理——`HTCAPTION` 上就是最大化/还原。
            WinMsg.WM_NCLBUTTONDOWN, WinMsg.WM_NCLBUTTONDBLCLK -> {
                User32Ex.INSTANCE.ReleaseCapture()
                User32Ex.INSTANCE.SendMessage(frame, msg, wParam, lParam)
                return LRESULT(0)
            }
        }
        return forward(hwnd, msg, wParam, lParam)
    }

    private fun forward(hwnd: HWND, msg: Int, wParam: WPARAM, lParam: LPARAM): LRESULT {
        val proc = original ?: return LRESULT(0)
        return User32Ex.INSTANCE.CallWindowProc(proc, hwnd, msg, wParam, lParam)
    }
}

/**
 * `winuser.h` 的命中测试码。
 *
 * 窗口过程用它们回答 `WM_NCHITTEST`，其余判断交给系统。
 */
internal enum class HitTest(val value: Int) {
    HTCLIENT(1),

    /** 系统在这里跑自己的移动循环：拖动、双击最大化、贴边吸附都归它。 */
    HTCAPTION(2),
    HTLEFT(10),
    HTRIGHT(11),
    HTTOP(12),
    HTTOPLEFT(13),
    HTTOPRIGHT(14),
    HTBOTTOM(15),
    HTBOTTOMLEFT(16),
    HTBOTTOMRIGHT(17),
    ;

    fun toLResult(): LRESULT = LRESULT(value.toLong())
}

/** 用到的消息号；[WinUser] 只声明了其中一部分。 */
internal object WinMsg {
    const val WM_NCHITTEST = 0x0084

    /** 系统在算客户区之前问这一条；回答 0 就能让客户区铺满整个窗口。 */
    const val WM_NCCALCSIZE = 0x0083

    /** 非客户区的左键按下：把命中码放进 `wParam` 发给窗口，系统就会起移动/拉伸循环。 */
    const val WM_NCLBUTTONDOWN = 0x00A1

    /** 非客户区的左键双击：`HTCAPTION` 上就是「最大化 / 还原」。 */
    const val WM_NCLBUTTONDBLCLK = 0x00A3

    /** 系统在算最大化/最小化尺寸之前问这一条；改写其中的最大化矩形即可。 */
    const val WM_GETMINMAXINFO = 0x0024
}

/**
 * 亚克力 tint（ARGB）。
 *
 * alpha 决定桌面透出多少：Windows 自己的浮出层大约用 0x99。
 * 深色主题用一个暖炭色（与参考图取样一致），浅色主题换成半透明浅灰，
 * 否则整块面板在明亮界面上会显得发脏。
 */
internal val AcrylicTintDark: Int = 0x99_20_1F_1E.toInt()
internal val AcrylicTintLight: Int = 0x99_F0_F0_F0.toInt()

/** 当前生效的 tint；由界面在主题变化时通过 [WindowsAcrylic.setTint] 更新。 */
internal var AcrylicTint: Int = AcrylicTintDark
