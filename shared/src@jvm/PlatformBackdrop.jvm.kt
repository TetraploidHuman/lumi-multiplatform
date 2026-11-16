package org.tetraploid.lumimultiplatform.ui.metro

import org.tetraploid.lumimultiplatform.AppWindow

/**
 * 只有 Windows 会去掉原生标题栏、由应用自绘；只有它能在窗口背后合成模糊。
 *
 * 判断收在 [AppWindow.drawsOwnCaption] 里，因为窗口装饰的决策也在那一层。
 */
actual val systemBackdropSupported: Boolean get() = AppWindow.drawsOwnCaption
