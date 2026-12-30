package com.aryanvbw.focus.util

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import com.aryanvbw.focus.ui.theme.Palette

/**
 * App-level preferences that are not about blocking: first run, onboarding and the theme. Blocking choices live in [com.aryanvbw.focus.guard.GuardSettings];
 * Focus Mode lives in [com.aryanvbw.focus.session.FocusState].
 */
class AppSettings(context: Context) {

    private val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

    fun isFirstTimeUser(): Boolean = prefs.getBoolean(KEY_FIRST_TIME_USER, true)
    fun setFirstTimeUser(value: Boolean) = prefs.edit().putBoolean(KEY_FIRST_TIME_USER, value).apply()

    fun isOnboardingCompleted(): Boolean = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
    fun setOnboardingCompleted(value: Boolean) = prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, value).apply()

    /** The colour theme chosen in Settings › Appearance. */
    var palette: Palette
        get() = Palette.fromKey(prefs.getString(KEY_PALETTE, null))
        set(v) = prefs.edit().putString(KEY_PALETTE, v.key).apply()

    /** The logo's waves and lightning move, even when the phone's animations are off. */
    var animateLogo: Boolean
        get() = prefs.getBoolean(KEY_ANIMATE_LOGO, true)
        set(v) = prefs.edit().putBoolean(KEY_ANIMATE_LOGO, v).apply()

    /**
     * Older builds switched Focus Mode on silently when accessibility was granted, using these
     * keys. Focus Mode is now explicit, so clear them once.
     */
    fun clearLegacyFocusMode() {
        if (prefs.getBoolean(KEY_LEGACY_CLEARED, false)) return
        prefs.edit()
            .remove("focus_mode")
            .remove("current_app_mode")
            .remove("service_enabled")
            .putBoolean(KEY_LEGACY_CLEARED, true)
            .apply()
    }

    companion object {
        private const val KEY_FIRST_TIME_USER = "first_time_user"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_LEGACY_CLEARED = "legacy_focus_mode_cleared"
        private const val KEY_PALETTE = "palette"
        private const val KEY_ANIMATE_LOGO = "animate_logo"
    }
}
