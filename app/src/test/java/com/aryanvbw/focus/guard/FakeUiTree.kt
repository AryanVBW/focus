package com.aryanvbw.focus.guard

import com.aryanvbw.focus.guard.tree.Bounds
import com.aryanvbw.focus.guard.tree.UiNode
import com.aryanvbw.focus.guard.tree.UiTree
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** In-memory node for tests. [clicks] counts performed clicks. */
class FakeUiNode(
    override val viewId: String? = null,
    override val text: String? = null,
    override val contentDescription: String? = null,
    override val className: String? = "android.view.View",
    override val bounds: Bounds = FULL,
    override val isSelected: Boolean = false,
    override val isClickable: Boolean = false,
    override val isVisibleToUser: Boolean = true,
    val children: List<FakeUiNode> = emptyList(),
) : UiNode {
    var parentNode: FakeUiNode? = null
    var clicks = 0

    init {
        children.forEach { it.parentNode = this }
    }

    override val childCount: Int get() = children.size
    override fun child(index: Int): UiNode? = children.getOrNull(index)
    override fun parent(): UiNode? = parentNode
    override fun click(): Boolean {
        clicks++
        return isClickable
    }

    fun all(): Sequence<FakeUiNode> = sequenceOf(this) + children.asSequence().flatMap { it.all() }

    companion object {
        val FULL = Bounds(0, 0, 1080, 2400)
    }
}

class FakeUiTree(private val rootNode: FakeUiNode, override val packageName: String?) : UiTree {
    override val screen: Bounds get() = rootNode.bounds
    override fun root(): UiNode = rootNode
    override fun findByViewId(fullyQualifiedId: String): List<UiNode> =
        rootNode.all().filter { it.viewId == fullyQualifiedId }.toList()

    override fun findByText(text: String): List<UiNode> = rootNode.all().filter {
        it.text?.contains(text, ignoreCase = true) == true ||
            it.contentDescription?.contains(text, ignoreCase = true) == true
    }.toList()

    fun nodes(): Sequence<FakeUiNode> = rootNode.all()

    companion object {
        /** Loads a `uiautomator dump` file. Every dumped node is on screen, so all are visible. */
        fun fromUiAutomator(file: File): FakeUiTree {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val first = doc.documentElement.childElements().first()
            return FakeUiTree(parse(first), first.getAttribute("package").ifBlank { null })
        }

        fun fixture(name: String): FakeUiTree {
            val url = requireNotNull(FakeUiTree::class.java.classLoader!!.getResource("fixtures/$name")) {
                "missing fixture $name"
            }
            return fromUiAutomator(File(url.toURI()))
        }

        private fun parse(e: Element): FakeUiNode {
            val nums = Regex("-?\\d+").findAll(e.getAttribute("bounds")).map { it.value.toInt() }.toList()
            return FakeUiNode(
                viewId = e.getAttribute("resource-id").ifBlank { null },
                text = e.getAttribute("text").ifBlank { null },
                contentDescription = e.getAttribute("content-desc").ifBlank { null },
                className = e.getAttribute("class").ifBlank { null },
                bounds = if (nums.size == 4) Bounds(nums[0], nums[1], nums[2], nums[3]) else Bounds.EMPTY,
                isSelected = e.getAttribute("selected") == "true",
                isClickable = e.getAttribute("clickable") == "true",
                children = e.childElements().filter { it.tagName == "node" }.map(::parse),
            )
        }

        private fun Element.childElements(): List<Element> =
            (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }
    }
}

/** Small DSL for synthetic screens. */
fun n(
    id: String? = null,
    text: String? = null,
    desc: String? = null,
    bounds: Bounds = FakeUiNode.FULL,
    selected: Boolean = false,
    clickable: Boolean = false,
    visible: Boolean = true,
    children: List<FakeUiNode> = emptyList(),
) = FakeUiNode(id, text, desc, "android.view.View", bounds, selected, clickable, visible, children)

fun screen(pkg: String, vararg children: FakeUiNode) = FakeUiTree(n(children = children.toList()), pkg)

/** A bottom-of-screen tab, about 1/5 of the width. */
fun tab(id: String? = null, label: String? = null, index: Int, selected: Boolean = false) =
    n(id = id, desc = label, bounds = Bounds(index * 216, 2250, index * 216 + 216, 2400), selected = selected, clickable = true)
