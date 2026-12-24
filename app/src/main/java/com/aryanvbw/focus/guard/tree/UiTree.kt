package com.aryanvbw.focus.guard.tree

/**
 * Screen rectangle in pixels. Kept free of android.graphics.Rect so the detection
 * engine runs in plain JVM unit tests.
 */
data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val area: Long get() = width.toLong() * height.toLong()
    val centerY: Int get() = top + height / 2

    companion object {
        val EMPTY = Bounds(0, 0, 0, 0)
    }
}

/**
 * Read-only view of one node in another app's window, plus the single action the
 * guard needs (click).
 */
interface UiNode {
    /** Resource name as reported by the platform: "pkg:id/name", or a bare Compose test tag. */
    val viewId: String?
    val text: String?
    val contentDescription: String?
    val className: String?
    val isSelected: Boolean
    val isClickable: Boolean
    val isVisibleToUser: Boolean
    val bounds: Bounds
    val childCount: Int
    fun child(index: Int): UiNode?
    fun parent(): UiNode?
    fun click(): Boolean
}

/** The active window of the foreground app. */
interface UiTree {
    val packageName: String?
    /** Bounds of the window root, used as "the screen" for area and region checks. */
    val screen: Bounds
    fun root(): UiNode?
    /** Platform lookup by fully qualified resource id ("pkg:id/name"). Runs inside the target app. */
    fun findByViewId(fullyQualifiedId: String): List<UiNode>
    /** Platform lookup: case-insensitive containment over text and content description. */
    fun findByText(text: String): List<UiNode>
}
