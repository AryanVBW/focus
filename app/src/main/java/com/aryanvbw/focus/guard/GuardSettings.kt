package com.aryanvbw.focus.guard

import android.content.Context
import android.content.SharedPreferences
import com.aryanvbw.focus.guard.rules.GuardMode
import com.aryanvbw.focus.guard.rules.SurfaceRule
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * User choices and daily counters for the distraction guard. Stored in its own preferences
 * file; the accessibility service and the UI run in the same process and share it.
 */
class GuardSettings(context: Context) {

    val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var guardEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(v) = prefs.edit().putBoolean(KEY_ENABLED, v).apply()

    /** Show the small "Reels blocked" card after backing out. */
    var showFeedback: Boolean
        get() = prefs.getBoolean(KEY_FEEDBACK, true)
        set(v) = prefs.edit().putBoolean(KEY_FEEDBACK, v).apply()

    fun mode(rule: SurfaceRule): GuardMode {
        val stored = GuardMode.fromKey(prefs.getString("mode_${rule.id}", null))
        return when {
            stored == null -> rule.defaultMode
            stored == GuardMode.ALLOW_FROM_CHATS && !rule.supportsChats -> GuardMode.BLOCK
            else -> stored
        }
    }

    fun setMode(ruleId: String, mode: GuardMode) =
        prefs.edit().putString("mode_$ruleId", mode.key).apply()

    fun limitMinutes(ruleId: String): Int = prefs.getInt("limit_$ruleId", DEFAULT_LIMIT_MIN)

    fun setLimitMinutes(ruleId: String, minutes: Int) =
        prefs.edit().putInt("limit_$ruleId", minutes.coerceIn(1, 240)).apply()

    fun usedTodayMs(ruleId: String, now: Long): Long = prefs.getLong("used_${day(now)}_$ruleId", 0L)

    fun addUsage(ruleId: String, ms: Long, now: Long) {
        if (ms <= 0) return
        val key = "used_${day(now)}_$ruleId"
        prefs.edit().putLong(key, prefs.getLong(key, 0L) + ms).apply()
    }

    // --- Passes: a short, limited "let me through" (NoScroll calls it Curious Mode) ---

    var passesPerDay: Int
        get() = prefs.getInt(KEY_PASSES_PER_DAY, 3)
        set(v) = prefs.edit().putInt(KEY_PASSES_PER_DAY, v.coerceIn(0, 10)).apply()

    var passMinutes: Int
        get() = prefs.getInt(KEY_PASS_MINUTES, 5)
        set(v) = prefs.edit().putInt(KEY_PASS_MINUTES, v.coerceIn(1, 30)).apply()

    fun passesUsedToday(now: Long): Int = prefs.getInt("passes_${day(now)}", 0)

    fun passesLeftToday(now: Long): Int = (passesPerDay - passesUsedToday(now)).coerceAtLeast(0)

    fun passUntil(packageName: String): Long = prefs.getLong("pass_until_$packageName", 0L)

    fun isPassActive(packageName: String, now: Long): Boolean = passUntil(packageName) > now

    /** Starts a pass for [packageName] if one is left today. Returns the end time, or null. */
    fun grantPass(packageName: String, now: Long): Long? {
        if (passesLeftToday(now) <= 0) return null
        val until = now + passMinutes * 60_000L
        prefs.edit()
            .putLong("pass_until_$packageName", until)
            .putInt("passes_${day(now)}", passesUsedToday(now) + 1)
            .apply()
        return until
    }

    // --- Whole apps ---

    /** Apps that Focus closes as a whole (Settings › Apps to close). */
    val blockedApps: Set<String>
        get() = prefs.getStringSet(KEY_BLOCKED_APPS, null)?.toSet() ?: emptySet()

    fun setAppBlocked(packageName: String, blocked: Boolean) {
        val next = blockedApps.toMutableSet().apply { if (blocked) add(packageName) else remove(packageName) }
        prefs.edit().putStringSet(KEY_BLOCKED_APPS, next).apply()
    }

    /** True: listed apps are closed only during Focus Mode. False: always. */
    var blockAppsOnlyInFocus: Boolean
        get() = prefs.getBoolean(KEY_APPS_ONLY_IN_FOCUS, true)
        set(v) = prefs.edit().putBoolean(KEY_APPS_ONLY_IN_FOCUS, v).apply()

    // --- Haptics ---

    var haptics: Boolean
        get() = prefs.getBoolean(KEY_HAPTICS, true)
        set(v) = prefs.edit().putBoolean(KEY_HAPTICS, v).apply()

    // --- Doom-scroll nudge ---

    /** Minutes of continuous scrolling before the nudge; 0 turns it off. */
    var nudgeMinutes: Int
        get() = prefs.getInt(KEY_NUDGE_MIN, 15)
        set(v) = prefs.edit().putInt(KEY_NUDGE_MIN, v.coerceIn(0, 120)).apply()

    // --- Stats ---

    fun recordBlock(now: Long) {
        val key = "blocked_${day(now)}"
        prefs.edit()
            .putInt(key, prefs.getInt(key, 0) + 1)
            .putInt(KEY_BLOCKED_TOTAL, prefs.getInt(KEY_BLOCKED_TOTAL, 0) + 1)
            .apply()
    }

    fun blockedToday(now: Long): Int = prefs.getInt("blocked_${day(now)}", 0)

    fun blockedTotal(): Int = prefs.getInt(KEY_BLOCKED_TOTAL, 0)

    /** One-time copy of the blocked-apps list from the old default preferences. */
    fun migrateLegacy(context: Context) {
        if (prefs.getBoolean(KEY_MIGRATED, false)) return
        val legacy = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
        val apps = legacy.getStringSet("blocked_apps_set", null)?.toSet()
        prefs.edit().apply {
            if (apps != null && !prefs.contains(KEY_BLOCKED_APPS)) putStringSet(KEY_BLOCKED_APPS, apps)
            putBoolean(KEY_MIGRATED, true)
        }.apply()
    }

    /**
     * "Delete history": forgets how many times Focus stepped in. Today's passes and limit usage
     * are kept, because they enforce today's rules rather than record history.
     */
    fun clearBlockHistory() {
        val editor = prefs.edit()
        for (key in prefs.all.keys) if (BLOCK_COUNT_KEY.matches(key)) editor.remove(key)
        editor.apply()
    }

    /** Drops per-day keys older than [keepDays]. */
    fun pruneOldDays(now: Long, keepDays: Long = 14) {
        val cutoff = date(now).minusDays(keepDays)
        val editor = prefs.edit()
        for (key in prefs.all.keys) {
            val match = DAY_KEY.matchEntire(key) ?: continue
            val d = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull() ?: continue
            if (d.isBefore(cutoff)) editor.remove(key)
        }
        editor.apply()
    }

    companion object {
        const val PREFS = "focus_guard"
        const val DEFAULT_LIMIT_MIN = 10
        private const val KEY_ENABLED = "guard_enabled"
        private const val KEY_FEEDBACK = "show_feedback"
        private const val KEY_PASSES_PER_DAY = "passes_per_day"
        private const val KEY_PASS_MINUTES = "pass_minutes"
        private const val KEY_NUDGE_MIN = "nudge_minutes"
        private const val KEY_BLOCKED_TOTAL = "blocked_total"
        const val KEY_BLOCKED_APPS = "blocked_apps"
        private const val KEY_APPS_ONLY_IN_FOCUS = "apps_only_in_focus"
        private const val KEY_HAPTICS = "haptics"
        private const val KEY_MIGRATED = "migrated_v1"
        private val DAY_KEY = Regex("^(?:used|passes|blocked)_(\\d{4}-\\d{2}-\\d{2}).*")

        /** Block counters only: `blocked_total` and `blocked_<date>`, never `blocked_apps`. */
        internal val BLOCK_COUNT_KEY = Regex("^blocked_(?:total|\\d{4}-\\d{2}-\\d{2})$")

        fun date(now: Long): LocalDate = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        fun day(now: Long): String = date(now).toString()
    }
}
