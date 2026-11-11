package org.tetraploid.lumimultiplatform

/**
 * Window commands the app's own caption bar can issue.
 *
 * A transparent Windows window cannot keep its native title bar, so the UI draws one and
 * drives the window itself.
 *
 * Dragging is done in the app rather than delegated to the OS. The OS route would give
 * edge snapping for free, but it needs a press routed to a caption hit test, and a
 * transparent Compose window never receives one: `WM_NCHITTEST` is not sent to a layered
 * window, and `WM_LBUTTONDOWN` is consumed by Skiko's input handling before the window
 * procedure sees it.
 */
interface WindowControls {
    fun minimize()
    fun toggleMaximize()
    fun close()

    /** Records the window and pointer positions at the start of a drag. */
    fun beginMove()

    /**
     * Re-places the window from the drag origin, given the cursor's total travel.
     *
     * [dx] and [dy] are measured in physical screen pixels from the drag's start.
     */
    fun moveBy(dx: Float, dy: Float)

    /** The cursor's position in physical screen pixels, or null when unavailable. */
    fun pointerOnScreen(): Pair<Float, Float>?

    companion object {
        /** No-op for hosts without a real window, such as the web build. */
        val None: WindowControls = object : WindowControls {
            override fun minimize() = Unit
            override fun toggleMaximize() = Unit
            override fun close() = Unit
            override fun beginMove() = Unit
            override fun moveBy(dx: Float, dy: Float) = Unit
            override fun pointerOnScreen(): Pair<Float, Float>? = null
        }
    }
}
