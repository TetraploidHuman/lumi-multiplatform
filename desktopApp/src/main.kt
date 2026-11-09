package org.tetraploid.lumimultiplatform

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
        App()
    }
}
