package com.aryanvbw.focus.ui

import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.aryanvbw.focus.R
import com.aryanvbw.focus.databinding.ActivityMainBinding
import com.aryanvbw.focus.guard.Protection
import com.aryanvbw.focus.privacy.AppLock
import com.aryanvbw.focus.privacy.ScreenPrivacy
import com.aryanvbw.focus.ui.common.Motion
import com.aryanvbw.focus.ui.theme.LauncherIcon
import com.aryanvbw.focus.ui.theme.applyPalette
import com.aryanvbw.focus.util.AppSettings

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var lockPrompt: BiometricPrompt
    private var promptOnResume = false

    /** While locked, Back leaves Focus instead of moving through the screens underneath. */
    private val lockedBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applyPalette()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ScreenPrivacy.apply(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Must exist before the activity resumes (BiometricPrompt attaches a fragment).
        lockPrompt = AppLock.prompt(this) { ok -> if (ok) hideLock() }
        binding.appLock.btnUnlock.setOnClickListener { askToUnlock() }
        ViewCompat.setAccessibilityHeading(binding.appLock.lockTitle, true)
        binding.appLock.lockLogo.showOrbit = false
        binding.appLock.lockLogo.hapticsOnImpact = false
        onBackPressedDispatcher.addCallback(this, lockedBack)

        AppSettings(this).apply {
            setOnboardingCompleted(true)
            setFirstTimeUser(false)
        }

        val host = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val nav = host.navController
        binding.navView.setupWithNavController(nav)

        // Content draws edge to edge; the fragment area takes the status-bar inset, and the
        // navigation-bar inset only when the bottom bar is hidden (it pads itself otherwise).
        var bottomInset = 0
        ViewCompat.setOnApplyWindowInsetsListener(binding.navHostFragment) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            bottomInset = bars.bottom
            v.updatePadding(top = bars.top, bottom = if (binding.navView.visibility == View.VISIBLE) 0 else bars.bottom)
            insets
        }

        // Detail screens (permission, apps list) are full-height; tabs keep the bar.
        nav.addOnDestinationChangedListener { _, destination, _ ->
            val tab = destination.id in TABS
            binding.navView.visibility = if (tab) View.VISIBLE else View.GONE
            binding.navDivider.visibility = binding.navView.visibility
            binding.navHostFragment.updatePadding(bottom = if (tab) 0 else bottomInset)
        }

        // First run straight from onboarding: go to the protection step if it is still off.
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_SETUP, false) &&
            !Protection.isServiceEnabled(this)
        ) {
            nav.navigate(R.id.navigation_permission_accessibility)
        }
    }

    override fun onStart() {
        super.onStart()
        ScreenPrivacy.apply(this)
        if (AppLock.onForeground(this)) {
            showLock()
            promptOnResume = true
        } else if (binding.appLock.root.visibility == View.VISIBLE) {
            hideLock(animate = false)
        }
    }

    override fun onResume() {
        super.onResume()
        if (promptOnResume) {
            promptOnResume = false
            binding.root.post { if (!isFinishing && lockShown()) askToUnlock() }
        }
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        AppLock.markLeft()
        // The app icon follows the theme. It changes on the way out: Android closes Focus if a
        // launcher entry is disabled while LaunchActivity is still in the task.
        LauncherIcon.show(this, AppSettings(this).palette)
    }

    private fun lockShown() = binding.appLock.root.visibility == View.VISIBLE

    private fun askToUnlock() {
        runCatching { lockPrompt.authenticate(AppLock.promptInfo(this)) }
    }

    private fun showLock() {
        val lock = binding.appLock.root
        lock.animate().cancel()
        lock.alpha = 1f
        lock.visibility = View.VISIBLE
        binding.appLock.lockLogo.setActive(false, animate = false)
        // Screen readers see only the lock while it is shown.
        binding.navHostFragment.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        binding.navView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        lockedBack.isEnabled = true
    }

    private fun hideLock(animate: Boolean = true) {
        val lock = binding.appLock.root
        binding.navHostFragment.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        binding.navView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        lockedBack.isEnabled = false
        if (!animate) {
            lock.visibility = View.GONE
            return
        }
        binding.appLock.lockLogo.setActive(true)
        lock.animate().alpha(0f).setStartDelay(420).setDuration(260).setInterpolator(Motion.exit)
            .withEndAction { lock.visibility = View.GONE; lock.alpha = 1f }
            .start()
    }

    companion object {
        const val EXTRA_SETUP = "setup"
        private val TABS = setOf(
            R.id.navigation_home, R.id.navigation_block,
            R.id.navigation_progress, R.id.navigation_settings,
        )
    }
}
