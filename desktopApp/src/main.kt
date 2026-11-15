package org.tetraploid.lumimultiplatform

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Lumi Multiplatform",
        state = rememberWindowState(size = DpSize(1174.dp, 832.dp)),
    ) {
        // 标题栏的窗口按钮需要窗口引用，这里在窗口存在之后交进去。
        LaunchedEffect(Unit) {
            AppWindow.attach(window)
        }
        App()
    }
}
