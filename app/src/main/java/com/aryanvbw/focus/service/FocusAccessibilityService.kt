package com.aryanvbw.focus.service

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.aryanvbw.focus.data.AppDatabase
import com.aryanvbw.focus.data.BlockedContentEvent
import com.aryanvbw.focus.data.BlockedContentEventDao
import com.aryanvbw.focus.guard.GuardBus
import com.aryanvbw.focus.guard.GuardController
import com.aryanvbw.focus.guard.GuardRules
import com.aryanvbw.focus.guard.GuardSettings
import com.aryanvbw.focus.privacy.PrivacyData
import com.aryanvbw.focus.session.FocusNotifications
import com.aryanvbw.focus.session.FocusState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Date

/**
 * Focus's accessibility service. All blocking (Reels, Shorts, Stories, Status, short-video
 * websites, whole apps during Focus Mode) is done by [GuardController]; this class only wires
 * it to the system, limits which apps Android sends events from, and records what was blocked.
 */
class FocusAccessibilityService : AccessibilityService() {

    private var guard: GuardController? = null
    private var settings: GuardSettings? = null
    private var blockedEvents: BlockedContentEventDao? = null
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Held in a field: SharedPreferences keeps listeners only weakly. */
    private val scopeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == GuardSettings.KEY_BLOCKED_APPS) updateScope()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        blockedEvents = runCatching { AppDatabase.getInstance(this).blockedContentEventDao() }.getOrNull()
        FocusNotifications.cancelProtectionStopped(this)
        if (guard != null) return
        try {
            val settings = GuardSettings(this).apply {
                migrateLegacy(this@FocusAccessibilityService)
                pruneOldDays(System.currentTimeMillis())
            }
            this.settings = settings
            guard = GuardController(
                service = this,
                rules = GuardRules.get(this),
                settings = settings,
                focusState = FocusState(this),
                onBlocked = { pkg, rule, _ -> record(pkg, rule.kind) },
            ).also { GuardBus.controller = it }
            settings.prefs.registerOnSharedPreferenceChangeListener(scopeListener)
            updateScope()
            io.launch { runCatching { PrivacyData.applyRetention(this@FocusAccessibilityService) } }
            Log.i(TAG, "Focus guard started")
        } catch (e: Exception) {
            Log.e(TAG, "Could not start the guard", e)
        }
    }

    /**
     * Asks Android to send events only from the apps the guard acts on: the supported apps, the
     * supported browsers and the apps picked in Settings › Apps to close. Events from every
     * other app never reach Focus. Runs again whenever that list changes.
     */
    private fun updateScope() {
        val s = settings ?: return
        val rules = GuardRules.get(this)
        val packages = (rules.appsByPackage.keys + rules.browsersByPackage.keys + s.blockedApps)
            .filter { it != packageName }
            .toSortedSet()
        if (packages.isEmpty()) return // an empty list would mean "every app"
        runCatching {
            val info = serviceInfo ?: return
            info.packageNames = packages.toTypedArray()
            serviceInfo = info
        }.onFailure { Log.w(TAG, "Could not limit the service to its apps: ${it.message}") }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        val g = guard ?: return
        if (g.handles(pkg)) g.onEvent(event, pkg)
    }

    private fun record(pkg: String, kind: String) {
        val dao = blockedEvents ?: return
        io.launch {
            runCatching { dao.insert(BlockedContentEvent(appPackage = pkg, contentType = kind, timestamp = Date())) }
            runCatching { PrivacyData.applyRetention(this@FocusAccessibilityService) } // at most once a day
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        settings?.prefs?.unregisterOnSharedPreferenceChangeListener(scopeListener)
        guard?.shutdown()
        if (GuardBus.controller === guard) GuardBus.controller = null
        guard = null
        // Switched off (by the user, Advanced Protection or the system) during Focus Mode:
        // say so, because the session can no longer block anything.
        runCatching { if (FocusState(this).isActive()) FocusNotifications.showProtectionStopped(this) }
        io.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FocusAccessService"
    }
}
