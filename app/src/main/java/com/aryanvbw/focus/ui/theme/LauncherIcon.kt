package com.aryanvbw.focus.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log

/**
 * Makes the app icon follow the theme. Android can't recolour an installed icon, so the
 * manifest has one launcher activity-alias per palette and exactly one of them is enabled.
 */
object LauncherIcon {
    private const val TAG = "LauncherIcon"

    /** Shows [palette]'s icon. Does nothing when it is already showing. */
    fun show(context: Context, palette: Palette) {
        val pm = context.packageManager
        // The chosen one first, so there is never a moment without a launcher entry.
        val changes = Palette.entries.sortedByDescending { it == palette }.mapNotNull { each ->
            val component = ComponentName(context.packageName, each.launcherAlias)
            val wanted = each == palette
            val byDefault = each == Palette.DEFAULT
            val enabled = when (pm.getComponentEnabledSetting(component)) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> byDefault
                else -> false
            }
            val state = when {
                wanted == byDefault -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                wanted -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            if (enabled == wanted) null else component to state
        }
        if (changes.isEmpty()) return
        // DONT_KILL_APP keeps the app, and with it the accessibility service, running.
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.setComponentEnabledSettings(
                    changes.map { (component, state) ->
                        PackageManager.ComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
                    }
                )
            } else {
                changes.forEach { (component, state) ->
                    pm.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
                }
            }
        }.onFailure { Log.w(TAG, "Could not change the app icon: ${it.message}") }
    }
}
