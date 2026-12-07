package org.tetraploid.lumimultiplatform

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiStrings
import org.tetraploid.lumimultiplatform.ui.design.LumiTheme
import org.tetraploid.lumimultiplatform.ui.metro.MetroStartScreen
import org.tetraploid.lumimultiplatform.ui.metro.MetroWallpaper
import org.tetraploid.lumimultiplatform.ui.metro.MetroversalScreen
import org.tetraploid.lumimultiplatform.ui.metro.rememberMetroState
import org.tetraploid.lumimultiplatform.ui.metro.updateBackdropTheme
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

    // 状态提升到入口：两个页面共用同一份设置，
    // 否则主题切换只对当前页面生效，切页后又回到旧主题。
    val state = rememberMetroState()

    LumiTheme(
        themeMode = state.themeMode,
        accent = state.accentColor,
        editor = state.editorMetrics,
        language = state.language,
    ) {        // 原生亚克力染色不跟随界面，主题变化后要主动重铺一次。
        // 先读组合局部量再交给副作用：SideEffect 的 lambda 不是组合函数。
        val isDark = LocalLumiColors.current.isDark
        SideEffect { updateBackdropTheme(isDark) }

        // 状态层产生的提示（「已创建 xxx」）用的也是界面语言，
        // 但它不是组合函数、拿不到 CompositionLocal，因此在这里同步一份。
        val strings = LocalLumiStrings.current
        SideEffect { state.useStrings(strings) }

        CompositionLocalProvider(LocalNavigate provides navigate) {
            AnimatedContent(
                targetState = destination,
                transitionSpec = { fadeIn(tween(280)).togetherWith(fadeOut(tween(180))) },
                label = "screen",
            ) { current ->
                when (current) {
                    LumiDestination.Start -> MetroStartScreen(
                        wallpaper = MetroWallpaper.default,
                        state = state,
                    )
                    is LumiDestination.Files -> MetroversalScreen(
                        wallpaper = MetroWallpaper.default,
                        initialNav = current.navPage,
                        state = state,
                    )
                }
            }
        }
    }
}
