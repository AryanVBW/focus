package com.aryanvbw.focus.privacy

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import androidx.preference.PreferenceManager
import com.aryanvbw.focus.data.AppDatabase
import com.aryanvbw.focus.guard.GuardSettings
import com.aryanvbw.focus.session.FocusState
import com.aryanvbw.focus.ui.theme.LauncherIcon
import com.aryanvbw.focus.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/**
 * Everything Focus does to keep, expire and delete the data it stores. All of it is local; see
 * PRIVACY.md for the user-facing description, which must stay in line with this file.
 */
object PrivacyData {
    private const val TAG = "PrivacyData"
    private const val KEY_LAST_RETENTION_DAY = "retention_ran_on"

    /** Keys older versions kept in the default preferences that this version still reads. */
    private val CURRENT_DEFAULT_KEYS = setOf(
        "first_time_user", "onboarding_completed", "legacy_focus_mode_cleared", "palette", "animate_logo",
    )

    /** Removes history older than the chosen window. Runs at most once a day unless [force]. */
    suspend fun applyRetention(context: Context, now: Long = System.currentTimeMillis(), force: Boolean = false) =
        withContext(Dispatchers.IO) {
            val privacy = PrivacySettings(context)
            val today = FocusState.date(now)
            if (!force && privacy.prefs.getString(KEY_LAST_RETENTION_DAY, null) == today.toString()) return@withContext
            val days = privacy.historyDays
            val firstKept = firstKeptDay(today, days)
            runCatching {
                val cutoff = Date.from(firstKept.atStartOfDay(ZoneId.systemDefault()).toInstant())
                AppDatabase.getInstance(context).blockedContentEventDao().deleteBefore(cutoff)
            }.onFailure { Log.w(TAG, "Could not prune block history: ${it.message}") }
            FocusState(context).pruneHistory(firstKept, now)
            GuardSettings(context).pruneOldDays(now, keepDays = minOf(days, 14).toLong())
            privacy.prefs.edit().putString(KEY_LAST_RETENTION_DAY, today.toString()).apply()
        }

    /** The first day inside a window of [days] days that ends today. */
    fun firstKeptDay(today: LocalDate, days: Int): LocalDate = today.minusDays((days - 1).coerceAtLeast(0).toLong())

    /**
     * One-time clean-up after upgrading from Focus 2.0: older versions stored app-usage and
     * notification history (including notification titles and text) that this version never
     * uses, and many settings that no longer exist.
     */
    suspend fun purgeLegacyOnce(context: Context) = withContext(Dispatchers.IO) {
        val privacy = PrivacySettings(context)
        if (privacy.legacyPurged) return@withContext
        runCatching {
            val db = AppDatabase.getInstance(context)
            db.appUsageEventDao().deleteAll()
            db.notificationEventDao().deleteAll()
            db.appLimitDao().deleteAll()
            db.appModeDao().deleteAll()
        }.onFailure { Log.w(TAG, "Could not clear legacy tables: ${it.message}") }
        runCatching { context.deleteDatabase("temp_database") }
        val defaults = PreferenceManager.getDefaultSharedPreferences(context)
        val editor = defaults.edit()
        for (key in defaults.all.keys) if (key !in CURRENT_DEFAULT_KEYS) editor.remove(key)
        editor.apply()
        privacy.legacyPurged = true
    }

    /** "Delete history": block history, daily block counts, focus time and the streak. */
    suspend fun deleteHistory(context: Context) = withContext(Dispatchers.IO) {
        AppDatabase.getInstance(context).blockedContentEventDao().deleteAll()
        FocusState(context).clearHistory()
        GuardSettings(context).clearBlockHistory()
    }

    /**
     * "Erase all data": the same as Android's "Clear storage". Deletes every file, database and
     * preference, revokes runtime permissions, cancels notifications and stops the app (which
     * also switches its accessibility service off). Returns false if Android refused.
     */
    fun eraseEverything(context: Context): Boolean {
        // The icon choice lives in Android's package settings, which clearing data leaves alone.
        LauncherIcon.show(context, Palette.DEFAULT)
        return context.getSystemService(ActivityManager::class.java)?.clearApplicationUserData() == true
    }
}
