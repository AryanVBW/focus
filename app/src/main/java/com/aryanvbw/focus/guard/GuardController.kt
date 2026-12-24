package com.aryanvbw.focus.guard

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.aryanvbw.focus.guard.engine.Decision
import com.aryanvbw.focus.guard.engine.EvalScope
import com.aryanvbw.focus.guard.engine.ExitReason
import com.aryanvbw.focus.guard.engine.GuardPolicy
import com.aryanvbw.focus.guard.engine.RuleEvaluator
import com.aryanvbw.focus.guard.engine.ScrollSessionTracker
import com.aryanvbw.focus.guard.rules.ExitAction
import com.aryanvbw.focus.guard.rules.ExitStep
import com.aryanvbw.focus.guard.rules.Matcher
import com.aryanvbw.focus.guard.rules.GuardMode
import com.aryanvbw.focus.guard.rules.GuardRuleSet
import com.aryanvbw.focus.guard.rules.SurfaceRule
import com.aryanvbw.focus.guard.tree.A11yUiTree
import com.aryanvbw.focus.session.FocusState
import kotlin.math.max

/**
 * Watches supported apps for distracting surfaces (Reels, Shorts, Stories, Status, ...) and
 * walks the user back out of them. Detection, policy and exit steps all run on one worker
 * thread; every piece of mutable state below is confined to it.
 */
class GuardController(
    private val service: AccessibilityService,
    private val rules: GuardRuleSet,
    private val settings: GuardSettings,
    private val focusState: FocusState,
    private val onBlocked: (packageName: String, rule: SurfaceRule, reason: ExitReason) -> Unit,
) {
    private val ownPackage = service.packageName
    private val thread = HandlerThread("focus-guard").apply { start() }
    private val worker = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())
    private val feedback = GuardFeedback(service)
    private val screenArea: Long = service.resources.displayMetrics.let { it.widthPixels.toLong() * it.heightPixels }

    private val windowClass = HashMap<String, String>()
    private val pending = HashMap<String, Runnable>()
    private val ticks = HashMap<String, Runnable>()
    private val lastEvalAt = HashMap<String, Long>()
    private val interactedAt = HashMap<String, Long>()
    private val visits = HashMap<String, Visit>()
    private val endedVisits = HashMap<String, EndedVisit>()
    private val lastChatScreenAt = HashMap<String, Long>()
    private val nonChatSince = HashMap<String, Long>()
    private val suppressUntil = HashMap<String, Long>()
    private val recentExits = HashMap<String, ArrayDeque<Long>>()
    private val pendingUsage = HashMap<String, Long>()
    private val scroll = ScrollSessionTracker()
    private var incident: Incident? = null
    private var lastUsageFlush = 0L

    /** Apps closed as a whole; read on the main thread by [handles]. */
    @Volatile
    private var blockedApps: Set<String> = settings.blockedApps
    private val appRules = HashMap<String, SurfaceRule>()
    private val prefsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == GuardSettings.KEY_BLOCKED_APPS) blockedApps = settings.blockedApps
    }

    init {
        settings.prefs.registerOnSharedPreferenceChangeListener(prefsListener)
    }

    /** Packages with an allowed "from chat" visit; read on the main thread for swipe detection. */
    @Volatile
    private var chatVisitPackages: Set<String> = emptySet()

    private class Visit(val rule: SurfaceRule, val startedAt: Long, val openedFromChat: Boolean) {
        var lastTickAt = startedAt
        var missingSince = 0L
        var swiped = false
    }

    /** What an allowed visit had earned, kept briefly so an interruption doesn't reset it. */
    private class EndedVisit(val ruleId: String, val openedFromChat: Boolean, val swiped: Boolean, val endedAt: Long)

    private class Incident(val pkg: String, val rule: SurfaceRule) {
        var step = 0
        var escalated = false
    }

    fun handles(packageName: String): Boolean = rules.watches(packageName) || packageName in blockedApps

    /** Main thread. Copies what it needs out of [event], which is recycled after this returns. */
    fun onEvent(event: AccessibilityEvent, packageName: String) {
        if (packageName == ownPackage) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val cls = event.className?.toString()
                worker.post {
                    if (cls != null && !cls.startsWith("android.widget.") && !cls.startsWith("android.view.")) {
                        windowClass[packageName] = cls
                    }
                    interactedAt[packageName] = now()
                    schedule(packageName, INTERACTION_DELAY_MS)
                }
            }
            AccessibilityEvent.TYPE_VIEW_CLICKED -> worker.post {
                interactedAt[packageName] = now()
                schedule(packageName, INTERACTION_DELAY_MS)
            }
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                val largeSource = packageName in chatVisitPackages && sourceIsLarge(event)
                worker.post {
                    interactedAt[packageName] = now()
                    onScrolled(packageName, largeSource)
                    schedule(packageName, CONTENT_CHANGE_DELAY_MS)
                }
            }
            else -> worker.post { schedule(packageName, CONTENT_CHANGE_DELAY_MS) }
        }
    }

    /** Starts a pass for [packageName] if one is left today. Safe to call from any thread. */
    fun grantPass(packageName: String) {
        worker.post {
            val until = settings.grantPass(packageName, now())
            val msg = if (until != null) "Pass on for ${settings.passMinutes} min" else "No passes left today"
            main.post { feedback.toast(msg) }
        }
    }

    /** Answer from the scroll nudge screen. */
    fun onNudgeAnswer(packageName: String, keepScrolling: Boolean) {
        worker.post {
            if (keepScrolling) scroll.snooze(packageName, NUDGE_SNOOZE_MS) else scroll.reset(packageName)
        }
    }

    fun shutdown() {
        settings.prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        worker.post { flushUsage(now(), force = true) }
        thread.quitSafely()
        main.post { feedback.dismiss() }
    }

    // ---------------------------------------------------------------- worker thread

    /**
     * Coalesces events into at most one pending evaluation per app. Right after the user taps,
     * scrolls or changes screen, evaluations run quickly; during passive playback (a video
     * emitting progress updates) they back off to save battery.
     */
    private fun schedule(pkg: String, delayMs: Long) {
        if (pending.containsKey(pkg)) return
        val now = now()
        val active = now - (interactedAt[pkg] ?: 0L) < ACTIVE_WINDOW_MS || visits.containsKey(pkg)
        val minInterval = if (active) MIN_EVAL_INTERVAL_MS else IDLE_EVAL_INTERVAL_MS
        val sinceLast = now - (lastEvalAt[pkg] ?: 0L)
        val wait = max(delayMs, minInterval - sinceLast).coerceAtLeast(0L)
        val r = Runnable {
            pending.remove(pkg)
            safely { evaluate(pkg) }
        }
        pending[pkg] = r
        worker.postDelayed(r, wait)
    }

    private fun evaluate(pkg: String) {
        val now = now()
        lastEvalAt[pkg] = now
        if (incident != null || now < (suppressUntil[pkg] ?: 0L)) return

        focusState.finalizeIfEnded(now)
        val focus = focusState.isActive(now)
        if (!settings.guardEnabled && !focus) {
            if (visits.isNotEmpty()) {
                visits.clear()
                publishChatVisits()
            }
            return
        }

        val root = runCatching { service.rootInActiveWindow }.getOrNull()
        if (root == null) {
            if (debug) Log.d(TAG, "eval $pkg: no active window")
            return
        }
        val tree = A11yUiTree(root)
        val fg = tree.packageName ?: return
        if (fg == ownPackage) return
        // Only one app is in front: visits in any other app are over.
        if (visits.keys.any { it != fg }) visits.keys.filter { it != fg }.forEach { endVisit(it, now, force = true) }
        if (fg != pkg && !handles(fg)) return

        // Whole apps on the Apps list: always, or only during Focus Mode.
        if (fg in blockedApps && (focus || !settings.blockAppsOnlyInFocus)) {
            if (focus || !settings.isPassActive(fg, now)) {
                visits.remove(fg)
                startIncident(fg, appRule(fg), if (focus) ExitReason.FOCUS_MODE else ExitReason.BLOCKED)
            }
            return
        }

        val app = rules.appsByPackage[fg]
        val candidates = app?.surfaces ?: if (fg in rules.browsersByPackage) rules.webRules else return
        val scope = scopeFor(tree, fg)

        val hit = candidates.firstOrNull { rule ->
            (focus || settings.mode(rule) != GuardMode.OFF) && RuleEvaluator.matches(rule.detect, scope)
        }
        if (hit == null) {
            endVisit(fg, now, force = false)
            val chat = app?.chatContext
            if (app != null && chat != null && app.surfaces.any { settings.mode(it) == GuardMode.ALLOW_FROM_CHATS }) {
                // Remember whether the screen before the surface was a chat, so leaving a chat and
                // opening the Reels tab is not mistaken for "opened from a chat". A non-chat screen
                // must last NON_CHAT_CONFIRM_MS: the frames of the chat-to-player transition don't count.
                if (RuleEvaluator.matches(chat, scope)) {
                    lastChatScreenAt[fg] = now
                    nonChatSince.remove(fg)
                } else {
                    val since = nonChatSince.getOrPut(fg) { now }
                    if (now - since >= NON_CHAT_CONFIRM_MS) lastChatScreenAt.remove(fg)
                }
            }
            return
        }

        val visit = visitFor(fg, hit, now)
        val mode = settings.mode(hit)
        val decision = GuardPolicy.decide(
            mode = mode,
            focusModeActive = focus,
            passActive = settings.isPassActive(fg, now),
            openedFromChat = visit.openedFromChat,
            swipedAway = visit.swiped,
            usedTodayMs = settings.usedTodayMs(hit.id, now) + (pendingUsage[hit.id] ?: 0L),
            limitMs = settings.limitMinutes(hit.id) * 60_000L,
        )
        if (debug) Log.d(TAG, "eval ${hit.id}: $decision mode=$mode used=${settings.usedTodayMs(hit.id, now)}+${pendingUsage[hit.id] ?: 0}ms visitAge=${now - visit.startedAt}ms")
        when (decision) {
            is Decision.Allow -> {
                accrue(visit, now)
                scheduleTick(fg)
            }
            is Decision.Exit -> {
                accrue(visit, now)
                flushUsage(now, force = true)
                visits.remove(fg)
                endedVisits.remove(fg)
                publishChatVisits()
                startIncident(fg, hit, decision.reason)
            }
        }
    }

    private fun scopeFor(tree: A11yUiTree, pkg: String): EvalScope {
        val browser = rules.browsersByPackage[pkg]
        val url = browser?.let { RuleEvaluator.readUrl(it.urlBar, EvalScope(tree)) }
        return EvalScope(tree, windowClass[pkg], url)
    }

    private fun visitFor(pkg: String, rule: SurfaceRule, now: Long): Visit {
        visits[pkg]?.let {
            val stale = it.missingSince != 0L && now - it.missingSince >= VISIT_GRACE_MS
            if (it.rule.id == rule.id && !stale) {
                it.missingSince = 0L
                return it
            }
        }
        // Coming back to the same surface soon after an interruption (Recents, the share sheet,
        // a call) resumes the old visit's state instead of judging it afresh.
        val resumed = endedVisits.remove(pkg)?.takeIf { it.ruleId == rule.id && now - it.endedAt < RESUME_WINDOW_MS }
        val fromChat = resumed?.openedFromChat ?: (now - (lastChatScreenAt[pkg] ?: 0L) < CHAT_CONTEXT_TTL_MS)
        nonChatSince.remove(pkg)
        return Visit(rule, now, fromChat).also {
            it.swiped = resumed?.swiped ?: false
            visits[pkg] = it
            publishChatVisits()
        }
    }

    /** Ends the visit once the surface has been gone for [VISIT_GRACE_MS] (or at once if [force]). */
    private fun endVisit(pkg: String, now: Long, force: Boolean) {
        val v = visits[pkg] ?: return
        if (debug) Log.d(TAG, "endVisit $pkg ${v.rule.id} force=$force missingFor=${if (v.missingSince == 0L) 0 else now - v.missingSince}ms")
        if (!force) {
            if (v.missingSince == 0L) {
                v.missingSince = now
                return
            }
            if (now - v.missingSince < VISIT_GRACE_MS) return
        }
        visits.remove(pkg)
        endedVisits[pkg] = EndedVisit(v.rule.id, v.openedFromChat, v.swiped, now)
        publishChatVisits()
        flushUsage(now, force = true)
    }

    private fun publishChatVisits() {
        chatVisitPackages = visits.filterValues { it.openedFromChat && !it.swiped }.keys.toSet()
    }

    private fun accrue(v: Visit, now: Long) {
        val delta = (now - v.lastTickAt).coerceIn(0L, MAX_TICK_MS)
        v.lastTickAt = now
        if (delta > 0) pendingUsage[v.rule.id] = (pendingUsage[v.rule.id] ?: 0L) + delta
        flushUsage(now, force = false)
    }

    private fun flushUsage(now: Long, force: Boolean) {
        if (pendingUsage.isEmpty() || (!force && now - lastUsageFlush < USAGE_FLUSH_MS)) return
        for ((id, ms) in pendingUsage) settings.addUsage(id, ms, now)
        pendingUsage.clear()
        lastUsageFlush = now
    }

    /** Re-checks an allowed visit even when the app sends no events, so time limits bite on time. */
    private fun scheduleTick(pkg: String) {
        if (ticks.containsKey(pkg)) return
        val r = Runnable {
            ticks.remove(pkg)
            if (visits.containsKey(pkg)) safely { evaluate(pkg) }
        }
        ticks[pkg] = r
        worker.postDelayed(r, TICK_MS)
    }

    private fun onScrolled(pkg: String, largeSource: Boolean) {
        val now = now()
        val v = visits[pkg]
        if (largeSource && v != null && v.openedFromChat && !v.swiped && now - v.startedAt > SWIPE_IGNORE_MS) {
            // Swiped past the reel a friend sent: that is the start of the feed, so leave.
            v.swiped = true
            publishChatVisits()
            pending.remove(pkg)?.let { worker.removeCallbacks(it) }
            safely { evaluate(pkg) }
            return
        }
        val app = rules.appsByPackage[pkg] ?: return
        if (!app.scrollNudge || !settings.guardEnabled) return
        if (scroll.onScroll(pkg, now, settings.nudgeMinutes * 60_000L)) {
            val minutes = scroll.activeMinutes(pkg)
            main.post { feedback.showNudge(pkg, app.name, minutes) }
        }
    }

    private fun startIncident(pkg: String, rule: SurfaceRule, reason: ExitReason) {
        val now = now()
        val recent = recentExits.getOrPut(rule.id) { ArrayDeque() }
        while (recent.isNotEmpty() && now - recent.first() > LOOP_WINDOW_MS) recent.removeFirst()
        recent.addLast(now)
        if (recent.size >= LOOP_MAX_EXITS) {
            // The app keeps putting the user back on the surface, or the exit steps no longer
            // work after an app update. Leave the app instead of fighting it.
            recent.clear()
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            suppressUntil[pkg] = now + LOOP_SUPPRESS_MS
            main.post { feedback.toast("Focus closed ${rule.appName} to keep you out of ${rule.title}") }
            Log.w(TAG, "Loop guard tripped for ${rule.id}")
            return
        }

        val inc = Incident(pkg, rule)
        incident = inc
        Log.i(TAG, "Exit ${rule.id} ($reason), ${now - (interactedAt[pkg] ?: now)} ms after the last tap or scroll")
        settings.recordBlock(now)
        runCatching { onBlocked(pkg, rule, reason) }
        if (settings.showFeedback) {
            val passesLeft = settings.passesLeftToday(now)
            val offerPass = reason != ExitReason.FOCUS_MODE && passesLeft > 0
            val wholeApp = rule.kind == KIND_APP
            val title = when {
                reason == ExitReason.LIMIT_REACHED -> "Daily ${rule.title} limit reached"
                reason == ExitReason.SWIPED_FROM_CHAT -> "Only the one from your chat"
                wholeApp && reason == ExitReason.FOCUS_MODE -> "${rule.appName} is paused for Focus Mode"
                wholeApp -> "${rule.appName} is blocked"
                reason == ExitReason.FOCUS_MODE -> "${rule.title} blocked · Focus Mode"
                else -> "${rule.title} blocked"
            }
            val subtitle = "${rule.appName} · ${settings.blockedToday(now)} blocked today"
            val action = if (offerPass) "${settings.passMinutes}-min pass ($passesLeft left)" else null
            main.post { feedback.showBlocked(title, subtitle, action) { grantPass(pkg) } }
        }
        if (settings.haptics) main.post { feedback.tick() }
        advance(inc)
    }

    /** Runs the rule's exit steps one at a time, checking after each whether the surface is gone. */
    private fun advance(inc: Incident) {
        if (incident !== inc) return
        val root = runCatching { service.rootInActiveWindow }.getOrNull()
        val tree = root?.let(::A11yUiTree)
        if (tree == null || tree.packageName != inc.pkg) {
            finish(inc)
            return
        }
        val scope = scopeFor(tree, inc.pkg)
        if (!RuleEvaluator.matches(inc.rule.detect, scope)) {
            finish(inc)
            return
        }
        val steps = inc.rule.exit
        while (inc.step < steps.size) {
            val step = steps[inc.step++]
            if (step.condition != null && !RuleEvaluator.matches(step.condition, scope)) continue
            val acted = when (step.action) {
                ExitAction.BACK -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                ExitAction.HOME -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                ExitAction.CLICK -> step.target?.let { RuleEvaluator.click(it, scope) } ?: false
            }
            if (acted) {
                worker.postDelayed({ safely { advance(inc) } }, VERIFY_DELAY_MS)
                return
            }
        }
        if (!inc.escalated) {
            inc.escalated = true
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            worker.postDelayed({ safely { advance(inc) } }, VERIFY_DELAY_MS)
        } else {
            finish(inc)
        }
    }

    private fun finish(inc: Incident) {
        if (incident === inc) incident = null
        suppressUntil[inc.pkg] = max(suppressUntil[inc.pkg] ?: 0L, now() + POST_EXIT_COOLDOWN_MS)
    }

    /** A rule for closing [pkg] as a whole; its label comes from the package manager. */
    private fun appRule(pkg: String): SurfaceRule = appRules.getOrPut(pkg) {
        val label = runCatching {
            val pm = service.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))
        SurfaceRule(
            id = "app:$pkg", packageName = pkg, appName = label, title = label, kind = KIND_APP,
            description = "", defaultMode = GuardMode.BLOCK, supportsChats = false, beta = false,
            detect = Matcher.Always, exit = listOf(ExitStep(ExitAction.HOME)),
        )
    }

    private fun sourceIsLarge(event: AccessibilityEvent): Boolean = runCatching {
        val src = event.source ?: return false
        val r = Rect()
        src.getBoundsInScreen(r)
        r.width().toLong() * r.height() >= screenArea / 2
    }.getOrDefault(false)

    private inline fun safely(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            // A node can disappear mid-lookup; never let that take the service down.
            Log.w(TAG, "Guard step failed: ${e.message}")
            incident?.let { finish(it) }
        }
    }

    private fun now() = System.currentTimeMillis()

    /** Verbose tracing: adb shell setprop log.tag.FocusGuard DEBUG */
    private val debug: Boolean get() = Log.isLoggable(TAG, Log.DEBUG)

    companion object {
        private const val TAG = "FocusGuard"
        const val KIND_APP = "app"
        private const val INTERACTION_DELAY_MS = 50L
        private const val CONTENT_CHANGE_DELAY_MS = 100L
        private const val MIN_EVAL_INTERVAL_MS = 150L
        private const val IDLE_EVAL_INTERVAL_MS = 700L
        private const val ACTIVE_WINDOW_MS = 4_000L
        private const val VERIFY_DELAY_MS = 450L
        private const val POST_EXIT_COOLDOWN_MS = 350L
        private const val VISIT_GRACE_MS = 1_500L
        private const val CHAT_CONTEXT_TTL_MS = 15_000L
        private const val NON_CHAT_CONFIRM_MS = 700L
        private const val RESUME_WINDOW_MS = 60_000L
        private const val SWIPE_IGNORE_MS = 800L
        private const val TICK_MS = 4_000L
        private const val MAX_TICK_MS = 5_000L
        private const val USAGE_FLUSH_MS = 10_000L
        private const val LOOP_WINDOW_MS = 8_000L
        private const val LOOP_MAX_EXITS = 4
        private const val LOOP_SUPPRESS_MS = 2_500L
        private const val NUDGE_SNOOZE_MS = 5 * 60_000L
    }
}
