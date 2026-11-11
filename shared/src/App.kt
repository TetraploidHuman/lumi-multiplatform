package org.tetraploid.lumimultiplatform

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.tetraploid.lumimultiplatform.ui.metro.MetroStartScreen
import org.tetraploid.lumimultiplatform.ui.metro.MetroWallpaper
import org.tetraploid.lumimultiplatform.ui.metro.MetroversalScreen

/** Top level destinations. */
private enum class Screen { Start, Files }

/**
 * App entry point.
 *
 * Starts on the Metro Start screen; tapping the file browser tile transitions to
 * the Metroversal file browser.
 *
 * @param windowControls drives the host window from the app's own caption bar
 */
@Composable
fun App(windowControls: WindowControls = WindowControls.None) {
    var screen by remember { mutableStateOf(Screen.Start) }
    var filesNav by remember { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                fadeIn(tween(280)).togetherWith(fadeOut(tween(180)))
            },
            label = "screen",
        ) { current ->
            when (current) {
                Screen.Start -> MetroStartScreen(
                    wallpaper = MetroWallpaper.default,
                    onOpenFiles = { nav ->
                        filesNav = nav
                        screen = Screen.Files
                    },
                    windowControls = windowControls,
                )

                Screen.Files -> MetroversalScreen(
                    wallpaper = MetroWallpaper.default,
                    initialNav = filesNav,
                    windowControls = windowControls,
                    onExitToStart = { screen = Screen.Start },
                )
            }
        }
    }
}
