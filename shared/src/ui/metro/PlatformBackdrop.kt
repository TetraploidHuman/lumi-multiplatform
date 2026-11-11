package org.tetraploid.lumimultiplatform.ui.metro

/**
 * Whether the operating system can blur the desktop behind the window.
 *
 * When this is true the window is transparent and the system compositor draws a real
 * Acrylic backdrop underneath it, so the app must leave the areas it wants blurred
 * unpainted. When it is false no such compositor exists and the app draws its own
 * wallpaper image and blurs that instead.
 */
expect val systemBackdropSupported: Boolean
