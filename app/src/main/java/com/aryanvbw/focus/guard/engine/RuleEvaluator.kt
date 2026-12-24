package com.aryanvbw.focus.guard.engine

import com.aryanvbw.focus.guard.rules.Matcher
import com.aryanvbw.focus.guard.rules.Region
import com.aryanvbw.focus.guard.tree.UiNode
import com.aryanvbw.focus.guard.tree.UiTree

/**
 * One evaluation pass over one screen. Platform lookups are cached, so several rules that
 * share a selector cost a single IPC round trip. Create a new scope for every pass: the
 * screen changes between passes.
 */
class EvalScope(
    val tree: UiTree,
    /** Class name from the package's last TYPE_WINDOW_STATE_CHANGED event, if any. */
    val windowClass: String? = null,
    /** Lower-cased address-bar text when the foreground app is a browser. */
    val url: String? = null,
    private val maxWalkNodes: Int = 1500,
    private val maxWalkDepth: Int = 60,
) {
    private val byViewId = HashMap<String, List<UiNode>>()
    private val byText = HashMap<String, List<UiNode>>()
    private var walked: List<UiNode>? = null

    fun viewId(id: String): List<UiNode> = byViewId.getOrPut(id) { tree.findByViewId(id) }
    fun text(value: String): List<UiNode> = byText.getOrPut(value.lowercase()) { tree.findByText(value) }

    /** Visible nodes, breadth-first, bounded so a huge feed cannot stall the service. */
    fun walk(): List<UiNode> = walked ?: run {
        val out = ArrayList<UiNode>()
        val queue = ArrayDeque<Pair<UiNode, Int>>()
        tree.root()?.let { queue.addLast(it to 0) }
        while (queue.isNotEmpty() && out.size < maxWalkNodes) {
            val (node, depth) = queue.removeFirst()
            if (!node.isVisibleToUser) continue
            out.add(node)
            if (depth >= maxWalkDepth) continue
            for (i in 0 until node.childCount) node.child(i)?.let { queue.addLast(it to depth + 1) }
        }
        out.also { walked = it }
    }
}

object RuleEvaluator {

    fun matches(m: Matcher, scope: EvalScope): Boolean = when (m) {
        is Matcher.AllOf -> m.items.all { matches(it, scope) }
        is Matcher.AnyOf -> m.items.any { matches(it, scope) }
        is Matcher.Not -> !matches(m.item, scope)
        is Matcher.Always -> true
        is Matcher.Window -> scope.windowClass != null && scope.windowClass in m.classNames
        is Matcher.Url -> scope.url != null && m.patterns.any { it in scope.url }
        is Matcher.ViewId, is Matcher.Tag, is Matcher.Text -> findNodes(m, scope, limit = 1).isNotEmpty()
    }

    /** Nodes matched by a leaf matcher. Composite matchers return nothing. */
    fun findNodes(m: Matcher, scope: EvalScope, limit: Int = Int.MAX_VALUE): List<UiNode> {
        val screen = scope.tree.screen
        val out = ArrayList<UiNode>()
        fun take(candidates: Sequence<UiNode>) {
            for (n in candidates) {
                out.add(n)
                if (out.size >= limit) return
            }
        }
        when (m) {
            is Matcher.ViewId -> take(m.ids.asSequence().flatMap { scope.viewId(it).asSequence() }.filter {
                it.isVisibleToUser && areaOk(it, screen, m.minArea) && regionOk(it, screen, m.region) &&
                    selectedOk(it, m.selected)
            })
            is Matcher.Tag -> take(scope.walk().asSequence().filter { n ->
                val id = n.viewId ?: return@filter false
                val bare = id.substringAfter(":id/")
                m.names.any { it == bare || it == id } && areaOk(n, screen, m.minArea) && selectedOk(n, m.selected)
            })
            is Matcher.Text -> take(m.values.asSequence().flatMap { v ->
                scope.text(v).asSequence().filter { n -> n.isVisibleToUser && textOk(n, v, m.exact) }
            }.filter {
                (m.clickable == null || it.isClickable == m.clickable) &&
                    areaOk(it, screen, m.minArea) && regionOk(it, screen, m.region) && selectedOk(it, m.selected)
            })
            else -> Unit
        }
        return out
    }

    private fun textOk(n: UiNode, value: String, exact: Boolean): Boolean {
        val fields = listOfNotNull(n.text, n.contentDescription)
        return if (exact) fields.any { it.trim().equals(value, ignoreCase = true) }
        else fields.any { it.contains(value, ignoreCase = true) }
    }

    private fun areaOk(n: UiNode, screen: com.aryanvbw.focus.guard.tree.Bounds, minArea: Float): Boolean {
        if (minArea <= 0f || screen.area <= 0L) return true
        return n.bounds.area.toDouble() / screen.area.toDouble() >= minArea
    }

    private fun regionOk(n: UiNode, screen: com.aryanvbw.focus.guard.tree.Bounds, region: Region): Boolean {
        if (region == Region.ANY || screen.height <= 0) return true
        val y = n.bounds.centerY
        return when (region) {
            Region.TOP -> y <= screen.top + screen.height * 0.3
            Region.BOTTOM -> y >= screen.top + screen.height * 0.75
            Region.ANY -> true
        }
    }

    /** Tabs often report selection on a wrapper, so accept the node or its two nearest ancestors. */
    private fun selectedOk(n: UiNode, wanted: Boolean?): Boolean {
        if (wanted == null) return true
        var cur: UiNode? = n
        var hops = 0
        var selected = false
        while (cur != null && hops <= 2) {
            if (cur.isSelected) { selected = true; break }
            cur = cur.parent()
            hops++
        }
        return selected == wanted
    }

    /** Taps the first visible node matched by [target], or its nearest clickable ancestor. */
    fun click(target: Matcher, scope: EvalScope): Boolean {
        for (node in findNodes(target, scope, limit = 3)) {
            var cur: UiNode? = node
            var hops = 0
            while (cur != null && hops <= 4) {
                if (cur.isClickable && cur.click()) return true
                cur = cur.parent()
                hops++
            }
        }
        return false
    }

    /** First non-blank address-bar text found by any of the [urlBar] selectors. */
    fun readUrl(urlBar: List<Matcher>, scope: EvalScope): String? {
        for (m in urlBar) {
            val text = findNodes(m, scope, limit = 1).firstOrNull()?.let { it.text ?: it.contentDescription }
            if (!text.isNullOrBlank()) return text.trim().lowercase()
        }
        return null
    }
}
