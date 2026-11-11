package org.tetraploid.lumimultiplatform

/**
 * Window commands the app's own caption bar can issue.
 *
 * A transparent Windows window cannot keep its native title bar, so the UI draws one and
 * must drive the real window itself. Compose Desktop has no title-bar API, only
 * `UndecoratedWindowDecoration` for resize borders, so moving is done the same way that
 * decoration does it: track the pointer and reposition the window from a fixed origin.
 */
interface WindowControls {
    fun minimize()
    fun toggleMaximize()
    fun close()

    /** Records the window's current position as the origin of a drag. */
    fun beginMove()

    /**
     * Places the window at `origin + (pointer - pointerAtDragStart)`.
     *
     * [dx] and [dy] are the cursor's total travel in screen pixels since the drag began.
     */
    fun moveBy(dx: Float, dy: Float)

    /** The cursor's position in screen pixels, or null when unavailable. */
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
