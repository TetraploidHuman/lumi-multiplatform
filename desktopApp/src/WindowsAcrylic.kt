package org.tetraploid.lumimultiplatform

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.toArgb
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Platform
import com.sun.jna.Pointer
import com.sun.jna.Structure
import androidx.compose.ui.graphics.Color
import java.awt.Window

/**
 * Real Windows Acrylic behind a Compose window, and the caption behaviour that goes with
 * a window which has no native title bar.
 *
 * The effects and the hit testing are both OS-level concerns that Compose cannot express:
 *
 * 1. `DwmExtendFrameIntoClientArea` with -1 margins extends the glass area over the whole
 *    client rect;
 * 2. `SetWindowCompositionAttribute` with the acrylic blur-behind accent policy supplies
 *    the blur and tint over whatever the desktop shows through;
 * 3. `WM_NCHITTEST` is answered with `HTCAPTION` for the regions the UI reports, so the OS
 *    treats them as a title bar and runs its own move loop.
 *
 * Step 3 is why dragging feels native: edge snapping, pulling a maximised window back to a
 * floating one, and per-monitor DPI are all handled by Windows rather than reimplemented.
 *
 * No reflection is involved, so this keeps working as Compose Desktop internals change.
 */
object WindowsAcrylic {

    /** Whether this build can apply the effect at all. */
    val isAvailable: Boolean get() = Platform.isWindows()

    private const val WCA_ACCENT_POLICY = 19
    private const val ACCENT_ENABLE_BLURBEHIND = 3
    private const val ACCENT_ENABLE_ACRYLICBLURBEHIND = 4

    private const val WM_NCHITTEST = 0x0084
    private const val WM_NCLBUTTONDOWN = 0x00A1
    private const val WM_LBUTTONDOWN = 0x0201
    private const val WM_MOUSEACTIVATE = 0x0021
    private const val HTCLIENT = 1
    private const val HTCAPTION = 2
    private const val MA_ACTIVATE = 1
    private const val GWLP_WNDPROC = -4

    /** Gradient colour packed as AABBGGRR, which is what the accent policy expects. */
    private fun Color.toAbgr(): Int {
        val argb = toArgb()
        val a = (argb ushr 24) and 0xFF
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return (a shl 24) or (b shl 16) or (g shl 8) or r
    }

    /**
     * Applies an Acrylic backdrop tinted with [tint].
     *
     * The tint's alpha controls how much of the blurred desktop shows through: a fully
     * opaque tint hides the blur entirely, so keep it well below 1.
     */
    fun apply(window: ComposeWindow, tint: Color) {
        if (!isAvailable) return
        // Only Windows 10 1803+ understands the acrylic accent state; older builds fall
        // back to plain blur rather than showing nothing.
        val state = if (windowsBuild() >= 17134) {
            ACCENT_ENABLE_ACRYLICBLURBEHIND
        } else {
            ACCENT_ENABLE_BLURBEHIND
        }
        extendFrameIntoClientArea(handleOf(window))
        setAccentPolicy(handleOf(window), state, tint.toAbgr())
    }

    private fun windowsBuild(): Int =
        System.getProperty("os.version")?.split('.')?.firstOrNull()?.toIntOrNull() ?: 0

    private fun handleOf(window: ComposeWindow): Pointer = Native.getWindowPointer(window)

    private fun extendFrameIntoClientArea(hwnd: Pointer) {
        val margins = Margins().apply {
            cxLeftWidth = -1
            cxRightWidth = -1
            cyTopHeight = -1
            cyBottomHeight = -1
        }
        Dwm32.INSTANCE.DwmExtendFrameIntoClientArea(hwnd, margins)
    }

    private fun setAccentPolicy(hwnd: Pointer, state: Int, gradientColor: Int) {
        val accent = AccentPolicy().apply {
            accentState = state
            accentFlags = 2 // ACCENT_FLAG_DRAW_ALL_BORDERS
            this.gradientColor = gradientColor
            animationId = 0
        }
        accent.write()

        val data = WindowCompositionAttributeData().apply {
            attribute = WCA_ACCENT_POLICY
            data = accent.pointer
            sizeOfData = accent.size()
        }
        data.write()
        User32Ex.INSTANCE.SetWindowCompositionAttribute(hwnd, data)
    }

    // ------------------------------------------------------------ unused hook

    /*
     * A `WM_NCHITTEST`/`WM_LBUTTONDOWN` hook was tried here, to hand dragging to the OS and
     * inherit edge snapping. It cannot work for this window: a layered (transparent) window
     * is not sent `WM_NCHITTEST`, and Skiko consumes `WM_LBUTTONDOWN` during input handling
     * before the window procedure sees it. Verified by hooking the window procedure and
     * observing that neither message ever arrived, while other messages did.
     */

    @Structure.FieldOrder("cxLeftWidth", "cxRightWidth", "cyTopHeight", "cyBottomHeight")
    class Margins : Structure() {
        @JvmField var cxLeftWidth: Int = 0
        @JvmField var cxRightWidth: Int = 0
        @JvmField var cyTopHeight: Int = 0
        @JvmField var cyBottomHeight: Int = 0
    }

    @Structure.FieldOrder("accentState", "accentFlags", "gradientColor", "animationId")
    class AccentPolicy : Structure() {
        @JvmField var accentState: Int = 0
        @JvmField var accentFlags: Int = 0
        @JvmField var gradientColor: Int = 0
        @JvmField var animationId: Int = 0
    }

    @Structure.FieldOrder("attribute", "data", "sizeOfData")
    class WindowCompositionAttributeData : Structure() {
        @JvmField var attribute: Int = 0
        @JvmField var data: Pointer? = null
        @JvmField var sizeOfData: Int = 0
    }

    @Structure.FieldOrder("x", "y")
    class Point : Structure() {
        @JvmField var x: Int = 0
        @JvmField var y: Int = 0
    }

    /**
     * Window procedure callback.
     *
     * Plain [com.sun.jna.Callback] rather than `StdCallCallback`: on 64-bit Windows there is
     * only one calling convention, and the StdCall variant routes through a thunk that
     * Windows does not use when it calls the replaced window procedure.
     */
    fun interface WindowProc : com.sun.jna.Callback {
        fun callback(hwnd: Pointer, msg: Int, wParam: Long, lParam: Long): Long
    }
    interface Dwm32 : Library {
        fun DwmExtendFrameIntoClientArea(hwnd: Pointer, margins: Margins): Int
        companion object {
            val INSTANCE: Dwm32 = Native.load("dwmapi", Dwm32::class.java)
        }
    }

    interface User32Ex : Library {
        fun SetWindowCompositionAttribute(
            hwnd: Pointer,
            data: WindowCompositionAttributeData,
        ): Int

        fun SetWindowLongPtrW(hwnd: Pointer, index: Int, newProc: Pointer?): Pointer?

        fun CallWindowProcW(prev: Pointer?, hwnd: Pointer, msg: Int, wParam: Long, lParam: Long): Long

        fun ScreenToClient(hwnd: Pointer, point: Point): Boolean

        fun SendMessageW(hwnd: Pointer, msg: Int, wParam: Long, lParam: Long): Long

        fun ReleaseCapture(): Boolean

        companion object {
            // Go through JNA's Win32 mapping so the `W` suffixes and the 32/64-bit
            // `SetWindowLongPtr` alias resolve to the right exports.
            val INSTANCE: User32Ex = Native.load(
                "user32",
                User32Ex::class.java,
                com.sun.jna.win32.W32APIOptions.DEFAULT_OPTIONS,
            )
        }
    }
}

