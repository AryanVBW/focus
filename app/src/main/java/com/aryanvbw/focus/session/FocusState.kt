package com.aryanvbw.focus.session

import android.content.Context
import android.content.SharedPreferences
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The single source of truth for Focus Mode.
 *
 * Focus Mode is on while the user has switched it on by hand, or while a focus session is
 * running. In Focus Mode the guard blocks every surface and the apps in Apps to close, and
 * passes are not offered. Completed sessions are counted per day for Progress and the streak.
 */
class FocusState(context: Context) {

    val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Focus Mode switched on from Home, with no end time. */
    var manualOn: Boolean
        get() = prefs.getBoolean(KEY_MANUAL, false)
        set(v) = prefs.edit().putBoolean(KEY_MANUAL, v).apply()

    val sessionStart: Long get() = prefs.getLong(KEY_START, 0L)
    val sessionEnd: Long get() = prefs.getLong(KEY_END, 0L)
    val sessionMinutes: Int get() = prefs.getInt(KEY_LENGTH, 0)

    fun isSessionRunning(now: Long = System.currentTimeMillis()): Boolean = sessionEnd > now

    fun isActive(now: Long = System.currentTimeMillis()): Boolean = manualOn || isSessionRunning(now)

    fun remainingMs(now: Long = System.currentTimeMillis()): Long = (sessionEnd - now).coerceAtLeast(0L)

    /** 0..1 progress of the running session. */
    fun sessionProgress(now: Long = System.currentTimeMillis()): Float {
        val total = sessionEnd - sessionStart
        if (total <= 0) return 0f
        return ((now - sessionStart).toFloat() / total).coerceIn(0f, 1f)
    }

    fun startSession(minutes: Int, now: Long = System.currentTimeMillis()) {
        finalizeIfEnded(now)
        prefs.edit()
            .putLong(KEY_START, now)
            .putLong(KEY_END, now + minutes * 60_000L)
            .putInt(KEY_LENGTH, minutes)
            .apply()
    }

    /** Ends the session early. Early stops do not count toward stats or the streak. */
    fun cancelSession() {
        prefs.edit().remove(KEY_START).remove(KEY_END).remove(KEY_LENGTH).apply()
    }

    /**
     * Records a session that has run to its end. Returns the minutes recorded, or 0.
     * Called lazily by the UI and the accessibility service, so no alarm is needed.
     */
    fun finalizeIfEnded(now: Long = System.currentTimeMillis()): Int {
        val end = sessionEnd
        if (end == 0L || now < end) return 0
        val minutes = sessionMinutes
        val day = day(end)
        prefs.edit()
            .putInt("min_$day", prefs.getInt("min_$day", 0) + minutes)
            .putInt("count_$day", prefs.getInt("count_$day", 0) + 1)
            .putLong(KEY_LAST_COMPLETED, end)
            .remove(KEY_START).remove(KEY_END).remove(KEY_LENGTH)
            .apply()
        return minutes
    }

    fun minutesOn(date: LocalDate): Int = prefs.getInt("min_$date", 0)
    fun sessionsOn(date: LocalDate): Int = prefs.getInt("count_$date", 0)
    val lastCompletedAt: Long get() = prefs.getLong(KEY_LAST_COMPLETED, 0L)

    fun streak(now: Long = System.currentTimeMillis()): Int = FocusMath.streak(date(now)) { minutesOn(it) }

    /**
     * History retention: forgets per-day focus totals before [firstKept], except the days of the
     * current streak, which stay until the streak ends.
     */
    fun pruneHistory(firstKept: LocalDate, now: Long = System.currentTimeMillis()) {
        val keepFrom = FocusMath.retentionStart(firstKept, date(now), streak(now)) { minutesOn(it) }
        val editor = prefs.edit()
        for (key in prefs.all.keys) {
            val d = dayOf(key) ?: continue
            if (d.isBefore(keepFrom)) editor.remove(key)
        }
        editor.apply()
    }

    /** "Delete history": forgets focus totals and the streak. A running session keeps going. */
    fun clearHistory() {
        val editor = prefs.edit()
        for (key in prefs.all.keys) if (dayOf(key) != null) editor.remove(key)
        editor.remove(KEY_LAST_COMPLETED).apply()
    }

    private fun dayOf(key: String): LocalDate? =
        DAY_KEY.matchEntire(key)?.let { runCatching { LocalDate.parse(it.groupValues[1]) }.getOrNull() }

    companion object {
        const val PREFS = "focus_state"
        private const val KEY_MANUAL = "manual_on"
        private const val KEY_START = "session_start"
        private const val KEY_END = "session_end"
        private const val KEY_LENGTH = "session_minutes"
        private const val KEY_LAST_COMPLETED = "last_completed"
        private val DAY_KEY = Regex("^(?:min|count)_(\\d{4}-\\d{2}-\\d{2})$")

        fun date(now: Long): LocalDate = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        fun day(now: Long): String = date(now).toString()
    }
}

/** Pure date math, unit-tested. */
object FocusMath {

    /** The session lengths offered everywhere (the Focus tab chips and Settings), in minutes. */
    val SESSION_LENGTHS = intArrayOf(15, 25, 45, 60, 90)
    const val DEFAULT_LENGTH = 25

    /** The offered length closest to [minutes]; on a tie the shorter one. */
    fun nearestLength(minutes: Int): Int = SESSION_LENGTHS.minBy { kotlin.math.abs(it - minutes) }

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

    /** "24:59" or "1:05:00". */
    fun clock(ms: Long): String {
        val total = (ms + 999) / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    /** "2h 05m", "45m", "0m". */
    fun duration(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return if (h > 0) "${h}h %02dm".format(m) else "${m}m"
    }
}
