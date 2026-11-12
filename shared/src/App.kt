package org.tetraploid.lumimultiplatform

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.tetraploid.lumimultiplatform.ui.metro.MetroStartScreen
import org.tetraploid.lumimultiplatform.ui.metro.MetroWallpaper
import org.tetraploid.lumimultiplatform.ui.metro.MetroversalScreen
import org.tetraploid.lumimultiplatform.ui.navigation.LumiDestination
import org.tetraploid.lumimultiplatform.ui.navigation.LocalNavigate

/**
 * 应用入口：唯一持有页面栈的地方。
 *
 * 导航函数经 [LocalNavigate] 下发，页面内部任何节点都能直接跳转，
 * 因此这里只回答「当前在哪一页」，不再把回调逐层往下传。
 */
@Composable
fun App() {
    var destination by remember { mutableStateOf<LumiDestination>(LumiDestination.Start) }
    val navigate: (LumiDestination) -> Unit = { destination = it }

    CompositionLocalProvider(LocalNavigate provides navigate) {
        AnimatedContent(
            targetState = destination,
            transitionSpec = { fadeIn(tween(280)).togetherWith(fadeOut(tween(180))) },
            label = "screen",
        ) { current ->
            when (current) {
                LumiDestination.Start -> MetroStartScreen(wallpaper = MetroWallpaper.default)
                is LumiDestination.Files -> MetroversalScreen(
                    wallpaper = MetroWallpaper.default,
                    initialNav = current.navLabel,
                )
            }
        }
    }
}
