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

/** 顶层页面。 */
private sealed interface Screen {
    /** 开始屏幕。 */
    data object Start : Screen

    /** 文件浏览器，[navLabel] 是进入时要定位的侧栏条目。 */
    data class Files(val navLabel: String? = null) : Screen
}

/**
 * 应用入口。
 *
 * 从 Metro 开始屏幕启动；点击文件资源管理器图块后淡入 Metroversal 文件浏览器。
 */
@Composable
fun App() {
    var screen by remember { mutableStateOf<Screen>(Screen.Start) }

    AnimatedContent(
        targetState = screen,
        transitionSpec = { fadeIn(tween(280)).togetherWith(fadeOut(tween(180))) },
        label = "screen",
    ) { current ->
        when (current) {
            Screen.Start -> MetroStartScreen(
                wallpaper = MetroWallpaper.default,
                onOpenFiles = { navLabel -> screen = Screen.Files(navLabel) },
            )

            is Screen.Files -> MetroversalScreen(
                wallpaper = MetroWallpaper.default,
                initialNav = current.navLabel,
                onExitToStart = { screen = Screen.Start },
            )
        }
    }
}
