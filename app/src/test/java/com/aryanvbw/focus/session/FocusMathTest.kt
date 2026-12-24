package com.aryanvbw.focus.session

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class FocusMathTest {

    private val today = LocalDate.of(2026, 12, 24)
    private fun minutes(vararg daysAgoWithFocus: Long): (LocalDate) -> Int {
        val set = daysAgoWithFocus.map { today.minusDays(it) }.toSet()
        return { if (it in set) 25 else 0 }
    }

    @Test
    fun `streak counts consecutive days ending today`() {
        assertEquals(3, FocusMath.streak(today, minutes(0, 1, 2)))
        assertEquals(1, FocusMath.streak(today, minutes(0, 2, 3)))
    }

    @Test
    fun `a day without focus yet does not break yesterday's streak`() {
        assertEquals(2, FocusMath.streak(today, minutes(1, 2)))
        assertEquals(0, FocusMath.streak(today, minutes(2, 3)))
        assertEquals(0, FocusMath.streak(today, minutes()))
    }

    @Test
    fun `last days are oldest first and end today`() {
        val days = FocusMath.lastDays(today, 7)
        assertEquals(7, days.size)
        assertEquals(today.minusDays(6), days.first())
        assertEquals(today, days.last())
    }

    @Test
    fun `stored lengths snap to an offered length`() {
        assertEquals(25, FocusMath.nearestLength(25))
        assertEquals(25, FocusMath.nearestLength(30)) // older builds offered 30
        assertEquals(15, FocusMath.nearestLength(5))
        assertEquals(15, FocusMath.nearestLength(20)) // tie goes to the shorter length
        assertEquals(90, FocusMath.nearestLength(180))
        FocusMath.SESSION_LENGTHS.forEach { assertEquals(it, FocusMath.nearestLength(it)) }
    }

    @Test
    fun `clock and duration formats`() {
        assertEquals("25:00", FocusMath.clock(25 * 60_000L))
        assertEquals("00:01", FocusMath.clock(400))
        assertEquals("1:05:00", FocusMath.clock(65 * 60_000L))
        assertEquals("45m", FocusMath.duration(45))
        assertEquals("2h 05m", FocusMath.duration(125))
        assertEquals("0m", FocusMath.duration(0))
    }
}
