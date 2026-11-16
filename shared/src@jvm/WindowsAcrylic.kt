package org.tetraploid.lumimultiplatform

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.geometry.Rect
import com.sun.jna.CallbackReference
import com.sun.jna.Pointer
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
        onCaptionDoubleClick: () -> Unit,
    ) {
        if (!isAvailable) return

        val takeOver: (ComposeWindow) -> Unit = { target ->
            val handle = HWND(Pointer(target.windowHandle))
            onMaximizeChanged(handle.isZoomed())

            // 顶层窗口负责边缘拉伸；画布负责把标题栏上的按下交给系统移动循环。
            // 两者都要接管：Skia 画布盖满了客户区，鼠标先命中它，
            // 顶层窗口的 WM_NCHITTEST 根本不会被问到。
            frameProc = FrameProc(handle, onMaximizeChanged).also { it.install() }
            handle.firstChild()?.let { canvas ->
                canvasProc = CanvasProc(canvas, handle, onDoubleClick = onCaptionDoubleClick)
                    .also { it.install() }
            }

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
    private fun isInCaption(x: Int, y: Int): Boolean {
        val rect = captionRect
        if (rect.width <= 0f || rect.height <= 0f) return false
        return x >= rect.left && x < rect.right && y >= rect.top && y < rect.bottom
    }

    /**
     * 画布上的一次左键按下是否落在标题栏内。
     *
     * `WM_LBUTTONDOWN` 的 `lParam` 已经是客户区坐标（画布与客户区原点重合），
     * 不需要再换算。
     */
    fun isCaptionPoint(lParam: LPARAM): Boolean {
        val packed = lParam.toInt()
        return isInCaption(packed.toShort().toInt(), (packed shr 16).toShort().toInt())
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
                WinMsg.WM_NCHITTEST -> {
                    val point = clientPoint(hwnd, lParam)
                    resizeEdge(hwnd, point)?.let { return it.toLResult() }
                    if (WindowsAcrylic.isInCaption(point.x, point.y)) {
                        HitTest.HTCAPTION.toLResult()
                    } else {
                        callOriginal(hwnd, msg, wParam, lParam)
                    }
                }

                // 吸附、双击标题栏都会让系统自己改变窗口状态，标题栏按钮据此换图标。
                WinUser.WM_SIZE -> {
                    onMaximizeChanged(hwnd.isZoomed())
                    callOriginal(hwnd, msg, wParam, lParam)
                }

                else -> callOriginal(hwnd, msg, wParam, lParam)
            }
        }

        private fun callOriginal(hwnd: HWND, msg: Int, wParam: WPARAM, lParam: LPARAM): LRESULT {
            val proc = original ?: return LRESULT(0)
            return User32Ex.INSTANCE.CallWindowProc(proc, hwnd, msg, wParam, lParam)
        }

        /** `WM_NCHITTEST` 的 `lParam` 是打包的屏幕坐标，换成客户区坐标。 */
        private fun clientPoint(hwnd: HWND, lParam: LPARAM): POINT {
            val packed = lParam.toInt()
            val point = POINT(packed.toShort().toInt(), (packed shr 16).toShort().toInt())
            User32Ex.INSTANCE.ScreenToClient(hwnd, point)
            return point
        }

        /** 客户区四周的拉伸区；宽度取系统窗框，跟随 DPI。 */
        private fun resizeEdge(hwnd: HWND, point: POINT): HitTest? {
            val bounds = RECT()
            if (!User32Ex.INSTANCE.GetClientRect(hwnd, bounds)) return null
            val width = bounds.right
            val height = bounds.bottom
            if (width <= 0 || height <= 0) return null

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
    }
}

/**
 * 装在 Skia 画布上的窗口过程。
 *
 * 画布盖满客户区，鼠标按下先命中它，所以标题栏上的按下必须在这里拦下来。
 *
 * 按下不能立刻交给系统移动循环：`WM_NCLBUTTONDOWN` 会一直阻塞到松开，
 * 第二次点击就被那个循环吞掉了，双击永远到不了这里。因此改成先记下这次按下，
 * 等指针真的移动超过 [dragThreshold] 才把控制权交给系统——那时才确定用户是在拖，
 * 双击与单击因此都能正确分辨。
 */
private class CanvasProc(
    private val target: HWND,
    private val frame: HWND,
    private val onDoubleClick: () -> Unit,
) : WindowProc {

    private var original: Pointer? = null

    /** 上一次按下是否还停留在「可能双击」的判定里。 */
    private var pendingPress = false

    private var dragging = false

    private var pressX = 0
    private var pressY = 0

    /** 上一次点击的时间与位置，用来自己判双击。 */
    private var lastClickMillis = 0L
    private var lastClickX = 0
    private var lastClickY = 0

    fun install() {
        original = User32Ex.INSTANCE.SetWindowLongPtr(
            target,
            WinUser.GWL_WNDPROC,
            CallbackReference.getFunctionPointer(this),
        )
    }

    override fun callback(hwnd: HWND, msg: Int, wParam: WPARAM, lParam: LPARAM): LRESULT {
        when (msg) {
            WinMsg.WM_LBUTTONDOWN -> {
                if (!WindowsAcrylic.isCaptionPoint(lParam)) return forward(hwnd, msg, wParam, lParam)
                val (x, y) = pointOf(lParam)
                pressX = x
                pressY = y
                pendingPress = true
                dragging = false
                // 抓住鼠标，才能在松开前拿到移动与抬起。
                User32Ex.INSTANCE.SetCapture(hwnd)
                return LRESULT(0)
            }

            WinMsg.WM_MOUSEMOVE -> {
                if (!pendingPress || dragging) return forward(hwnd, msg, wParam, lParam)
                val (x, y) = pointOf(lParam)
                if (abs(x - pressX) < dragThreshold && abs(y - pressY) < dragThreshold) {
                    return LRESULT(0)
                }
                // 确认是在拖动：让出捕获，把控制权交给系统的移动循环。
                dragging = true
                pendingPress = false
                User32Ex.INSTANCE.ReleaseCapture()
                User32Ex.INSTANCE.SendMessage(
                    frame,
                    WinMsg.WM_NCLBUTTONDOWN,
                    WPARAM(HitTest.HTCAPTION.value.toLong()),
                    LPARAM(0),
                )
                return LRESULT(0)
            }

            WinMsg.WM_LBUTTONUP -> {
                if (!pendingPress || dragging) return forward(hwnd, msg, wParam, lParam)
                pendingPress = false
                User32Ex.INSTANCE.ReleaseCapture()
                // 没有移动过，这次点击要么结束一次双击，要么是一次新的单击。
                val now = System.currentTimeMillis()
                val (x, y) = pointOf(lParam)
                val withinTime = now - lastClickMillis <= User32Ex.INSTANCE.GetDoubleClickTime()
                val withinSlop = abs(x - lastClickX) <= doubleClickSlop &&
                    abs(y - lastClickY) <= doubleClickSlop
                if (withinTime && withinSlop) {
                    lastClickMillis = 0L
                    onDoubleClick()
                } else {
                    lastClickMillis = now
                    lastClickX = x
                    lastClickY = y
                }
                return LRESULT(0)
            }
        }
        return forward(hwnd, msg, wParam, lParam)
    }

    private fun forward(hwnd: HWND, msg: Int, wParam: WPARAM, lParam: LPARAM): LRESULT {
        val proc = original ?: return LRESULT(0)
        return User32Ex.INSTANCE.CallWindowProc(proc, hwnd, msg, wParam, lParam)
    }

    private fun pointOf(lParam: LPARAM): Pair<Int, Int> {
        val packed = lParam.toInt()
        return packed.toShort().toInt() to (packed shr 16).toShort().toInt()
    }

    private companion object {
        /** 超过这个位移才算拖动，避免手抖把单击变成移动。 */
        const val dragThreshold = 4

        /** 双击的两次点击落点容差。 */
        const val doubleClickSlop = 6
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

    /** 非客户区的左键按下：把命中码放进 `wParam` 发给窗口，系统就会起移动/拉伸循环。 */
    const val WM_NCLBUTTONDOWN = 0x00A1

    /** 客户区的左键按下：画布在这里判出标题栏，再把控制权交给系统。 */
    const val WM_LBUTTONDOWN = 0x0201

    const val WM_LBUTTONUP = 0x0202

    const val WM_MOUSEMOVE = 0x0200
}

/**
 * 亚克力 tint（ARGB）。
 *
 * alpha 决定桌面透出多少：Windows 自己的浮出层大约用 0x99。
 * 这个暖炭色与 Web 版从参考图取样得到的 tint 一致。
 */
internal val AcrylicTint: Int = 0x99_20_1F_1E.toInt()
