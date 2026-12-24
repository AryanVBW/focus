package com.aryanvbw.focus.privacy

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import com.aryanvbw.focus.R

/**
 * App lock: Focus asks for the device's own screen lock (fingerprint, face, PIN, pattern or
 * password) before it shows anything. Android does the check; Focus only learns the result.
 *
 * The unlocked state lives in memory only, so a restarted process always starts locked. Leaving
 * Focus for longer than [GRACE_MS] locks it again.
 */
object AppLock {
    /** Any biometric class, or the screen lock itself. Works on every API level Focus supports. */
    const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    const val GRACE_MS = 30_000L

    /** In memory only: a new process always starts locked. */
    private val state = Session()

    /**
     * The lock's timing rules, without Android, so they are unit-tested. [unlocked] is set only
     * by a successful prompt; [leftAt] is when the user last left an unlocked Focus.
     */
    class Session {
        var unlocked = false
            private set
        /** When the user last left an unlocked Focus, or null while they are in it. */
        private var leftAt: Long? = null

        fun needsUnlock(now: Long): Boolean = !unlocked || leftAt?.let { now - it > GRACE_MS } == true

        /** A Focus window came to the front: true when it must show the lock. */
        fun onForeground(now: Long): Boolean {
            val needed = needsUnlock(now)
            if (needed) lock() else leftAt = null
            return needed
        }

        fun onLeft(now: Long) {
            if (unlocked) leftAt = now
        }

        fun unlock() {
            unlocked = true
            leftAt = null
        }

        fun lock() {
            unlocked = false
            leftAt = null
        }
    }

    /** True when the device has a screen lock Focus can ask for. */
    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    /**
     * True when Focus must ask before showing its screens. If the screen lock was removed after
     * App lock was turned on, Focus can't ask for it, so it stays open instead of locking the
     * user out of their own settings.
     */
    fun needsUnlock(context: Context, now: Long = System.currentTimeMillis()): Boolean =
        isEnabled(context) && state.needsUnlock(now)

    private fun isEnabled(context: Context) = PrivacySettings(context).appLock && isAvailable(context)

    /**
     * Called each time a Focus window comes to the front. Returns true when it must show the
     * lock. Past the grace period this locks for real, so leaving the locked screen and coming
     * back quickly can't skip the prompt; inside it, the grace timer is cleared, so a later
     * rotation or theme change doesn't lock an app the user never left.
     */
    fun onForeground(context: Context, now: Long = System.currentTimeMillis()): Boolean =
        isEnabled(context) && state.onForeground(now)

    fun markUnlocked() = state.unlock()

    fun markLeft(now: Long = System.currentTimeMillis()) = state.onLeft(now)

    fun lock() = state.lock()

    fun prompt(activity: FragmentActivity, onResult: (Boolean) -> Unit): BiometricPrompt =
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback(onResult))

    fun prompt(fragment: Fragment, onResult: (Boolean) -> Unit): BiometricPrompt =
        BiometricPrompt(fragment, ContextCompat.getMainExecutor(fragment.requireContext()), callback(onResult))

    fun promptInfo(context: Context, title: Int = R.string.lock_prompt_title): BiometricPrompt.PromptInfo =
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(context.getString(title))
            .setSubtitle(context.getString(R.string.lock_prompt_subtitle))
            .setAllowedAuthenticators(AUTHENTICATORS)
            .setConfirmationRequired(false)
            .build()

    private fun callback(onResult: (Boolean) -> Unit) = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            markUnlocked()
            onResult(true)
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onResult(false)
    }
}
