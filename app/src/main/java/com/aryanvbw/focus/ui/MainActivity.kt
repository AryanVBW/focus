package com.aryanvbw.focus.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.aryanvbw.focus.R
import com.aryanvbw.focus.databinding.ActivityMainBinding
import com.aryanvbw.focus.guard.Protection
import com.aryanvbw.focus.util.AppSettings

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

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

    companion object {
        const val EXTRA_SETUP = "setup"
        private val TABS = setOf(
            R.id.navigation_home, R.id.navigation_timer, R.id.navigation_block,
            R.id.navigation_progress, R.id.navigation_settings,
        )
    }
}
