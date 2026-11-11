package org.tetraploid.lumimultiplatform.ui.metro

import org.jetbrains.skiko.OS
import org.jetbrains.skiko.hostOs

/**
 * Windows is the only target whose compositor blurs the desktop behind a window.
 *
 * The desktop window asks DWM for an Acrylic backdrop, which only works there, so
 * turning it on elsewhere would leave a transparent window with nothing behind it.
 */
actual val systemBackdropSupported: Boolean = hostOs == OS.Windows
