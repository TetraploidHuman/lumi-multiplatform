package org.tetraploid.lumimultiplatform.ui.metro

import org.tetraploid.lumimultiplatform.AppWindow
import org.tetraploid.lumimultiplatform.WindowsAcrylic
import org.tetraploid.lumimultiplatform.AcrylicTintDark
import org.tetraploid.lumimultiplatform.AcrylicTintLight

/**
 * 只有 Windows 会去掉原生标题栏、由应用自绘；只有它能在窗口背后合成模糊。
 *
 * 判断收在 [AppWindow.drawsOwnCaption] 里，因为窗口装饰的决策也在那一层。
 */
actual val systemBackdropSupported: Boolean get() = AppWindow.drawsOwnCaption

/** 把深浅色换成对应的亚克力染色，交给 [WindowsAcrylic] 重铺。 */
actual fun updateBackdropTheme(isDark: Boolean) {
    if (!systemBackdropSupported) return
    WindowsAcrylic.setTint(if (isDark) AcrylicTintDark else AcrylicTintLight)
}
