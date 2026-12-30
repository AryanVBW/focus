package com.aryanvbw.focus.session

import android.content.Context
import android.content.SharedPreferences
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The single source of truth for Focus Mode.
 *
 * Focus Mode is a switch (the logo on Home): on until the user turns it off. While on, the guard
 * blocks every surface, closes the apps in Apps to close and offers no passes. The time it is on
 * is added up per local day, for Progress and the streak.
 */
class FocusState(context: Context) {

    val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    val isOn: Boolean get() = prefs.getBoolean(KEY_ON, false)

    /** When Focus Mode was last switched on; [now] if unknown (nothing to count yet). */
    fun onSince(now: Long = System.currentTimeMillis()): Long = prefs.getLong(KEY_SINCE, now)

    fun setOn(on: Boolean, now: Long = System.currentTimeMillis()) {
        if (on == isOn) return
        val editor = prefs.edit().putBoolean(KEY_ON, on)
        if (on) {
            editor.putLong(KEY_SINCE, now)
        } else {
            for ((day, ms) in FocusMath.splitByDay(onSince(now), now)) {
                editor.putLong("ms_$day", prefs.getLong("ms_$day", 0L) + ms)
            }
            editor.remove(KEY_SINCE)
        }
        editor.apply()
    }

    /** Whole minutes of Focus Mode on [date], including the time it is on right now. */
    fun minutesOn(date: LocalDate, now: Long = System.currentTimeMillis()): Int {
        val live = if (isOn) FocusMath.splitByDay(onSince(now), now)[date] ?: 0L else 0L
        // "min_" holds completed focus sessions recorded by earlier versions.
        return prefs.getInt("min_$date", 0) + ((prefs.getLong("ms_$date", 0L) + live) / 60_000L).toInt()
    }

    fun streak(now: Long = System.currentTimeMillis()): Int = FocusMath.streak(date(now)) { minutesOn(it, now) }

    /**
     * History retention: forgets per-day focus totals before [firstKept], except the days of the
     * current streak, which stay until the streak ends.
     */
    fun pruneHistory(firstKept: LocalDate, now: Long = System.currentTimeMillis()) {
        val keepFrom = FocusMath.retentionStart(firstKept, date(now), streak(now)) { minutesOn(it, now) }
        val editor = prefs.edit()
        for (key in prefs.all.keys) {
            val d = dayOf(key) ?: continue
            if (d.isBefore(keepFrom)) editor.remove(key)
        }
        editor.apply()
    }

    /** "Delete history": forgets focus totals and the streak. Focus Mode stays as it is. */
    fun clearHistory(now: Long = System.currentTimeMillis()) {
        val editor = prefs.edit()
        for (key in prefs.all.keys) if (dayOf(key) != null) editor.remove(key)
        if (isOn) editor.putLong(KEY_SINCE, now) // forget the time already spent
        editor.apply()
    }

    /**
     * One-time clean-up after focus sessions were removed: a session still running keeps Focus
     * Mode on, a finished one is counted, and the session keys go.
     */
    fun migrateFromSessions(now: Long = System.currentTimeMillis()) {
        val editor = prefs.edit()
        val end = prefs.getLong("session_end", 0L)
        if (end > now) {
            editor.putBoolean(KEY_ON, true)
        } else if (end > 0L) {
            val day = day(end)
            editor.putInt("min_$day", prefs.getInt("min_$day", 0) + prefs.getInt("session_minutes", 0))
        }
        if ((end > now || isOn) && !prefs.contains(KEY_SINCE)) editor.putLong(KEY_SINCE, now)
        for (key in listOf("session_start", "session_end", "session_minutes", "last_completed")) editor.remove(key)
        editor.apply()
    }

    private fun dayOf(key: String): LocalDate? =
        DAY_KEY.matchEntire(key)?.let { runCatching { LocalDate.parse(it.groupValues[1]) }.getOrNull() }

    companion object {
        const val PREFS = "focus_state"
        private const val KEY_ON = "manual_on" // name kept so the switch survives updates
        private const val KEY_SINCE = "on_since"
        private val DAY_KEY = Regex("^(?:min|ms|count)_(\\d{4}-\\d{2}-\\d{2})$")

        fun date(now: Long): LocalDate = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        fun day(now: Long): String = date(now).toString()
    }
}

/** Pure date math, unit-tested. */
object FocusMath {

    private const val MAX_SPAN_MS = 400L * 24 * 60 * 60 * 1000 // guards against a wild clock

    /** Milliseconds of the span [from, to) that fall on each local day. */
    fun splitByDay(from: Long, to: Long, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, Long> {
        val days = LinkedHashMap<LocalDate, Long>()
        var start = maxOf(from, to - MAX_SPAN_MS)
        while (start < to) {
            val date = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
            val end = minOf(to, date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
            days[date] = end - start
            start = end
        }
        return days
    }

    /**
     * Consecutive days with focus time, ending today. If today has none yet the streak is
     * still alive and counts from yesterday, so it only breaks once a whole day is missed.
     */
    fun streak(today: LocalDate, minutesOn: (LocalDate) -> Int): Int {
        var day = if (minutesOn(today) > 0) today else today.minusDays(1)
        var count = 0
        while (minutesOn(day) > 0 && count < 3650) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    /** Last [days] dates, oldest first, ending today. */
    fun lastDays(today: LocalDate, days: Int = 7): List<LocalDate> =
        (days - 1 downTo 0).map { today.minusDays(it.toLong()) }

    /**
     * First day to keep when only the last [firstKept]..today window is wanted: moves earlier
     * when the current streak (of [streak] days) started before the window.
     */
    fun retentionStart(firstKept: LocalDate, today: LocalDate, streak: Int, minutesOn: (LocalDate) -> Int): LocalDate {
        if (streak <= 0) return firstKept
        val lastStreakDay = if (minutesOn(today) > 0) today else today.minusDays(1)
        val streakStart = lastStreakDay.minusDays(streak - 1L)
        return if (streakStart.isBefore(firstKept)) streakStart else firstKept
    }

    /** "2h 05m", "45m", "0m". */
    fun duration(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return if (h > 0) "${h}h %02dm".format(m) else "${m}m"
    }
}
