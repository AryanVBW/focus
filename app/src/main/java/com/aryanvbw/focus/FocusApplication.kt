package com.aryanvbw.focus

import android.app.Application
import com.aryanvbw.focus.guard.GuardSettings
import com.aryanvbw.focus.util.AppSettings

class FocusApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppSettings(this).clearLegacyFocusMode()
        GuardSettings(this).migrateLegacy(this)
    }
}
