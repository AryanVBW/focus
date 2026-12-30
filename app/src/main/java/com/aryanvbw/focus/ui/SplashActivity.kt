package com.aryanvbw.focus.ui

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.aryanvbw.focus.databinding.ActivitySplashBinding
import com.aryanvbw.focus.privacy.ScreenPrivacy
import com.aryanvbw.focus.ui.common.Motion
import com.aryanvbw.focus.ui.onboarding.OnboardingActivity
import com.aryanvbw.focus.ui.theme.applyPalette
import com.aryanvbw.focus.util.AppSettings

/** Plays the logo intro, then hands off to onboarding (first run) or the app. Tap to skip. */
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private val handler = Handler(Looper.getMainLooper())
    private val next = Runnable { goNext() }
    private var left = false

    override fun onCreate(savedInstanceState: Bundle?) {
        applyPalette()
        super.onCreate(savedInstanceState)
        ScreenPrivacy.apply(this)
        // The system draws its splash before the app runs: tell it which palette to use next time.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setSplashScreenTheme(AppSettings(this).palette.splashTheme)
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // A tap skips the intro; Back leaves the app as usual.
        binding.root.setOnClickListener {
            handler.removeCallbacks(next)
            goNext()
        }

        binding.logo.hapticsOnImpact = false
        binding.appName.alpha = 0f
        binding.tagline.alpha = 0f
        binding.appName.letterSpacing = 0.32f

        binding.logo.playIntro(onImpact = { revealWordmark() }, onEnd = { handler.postDelayed(next, 380) })
    }

    private fun revealWordmark() {
        binding.appName.translationY = 24f
        binding.appName.animate().alpha(1f).translationY(0f).setDuration(560).setInterpolator(Motion.enter).start()
        ValueAnimator.ofFloat(0.32f, -0.02f).apply {
            duration = 720
            interpolator = Motion.enter
            addUpdateListener { binding.appName.letterSpacing = it.animatedValue as Float }
            start()
        }
        binding.tagline.translationY = 16f
        binding.tagline.animate().alpha(1f).translationY(0f).setStartDelay(220).setDuration(520)
            .setInterpolator(Motion.enter).start()
    }

    private fun goNext() {
        if (left || isFinishing) return
        left = true
        val target = if (AppSettings(this).isFirstTimeUser()) OnboardingActivity::class.java else MainActivity::class.java
        startActivity(Intent(this, target))
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacks(next)
        super.onDestroy()
    }
}
