package com.aryanvbw.focus.privacy

import android.app.Activity
import android.os.Build
import android.view.WindowManager

/**
 * Applies the screen choices to a Focus window. "Block screenshots" sets FLAG_SECURE (no
 * screenshots, screen recording or recents preview). App lock alone also hides the recents
 * preview on Android 13+, so the lock can't be read around through the task switcher.
 */
object ScreenPrivacy {
    fun apply(activity: Activity) {
        val privacy = PrivacySettings(activity)
        if (privacy.blockScreenshots) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.setRecentsScreenshotEnabled(!(privacy.blockScreenshots || privacy.appLock))
        }
    }
}
