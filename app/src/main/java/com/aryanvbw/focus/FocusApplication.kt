package com.aryanvbw.focus

import android.app.Application
import com.aryanvbw.focus.guard.GuardSettings
import com.aryanvbw.focus.privacy.PrivacyData
import com.aryanvbw.focus.session.FocusNotifications
import com.aryanvbw.focus.session.FocusState
import com.aryanvbw.focus.util.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FocusApplication : Application() {

    /** Process-wide background work that must not depend on a screen being open. */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        AppSettings(this).clearLegacyFocusMode()
        FocusState(this).migrateFromSessions()
        FocusNotifications.removeSessionLeftovers(this)
        GuardSettings(this).migrateLegacy(this)
        background.launch {
            // After the migration above has copied what it needs out of the old settings.
            runCatching { PrivacyData.purgeLegacyOnce(this@FocusApplication) }
            runCatching { PrivacyData.applyRetention(this@FocusApplication) }
        }
    }
}
