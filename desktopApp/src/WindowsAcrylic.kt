package org.tetraploid.lumimultiplatform

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.toArgb
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Platform
import com.sun.jna.Pointer
import com.sun.jna.Structure
import androidx.compose.ui.graphics.Color

/**
 * Real Windows Acrylic behind a Compose window.
 *
 * The effect is not something Compose can draw: the window has to be composited by the
 * desktop compositor (DWM) with a translucent accent policy, and the app then leaves the
 * areas it wants blurred unpainted. Three steps make that work:
 *
 * 1. `Window(transparent = true)` so the window itself has an alpha channel;
 * 2. `DwmExtendFrameIntoClientArea` with -1 margins, which lets the glass area cover the
 *    whole client rect instead of just the title bar;
 * 3. `SetWindowCompositionAttribute` with `ACCENT_ENABLE_ACRYLICBLURBEHIND`, which is the
 *    Windows 10 1803+ blur-and-tint that Windows itself uses for its flyouts.
 *
 * No reflection is involved, so this keeps working as Compose Desktop internals change.
 */
object WindowsAcrylic {

    /** Whether this build can apply the effect at all. */
    val isAvailable: Boolean get() = Platform.isWindows()

    private const val WCA_ACCENT_POLICY = 19
    private const val ACCENT_ENABLE_BLURBEHIND = 3
    private const val ACCENT_ENABLE_ACRYLICBLURBEHIND = 4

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

        companion object {
            val INSTANCE: User32Ex = Native.load("user32", User32Ex::class.java)
        }
    }
}
