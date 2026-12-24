package com.aryanvbw.focus.guard

import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.aryanvbw.focus.service.FocusAccessibilityService

/** Is the accessibility service switched on, and what is a package called. */
object Protection {

    /** Reads the secure setting, which is accurate even before the service binds. */
    fun isServiceEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val full = "${context.packageName}/${FocusAccessibilityService::class.java.name}"
        val short = "${context.packageName}/.service.FocusAccessibilityService"
        return enabled.split(':').any { it.equals(full, true) || it.equals(short, true) }
    }

    fun appLabel(context: Context, pkg: String): String {
        GuardRules.get(context).appsByPackage[pkg]?.let { return it.name }
        GuardRules.get(context).browsersByPackage[pkg]?.let { return it.name }
        return runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() })
    }

    fun isInstalled(pm: PackageManager, pkg: String): Boolean = runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
}
