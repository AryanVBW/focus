package com.aryanvbw.focus.privacy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockSessionTest {

    private val grace = AppLock.GRACE_MS

    @Test
    fun `a new process starts locked`() {
        assertTrue(AppLock.Session().onForeground(now = 1_000))
    }

    @Test
    fun `a quick return stays unlocked, a long absence locks`() {
        val s = AppLock.Session().apply { unlock() }
        s.onLeft(now = 0)
        assertFalse(s.onForeground(now = grace - 1))
        s.onLeft(now = 100_000)
        assertTrue(s.onForeground(now = 100_000 + grace + 1))
    }

    @Test
    fun `leaving the lock screen and coming back quickly still asks`() {
        val s = AppLock.Session().apply { unlock() }
        s.onLeft(now = 0)                                  // left while unlocked
        assertTrue(s.onForeground(now = grace + 5_000))   // back after the grace: locked
        s.onLeft(now = grace + 6_000)                     // prompt cancelled, user presses Home
        assertTrue(s.onForeground(now = grace + 7_000))   // must not open without the prompt
    }

    @Test
    fun `a rotation long after a quick return does not lock`() {
        val s = AppLock.Session().apply { unlock() }
        s.onLeft(now = 0)
        assertFalse(s.onForeground(now = 10_000))  // came back in time
        assertFalse(s.onForeground(now = 40_000))  // recreated by a rotation; never left
    }

    @Test
    fun `only a successful prompt unlocks`() {
        val s = AppLock.Session()
        assertTrue(s.onForeground(now = 0))
        s.onLeft(now = 1)
        assertTrue(s.onForeground(now = 2))
        s.unlock()
        assertFalse(s.onForeground(now = 3))
    }
}
