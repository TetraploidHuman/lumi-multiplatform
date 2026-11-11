package org.tetraploid.lumimultiplatform

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlin.math.roundToInt

/**
 * Acrylic tint over the blurred desktop.
 *
 * The alpha is what lets the desktop show through: the Windows 10 flyouts use roughly
 * 0x99, and the warm charcoal matches the tint the web build samples from the reference.
 */
private val AcrylicTint = Color(0x99201F1E)

/**
 * Desktop entry point.
 *
 * The window is transparent so Windows can composite an Acrylic backdrop underneath it.
 * Everything the app draws is then opaque on top, which is how a solid content area and
 * a blurred sidebar coexist in one window.
 */
fun main() = application {
    val windowState = rememberWindowState(size = DpSize(1174.dp, 832.dp))

    Window(
        onCloseRequest = ::exitApplication,
        title = "Lumi Multiplatform",
        state = windowState,
        // Compose requires a transparent window to be undecorated, because the native
        // title bar is painted by Windows and cannot be made translucent. The Metro
        // caption bar stands in for it.
        undecorated = true,
        transparent = true,
    ) {
        // The window handle only exists once the window is peer-ed, so the backdrop is
        // applied from an effect rather than during composition.
        LaunchedEffect(Unit) {
            WindowsAcrylic.apply(window, AcrylicTint)
        }

        val controls = remember(window, windowState) {
            object : WindowControls {
                override fun minimize() {
                    windowState.isMinimized = true
                }

                override fun toggleMaximize() {
                    // Going through the state rather than the AWT extended state keeps the
                    // window's own placement in sync, which is what the decoration and the
                    // acrylic backdrop rely on.
                    windowState.placement =
                        if (windowState.placement == WindowPlacement.Maximized) {
                            WindowPlacement.Floating
                        } else {
                            WindowPlacement.Maximized
                        }
                }

                override fun close() = exitApplication()

                // Same approach as Compose's own UndecoratedWindowResizer: remember where
                // the window was when the drag began, then place it at origin + travel.
                // Recomputing from a fixed origin keeps it glued to the cursor; adding up
                // per-frame deltas drifts because the window moves under the pointer.
                private var origin: java.awt.Point? = null

                override fun beginMove() {
                    origin = window.location
                }

                override fun moveBy(dx: Float, dy: Float) {
                    val base = origin ?: return
                    window.setLocation(base.x + dx.roundToInt(), base.y + dy.roundToInt())
                }

                override fun pointerOnScreen(): Pair<Float, Float>? {
                    val p = java.awt.MouseInfo.getPointerInfo()?.location ?: return null
                    return p.x.toFloat() to p.y.toFloat()
                }
            }
        }

        App(windowControls = controls)
    }
}
