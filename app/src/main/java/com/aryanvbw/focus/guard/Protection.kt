package com.aryanvbw.focus.guard

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.security.advancedprotection.AdvancedProtectionManager
import com.aryanvbw.focus.service.FocusAccessibilityService

/** Is the accessibility service on and running, and what is a package called. */
object Protection {

    /** What the UI tells the user about blocking. */
    enum class Status {
        /** The service is switched on and the guard is running. */
        ON,

        /** The user hasn't switched the service on (or switched it off). */
        OFF,

        /** Switched on in Android settings, but the service isn't running (crashed or killed). */
        STALLED,

        /** Android 17+ Advanced Protection allows only accessibility tools, so Focus can't run. */
        BLOCKED_BY_ADVANCED_PROTECTION,
    }

    /** How long the service may be switched on but not connected before it counts as stopped. */
    private const val STALL_MS = 4_000L
    private val processStart = SystemClock.elapsedRealtime()

    @Volatile
    private var missingSince = 0L

    fun status(context: Context): Status {
        if (isAdvancedProtectionBlocking(context)) return Status.BLOCKED_BY_ADVANCED_PROTECTION
        if (!isServiceEnabled(context)) {
            missingSince = 0L
            return Status.OFF
        }
        if (GuardBus.controller != null) {
            missingSince = 0L
            return Status.ON
        }
        // Switched on but not connected: normal for a moment after switching on or starting.
        val now = SystemClock.elapsedRealtime()
        if (missingSince == 0L) missingSince = now
        return if (now - missingSince >= STALL_MS && now - processStart >= STALL_MS) Status.STALLED else Status.ON
    }

    /** Reads the secure setting, which is accurate even before the service binds. */
    fun isServiceEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val full = "${context.packageName}/${FocusAccessibilityService::class.java.name}"
        val short = "${context.packageName}/.service.FocusAccessibilityService"
        return enabled.split(':').any { it.equals(full, true) || it.equals(short, true) }
    }

    /**
     * True when Advanced Protection is on and Android restricts accessibility services to
     * accessibility tools, which it does from Android 17. Focus is not an accessibility tool
     * (and must not claim to be), so Android switches its service off while the mode is on.
     */
    @SuppressLint("MissingPermission") // QUERY_ADVANCED_PROTECTION_MODE is a normal permission in the manifest
    fun isAdvancedProtectionBlocking(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN) return false
        return runCatching {
            context.getSystemService(AdvancedProtectionManager::class.java)?.isAdvancedProtectionEnabled == true
        }.getOrDefault(false)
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
