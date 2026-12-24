package com.aryanvbw.focus.privacy

import android.content.Context
import android.content.SharedPreferences

/** The user's privacy choices. Stored on the device only, like everything else in Focus. */
class PrivacySettings(context: Context) {

    val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Ask for the device screen lock (fingerprint, face, PIN, pattern or password) to open Focus. */
    var appLock: Boolean
        get() = prefs.getBoolean(KEY_APP_LOCK, false)
        set(v) = prefs.edit().putBoolean(KEY_APP_LOCK, v).apply()

    /** Block screenshots and screen recording of Focus, and hide its preview in recent apps. */
    var blockScreenshots: Boolean
        get() = prefs.getBoolean(KEY_SECURE_SCREEN, false)
        set(v) = prefs.edit().putBoolean(KEY_SECURE_SCREEN, v).apply()

    /** How many days of history (what was blocked, focus time) to keep. */
    var historyDays: Int
        get() = prefs.getInt(KEY_HISTORY_DAYS, DEFAULT_HISTORY_DAYS).let { stored ->
            HISTORY_OPTIONS.firstOrNull { it == stored } ?: DEFAULT_HISTORY_DAYS
        }
        set(v) = prefs.edit().putInt(KEY_HISTORY_DAYS, HISTORY_OPTIONS.firstOrNull { it == v } ?: DEFAULT_HISTORY_DAYS).apply()

    internal var legacyPurged: Boolean
        get() = prefs.getBoolean(KEY_LEGACY_PURGED, false)
        set(v) = prefs.edit().putBoolean(KEY_LEGACY_PURGED, v).apply()

    companion object {
        const val PREFS = "focus_privacy"
        val HISTORY_OPTIONS = intArrayOf(7, 30, 90, 365)
        const val DEFAULT_HISTORY_DAYS = 30
        private const val KEY_APP_LOCK = "app_lock"
        private const val KEY_SECURE_SCREEN = "block_screenshots"
        private const val KEY_HISTORY_DAYS = "history_days"
        private const val KEY_LEGACY_PURGED = "legacy_purged_v1"
    }
}
