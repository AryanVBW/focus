package com.aryanvbw.focus.guard.rules

/** Where on screen a node must sit for a [Matcher.Text] or [Matcher.ViewId] match. */
enum class Region { ANY, TOP, BOTTOM }

/**
 * Declarative description of "what is on screen". Rules are data (see assets/guard_rules.json)
 * so selectors can be fixed when Instagram or YouTube ship a new layout, without touching code.
 */
sealed interface Matcher {
    /** Fully qualified resource ids, looked up by the platform inside the target app (fast). */
    data class ViewId(
        val ids: List<String>,
        val minArea: Float = 0f,
        val selected: Boolean? = null,
        val region: Region = Region.ANY,
    ) : Matcher

    /** Bare view-id names such as Jetpack Compose test tags; needs a bounded tree walk (slower). */
    data class Tag(
        val names: List<String>,
        val minArea: Float = 0f,
        val selected: Boolean? = null,
    ) : Matcher

    /** Text or content description, case-insensitive. */
    data class Text(
        val values: List<String>,
        val exact: Boolean = false,
        val selected: Boolean? = null,
        val clickable: Boolean? = null,
        val region: Region = Region.ANY,
        val minArea: Float = 0f,
    ) : Matcher

    /** Class name reported by the last window-state change (usually the Activity). */
    data class Window(val classNames: List<String>) : Matcher

    /** Browser address bar contains one of the patterns. */
    data class Url(val patterns: List<String>) : Matcher

    data class AllOf(val items: List<Matcher>) : Matcher
    data class AnyOf(val items: List<Matcher>) : Matcher
    data class Not(val item: Matcher) : Matcher
    data object Always : Matcher
}

enum class ExitAction { BACK, CLICK, HOME }

/** One step of leaving a surface. [condition] gates the step; [target] is what CLICK taps. */
data class ExitStep(
    val action: ExitAction,
    val target: Matcher? = null,
    val condition: Matcher? = null,
)

/** How the user wants a surface handled. */
enum class GuardMode(val key: String) {
    BLOCK("block"),
    /** Allow the item a friend sent in a chat, but block swiping on to the next one. */
    ALLOW_FROM_CHATS("chats"),
    /** Allow up to a daily time budget, then block. */
    LIMIT("limit"),
    OFF("off");

    companion object {
        fun fromKey(key: String?): GuardMode? = entries.firstOrNull { it.key == key }
    }
}

/** One distracting part of one app, e.g. Instagram Reels. */
data class SurfaceRule(
    val id: String,
    /** Package the rule applies to, or [WEB] for rules that apply to every browser. */
    val packageName: String,
    val appName: String,
    val title: String,
    /** Category stored with blocked events: reels, shorts, stories, status, ... */
    val kind: String,
    val description: String,
    val defaultMode: GuardMode,
    val supportsChats: Boolean,
    /** Heuristic, English-only or not yet verified on a device. Shown as "beta" in the UI. */
    val beta: Boolean,
    val detect: Matcher,
    val exit: List<ExitStep>,
) {
    companion object {
        const val WEB = "*web*"
    }
}

data class AppProfile(
    val packageName: String,
    val name: String,
    /** Matches a chat/DM screen; used by [GuardMode.ALLOW_FROM_CHATS]. */
    val chatContext: Matcher?,
    /** Count continuous scrolling in this app toward the doom-scroll nudge. */
    val scrollNudge: Boolean,
    val surfaces: List<SurfaceRule>,
)

data class BrowserProfile(
    val packageName: String,
    val name: String,
    /** Address-bar selectors, tried in order. */
    val urlBar: List<Matcher>,
)

data class GuardRuleSet(
    val version: Int,
    val apps: List<AppProfile>,
    val browsers: List<BrowserProfile>,
    val webRules: List<SurfaceRule>,
) {
    val appsByPackage: Map<String, AppProfile> = apps.associateBy { it.packageName }
    val browsersByPackage: Map<String, BrowserProfile> = browsers.associateBy { it.packageName }
    val allRules: List<SurfaceRule> = apps.flatMap { it.surfaces } + webRules
    private val rulesById: Map<String, SurfaceRule> = allRules.associateBy { it.id }

    fun rule(id: String): SurfaceRule? = rulesById[id]

    /** True when events from [packageName] need the guard at all. */
    fun watches(packageName: String): Boolean =
        packageName in appsByPackage || packageName in browsersByPackage

    companion object {
        val EMPTY = GuardRuleSet(0, emptyList(), emptyList(), emptyList())
    }
}
