package com.aryanvbw.focus.session

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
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
    fun `focus time is split across local days`() {
        val zone = ZoneId.of("Asia/Kolkata")
        fun at(day: Int, hour: Int, minute: Int) =
            LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

        // Within one day.
        assertEquals(mapOf(today to 90 * 60_000L), FocusMath.splitByDay(at(24, 10, 0), at(24, 11, 30), zone))
        // Across midnight: each side counts on its own day.
        assertEquals(
            mapOf(today.minusDays(1) to 30 * 60_000L, today to 15 * 60_000L),
            FocusMath.splitByDay(at(23, 23, 30), at(24, 0, 15), zone),
        )
        // Nothing to count, or a clock that moved backwards.
        assertEquals(emptyMap<LocalDate, Long>(), FocusMath.splitByDay(at(24, 10, 0), at(24, 10, 0), zone))
        assertEquals(emptyMap<LocalDate, Long>(), FocusMath.splitByDay(at(24, 10, 0), at(24, 9, 0), zone))
    }

    @Test
    fun `duration format`() {
        assertEquals("45m", FocusMath.duration(45))
        assertEquals("2h 05m", FocusMath.duration(125))
        assertEquals("0m", FocusMath.duration(0))
    }
}
