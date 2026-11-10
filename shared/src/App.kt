package org.tetraploid.lumimultiplatform

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.metro.Metro
import org.tetraploid.lumimultiplatform.ui.metro.MetroStartScreen
import org.tetraploid.lumimultiplatform.ui.metro.MetroWallpaper
import org.tetraploid.lumimultiplatform.ui.metro.MetroversalScreen
import org.tetraploid.lumimultiplatform.ui.metro.NavCollapseStyle

/** Top level destinations. */
private enum class Screen { Start, Files }

/**
 * App entry point.
 *
 * Starts on the Metro Start screen; tapping the file browser tile transitions to
 * the Metroversal file browser. The floating strip in the corner is temporary: it
 * compares the three sidebar collapse animations.
 */
@Composable
fun App() {
    var screen by remember { mutableStateOf(Screen.Start) }
    var collapseStyle by remember { mutableStateOf(NavCollapseStyle.SlideFade) }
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
                )

                Screen.Files -> MetroversalScreen(
                    wallpaper = MetroWallpaper.default,
                    style = collapseStyle,
                    initialNav = filesNav,
                    onExitToStart = { screen = Screen.Start },
                )
            }
        }

        StyleSwitcher(collapseStyle) { collapseStyle = it }
    }
}

/** Floating comparison bar for the collapse animations. */
@Composable
private fun StyleSwitcher(current: NavCollapseStyle, onPick: (NavCollapseStyle) -> Unit) {
    Row(
        modifier = Modifier
            .background(Metro.ChromeBg.copy(alpha = 0.92f))
            .height(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(8.dp))
        Text("Collapse:", style = Metro.MenuText.copy(color = Metro.TextMuted))
        NavCollapseStyle.entries.forEach { style ->
            Spacer(Modifier.width(6.dp))
            val active = style == current
            Box(
                modifier = Modifier
                    .background(if (active) Metro.NavSelected else Metro.TileGlyphBg)
                    .clickable { onPick(style) }
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(
                    text = style.label,
                    style = Metro.MenuText.copy(
                        color = if (active) Metro.TextPrimary else Metro.TextSecondary,
                    ),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
    }
}
