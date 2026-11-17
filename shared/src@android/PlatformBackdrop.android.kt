package org.tetraploid.lumimultiplatform.ui.metro

/** Android 的窗口后面没有桌面，亚克力由应用自己画壁纸。 */
actual val systemBackdropSupported: Boolean get() = false

/** 没有原生合成器，也就没有需要跟随主题的染色。 */
actual fun updateBackdropTheme(isDark: Boolean) = Unit
