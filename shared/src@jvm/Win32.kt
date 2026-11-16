package org.tetraploid.lumimultiplatform

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Platform
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.LPARAM
import com.sun.jna.platform.win32.WinDef.LRESULT
import com.sun.jna.platform.win32.WinDef.POINT
import com.sun.jna.platform.win32.WinDef.UINT
import com.sun.jna.platform.win32.WinDef.WPARAM
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions

/**
 * `user32.dll` 里 JNA 自带的 [User32] 没有声明的那几个入口。
 *
 * 装窗口过程的入口不需要额外声明：JNA 的 `Callback` 本身就是 `Pointer`，
 * [User32] 那份 `SetWindowLongPtr(HWND, int, Pointer)` 可以直接收传入的窗口过程。
 */
internal interface User32Ex : User32 {

    fun GetSystemMetricsForDpi(nIndex: Int, dpi: UINT): Int

    fun GetDpiForWindow(hWnd: HWND): UINT

    /** 屏幕坐标转客户区坐标；`WM_NCHITTEST` 的 `lParam` 是屏幕坐标。 */
    fun ScreenToClient(hWnd: HWND, point: POINT): Boolean

    /** 让出鼠标捕获，`WM_NCLBUTTONDOWN` 之前必须调一次。 */
    fun ReleaseCapture(): Boolean

    /** 抓住鼠标，抬起前才能可靠地收到移动与抬起事件。 */
    fun SetCapture(hWnd: HWND): HWND

    /** 系统设置的双击间隔（毫秒）。 */
    fun GetDoubleClickTime(): Int

    /** 第一个子窗口；Skia 画布就是它。 */
    fun GetWindow(hWnd: HWND, command: UINT): HWND
    companion object {
        val INSTANCE: User32Ex =
            Native.load("user32", User32Ex::class.java, W32APIOptions.DEFAULT_OPTIONS)
    }
}

internal interface Dwmapi : StdCallLibrary {
    fun DwmExtendFrameIntoClientArea(hWnd: HWND, margins: WindowMargins): Int

    companion object {
        val INSTANCE: Dwmapi =
            Native.load("dwmapi", Dwmapi::class.java, W32APIOptions.DEFAULT_OPTIONS)
    }
}

/**
 * 玻璃边框的外扩量。
 *
 * 四个 -1 表示「铺满整个客户区」：客户区因此带上 alpha，
 * DWM 在窗口背后合成出来的模糊才看得见。
 */
@Structure.FieldOrder("cxLeftWidth", "cxRightWidth", "cyTopHeight", "cyBottomHeight")
internal open class WindowMargins(
    @JvmField var cxLeftWidth: Int = -1,
    @JvmField var cxRightWidth: Int = -1,
    @JvmField var cyTopHeight: Int = -1,
    @JvmField var cyBottomHeight: Int = -1,
) : Structure() {
    class ByReference : WindowMargins(), Structure.ByReference
}

/**
 * 未文档化的 `SetWindowCompositionAttribute`，Windows 10 的亚克力就挂在它上面。
 *
 * 它按窗口整体生效：窗口里 alpha 低的像素透出后面的模糊与 tint，
 * 因此应用只要把想模糊的地方画成半透明，其余地方照常画不透明的内容。
 */
internal interface WindowComposition : Library {
    fun SetWindowCompositionAttribute(hWnd: HWND, data: WindowCompositionAttributeData): Int

    companion object {
        val INSTANCE: WindowComposition =
            Native.load("user32", WindowComposition::class.java, W32APIOptions.DEFAULT_OPTIONS)

        const val WCA_ACCENT_POLICY = 19

        /**
         * 模糊 + tint。
         *
         * `4`(ACRYLIC) 也是模糊，但实测在这台机器（19045）上偶尔退化成全透明；
         * `3` 每次都稳定出模糊，两者肉眼结果一致，所以选它。
         */
        const val ACCENT_ENABLE_BLURBEHIND = 3

        /** 边框也一起画，窗口边缘才不会露出一圈没模糊的亮线。 */
        const val ACCENT_FLAG_DRAW_ALL_BORDERS = 2
    }
}

@Structure.FieldOrder("attribute", "data", "sizeOfData")
internal class WindowCompositionAttributeData(
    @JvmField var attribute: Int = 0,
    @JvmField var data: Pointer? = null,
    @JvmField var sizeOfData: Int = 0,
) : Structure()

/**
 * 亚克力参数。
 *
 * [gradientColor] 的字节序是 **AABBGGRR**，与 Compose 的 ARGB 红蓝相反。
 */
@Structure.FieldOrder("accentState", "accentFlags", "gradientColor", "animationId")
internal class AccentPolicy(
    @JvmField var accentState: Int = 0,
    @JvmField var accentFlags: Int = 0,
    @JvmField var gradientColor: Int = 0,
    @JvmField var animationId: Int = 0,
) : Structure()

/** 把 ARGB 转成 accent policy 要的 AABBGGRR。 */
internal fun Int.toAbgr(): Int {
    val a = (this ushr 24) and 0xFF
    val r = (this ushr 16) and 0xFF
    val g = (this ushr 8) and 0xFF
    val b = this and 0xFF
    return (a shl 24) or (b shl 16) or (g shl 8) or r
}

/** 窗口当前的 DPI，取不到时按 96 处理。 */
internal fun HWND.dpi(): Int =
    User32Ex.INSTANCE.GetDpiForWindow(this).toInt().takeIf { it > 0 } ?: 96

/** 第一个子窗口；`GW_CHILD = 5`。 */
internal fun HWND.firstChild(): HWND? {
    val child = User32Ex.INSTANCE.GetWindow(this, UINT(5))
    return if (child == null || Pointer.nativeValue(child.pointer) == 0L) null else child
}

/** 窗口是否处于最大化。 */
internal fun HWND.isZoomed(): Boolean {
    val placement = WinUser.WINDOWPLACEMENT()
    return User32Ex.INSTANCE.GetWindowPlacement(this, placement).booleanValue() &&
        placement.showCmd == WinUser.SW_SHOWMAXIMIZED
}

/**
 * 窗口背后能否合成真正的亚克力。
 *
 * 亚克力靠 `SetWindowCompositionAttribute`，从 Windows 10 1803 起才有；
 * 更早的系统保持普通窗口，总比留下一块空白强。
 */
internal object WindowsAcrylicSupport {
    private const val MIN_BUILD = 17134

    val isAvailable: Boolean by lazy { Platform.isWindows() && buildNumber >= MIN_BUILD }

    /**
     * 真实内部版本号。
     *
     * 没有受支持系统清单的可执行文件调用 `GetVersionEx` 只会得到 6.2，
     * 注册表是唯一可靠的来源。
     */
    private val buildNumber: Int by lazy {
        if (!Platform.isWindows()) return@lazy 0
        runCatching {
            Advapi32Util.registryGetStringValue(
                WinReg.HKEY_LOCAL_MACHINE,
                "SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion",
                "CurrentBuildNumber",
            ).toInt()
        }.getOrDefault(0)
    }
}
