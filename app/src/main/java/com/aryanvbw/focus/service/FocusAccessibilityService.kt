package com.aryanvbw.focus.service

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.aryanvbw.focus.data.AppDatabase
import com.aryanvbw.focus.data.BlockedContentEvent
import com.aryanvbw.focus.data.BlockedContentEventDao
import com.aryanvbw.focus.guard.GuardBus
import com.aryanvbw.focus.guard.GuardController
import com.aryanvbw.focus.guard.GuardRules
import com.aryanvbw.focus.guard.GuardSettings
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
 * it to the system and records what was blocked.
 */
class FocusAccessibilityService : AccessibilityService() {

    private var guard: GuardController? = null
    private var blockedEvents: BlockedContentEventDao? = null
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onServiceConnected() {
        super.onServiceConnected()
        blockedEvents = runCatching { AppDatabase.getInstance(this).blockedContentEventDao() }.getOrNull()
        if (guard != null) return
        try {
            val settings = GuardSettings(this).apply {
                migrateLegacy(this@FocusAccessibilityService)
                pruneOldDays(System.currentTimeMillis())
            }
            guard = GuardController(
                service = this,
                rules = GuardRules.get(this),
                settings = settings,
                focusState = FocusState(this),
                onBlocked = { pkg, rule, _ -> record(pkg, rule.kind) },
            ).also { GuardBus.controller = it }
            Log.i(TAG, "Focus guard started")
        } catch (e: Exception) {
            Log.e(TAG, "Could not start the guard", e)
        }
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
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        guard?.shutdown()
        if (GuardBus.controller === guard) GuardBus.controller = null
        guard = null
        io.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FocusAccessService"
    }
}
