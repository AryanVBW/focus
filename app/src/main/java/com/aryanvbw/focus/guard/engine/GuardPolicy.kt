package com.aryanvbw.focus.guard.engine

import com.aryanvbw.focus.guard.rules.GuardMode

enum class ExitReason { BLOCKED, FOCUS_MODE, LIMIT_REACHED, SWIPED_FROM_CHAT }

sealed interface Decision {
    data object Allow : Decision
    data class Exit(val reason: ExitReason) : Decision
}

/** Pure decision table: what to do when a guarded surface is on screen. */
object GuardPolicy {

    fun decide(
        mode: GuardMode,
        focusModeActive: Boolean,
        passActive: Boolean,
        openedFromChat: Boolean,
        swipedAway: Boolean,
        usedTodayMs: Long,
        limitMs: Long,
    ): Decision {
        // Focus Mode is the strict switch: no modes, no passes.
        if (focusModeActive) return Decision.Exit(ExitReason.FOCUS_MODE)
        if (mode == GuardMode.OFF || passActive) return Decision.Allow
        return when (mode) {
            GuardMode.BLOCK -> Decision.Exit(ExitReason.BLOCKED)
            GuardMode.ALLOW_FROM_CHATS -> when {
                swipedAway -> Decision.Exit(ExitReason.SWIPED_FROM_CHAT)
                openedFromChat -> Decision.Allow
                else -> Decision.Exit(ExitReason.BLOCKED)
            }
            GuardMode.LIMIT ->
                if (usedTodayMs < limitMs) Decision.Allow else Decision.Exit(ExitReason.LIMIT_REACHED)
            GuardMode.OFF -> Decision.Allow
        }
    }
}

/**
 * Counts continuous scrolling per app for the doom-scroll nudge. Gaps longer than
 * [idleGapMs] do not count; a gap longer than [resetAfterMs] starts a new session.
 */
class ScrollSessionTracker(
    private val idleGapMs: Long = 20_000,
    private val resetAfterMs: Long = 3 * 60_000,
) {
    private class Session(var activeMs: Long = 0, var lastScrollAt: Long = NONE, var nextNudgeAtMs: Long = -1)

    private val sessions = HashMap<String, Session>()

    /** Records one scroll event. Returns true when the nudge should be shown now. */
    fun onScroll(packageName: String, now: Long, thresholdMs: Long): Boolean {
        if (thresholdMs <= 0) return false
        val s = sessions.getOrPut(packageName) { Session() }
        if (s.lastScrollAt != NONE) {
            val gap = now - s.lastScrollAt
            if (gap > resetAfterMs) {
                s.activeMs = 0
                s.nextNudgeAtMs = -1
            } else if (gap in 1..idleGapMs) {
                s.activeMs += gap
            }
        }
        s.lastScrollAt = now
        if (s.nextNudgeAtMs < 0) s.nextNudgeAtMs = thresholdMs
        if (s.activeMs >= s.nextNudgeAtMs) {
            s.nextNudgeAtMs = Long.MAX_VALUE // wait for the user's answer
            return true
        }
        return false
    }

    fun activeMinutes(packageName: String): Int = ((sessions[packageName]?.activeMs ?: 0) / 60_000).toInt()

    /** User chose "keep scrolling": nudge again after [extraMs] more of scrolling. */
    fun snooze(packageName: String, extraMs: Long) {
        sessions[packageName]?.let { it.nextNudgeAtMs = it.activeMs + extraMs }
    }

    fun reset(packageName: String) {
        sessions.remove(packageName)
    }

    private companion object {
        const val NONE = Long.MIN_VALUE
    }
}
