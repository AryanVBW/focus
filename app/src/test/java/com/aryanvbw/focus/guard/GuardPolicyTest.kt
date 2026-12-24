package com.aryanvbw.focus.guard

import com.aryanvbw.focus.guard.engine.Decision
import com.aryanvbw.focus.guard.engine.ExitReason
import com.aryanvbw.focus.guard.engine.GuardPolicy
import com.aryanvbw.focus.guard.engine.ScrollSessionTracker
import com.aryanvbw.focus.guard.rules.GuardMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardPolicyTest {

    private fun decide(
        mode: GuardMode,
        focus: Boolean = false,
        pass: Boolean = false,
        fromChat: Boolean = false,
        swiped: Boolean = false,
        usedMin: Long = 0,
        limitMin: Long = 10,
    ) = GuardPolicy.decide(mode, focus, pass, fromChat, swiped, usedMin * 60_000, limitMin * 60_000)

    @Test
    fun `block and off do what they say`() {
        assertEquals(Decision.Exit(ExitReason.BLOCKED), decide(GuardMode.BLOCK))
        assertEquals(Decision.Allow, decide(GuardMode.OFF))
    }

    @Test
    fun `focus mode blocks everything and ignores passes`() {
        for (mode in GuardMode.entries) {
            assertEquals(Decision.Exit(ExitReason.FOCUS_MODE), decide(mode, focus = true, pass = true, fromChat = true))
        }
    }

    @Test
    fun `a pass lets the user through outside focus mode`() {
        assertEquals(Decision.Allow, decide(GuardMode.BLOCK, pass = true))
        assertEquals(Decision.Allow, decide(GuardMode.LIMIT, pass = true, usedMin = 99))
    }

    @Test
    fun `chats mode allows the shared item and blocks the swipe after it`() {
        assertEquals(Decision.Allow, decide(GuardMode.ALLOW_FROM_CHATS, fromChat = true))
        assertEquals(Decision.Exit(ExitReason.SWIPED_FROM_CHAT), decide(GuardMode.ALLOW_FROM_CHATS, fromChat = true, swiped = true))
        assertEquals(Decision.Exit(ExitReason.BLOCKED), decide(GuardMode.ALLOW_FROM_CHATS, fromChat = false))
    }

    @Test
    fun `limit mode allows until the budget is spent`() {
        assertEquals(Decision.Allow, decide(GuardMode.LIMIT, usedMin = 9))
        assertEquals(Decision.Exit(ExitReason.LIMIT_REACHED), decide(GuardMode.LIMIT, usedMin = 10))
    }

    // ---------------------------------------------------------------- scroll nudge

    private val min = 60_000L

    /** Scrolls every [stepMs] from [start] until [end] (exclusive); returns the first nudge time. */
    private fun ScrollSessionTracker.scrollFor(pkg: String, start: Long, end: Long, stepMs: Long, threshold: Long): Long? {
        var t = start
        while (t < end) {
            if (onScroll(pkg, t, threshold)) return t
            t += stepMs
        }
        return null
    }

    @Test
    fun `nudge fires after the threshold of continuous scrolling`() {
        val tracker = ScrollSessionTracker()
        val firedAt = tracker.scrollFor("ig", 0, 30 * min, 2_000, 10 * min)
        assertEquals(10 * min, firedAt)
        assertEquals(10, tracker.activeMinutes("ig"))
    }

    @Test
    fun `idle gaps do not count and long breaks reset the session`() {
        val tracker = ScrollSessionTracker(idleGapMs = 20_000, resetAfterMs = 3 * min)
        // 4 minutes of scrolling, a 60 s pause (not counted), 4 more minutes: 8 min active, no nudge at 10.
        assertEquals(null, tracker.scrollFor("ig", 0, 4 * min, 2_000, 10 * min))
        assertEquals(null, tracker.scrollFor("ig", 5 * min, 9 * min, 2_000, 10 * min))
        assertTrue(tracker.activeMinutes("ig") in 7..8)
        // A 5 minute break resets the count.
        assertFalse(tracker.onScroll("ig", 14 * min, 10 * min))
        assertEquals(0, tracker.activeMinutes("ig"))
    }

    @Test
    fun `snooze waits for more scrolling, reset starts over`() {
        val tracker = ScrollSessionTracker()
        val first = tracker.scrollFor("yt", 0, 20 * min, 1_000, 5 * min)!!
        // No second nudge until the user answers.
        assertEquals(null, tracker.scrollFor("yt", first + 1_000, first + 3 * min, 1_000, 5 * min))
        tracker.snooze("yt", 2 * min)
        val second = tracker.scrollFor("yt", first + 3 * min, first + 10 * min, 1_000, 5 * min)!!
        assertTrue(second > first + 3 * min)
        tracker.reset("yt")
        assertEquals(0, tracker.activeMinutes("yt"))
    }

    @Test
    fun `a zero threshold turns the nudge off`() {
        val tracker = ScrollSessionTracker()
        assertEquals(null, tracker.scrollFor("ig", 0, 60 * min, 2_000, 0))
    }
}
