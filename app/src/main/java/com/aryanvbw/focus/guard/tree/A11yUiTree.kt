package com.aryanvbw.focus.guard.tree

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** [UiNode] backed by a live [AccessibilityNodeInfo]. Values are read lazily and cached. */
class A11yUiNode(private val info: AccessibilityNodeInfo) : UiNode {
    override val viewId: String? by lazy { info.viewIdResourceName }
    override val text: String? by lazy { info.text?.toString() }
    override val contentDescription: String? by lazy { info.contentDescription?.toString() }
    override val className: String? by lazy { info.className?.toString() }
    override val isSelected: Boolean get() = info.isSelected
    override val isClickable: Boolean get() = info.isClickable
    override val isVisibleToUser: Boolean get() = info.isVisibleToUser
    override val bounds: Bounds by lazy {
        val r = Rect()
        info.getBoundsInScreen(r)
        Bounds(r.left, r.top, r.right, r.bottom)
    }
    override val childCount: Int get() = info.childCount
    override fun child(index: Int): UiNode? = info.getChild(index)?.let(::A11yUiNode)
    override fun parent(): UiNode? = info.parent?.let(::A11yUiNode)
    override fun click(): Boolean = info.performAction(AccessibilityNodeInfo.ACTION_CLICK)
}

/** [UiTree] over the root of the active window. */
class A11yUiTree(private val rootInfo: AccessibilityNodeInfo) : UiTree {
    override val packageName: String? = rootInfo.packageName?.toString()
    private val rootNode = A11yUiNode(rootInfo)
    override val screen: Bounds get() = rootNode.bounds
    override fun root(): UiNode = rootNode

    override fun findByViewId(fullyQualifiedId: String): List<UiNode> =
        runCatching { rootInfo.findAccessibilityNodeInfosByViewId(fullyQualifiedId) }
            .getOrNull().orEmpty().map(::A11yUiNode)

    override fun findByText(text: String): List<UiNode> =
        runCatching { rootInfo.findAccessibilityNodeInfosByText(text) }
            .getOrNull().orEmpty().map(::A11yUiNode)
}
