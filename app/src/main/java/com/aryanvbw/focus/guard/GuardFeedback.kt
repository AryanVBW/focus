package com.aryanvbw.focus.guard

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.animation.ObjectAnimator
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.aryanvbw.focus.R
import com.aryanvbw.focus.ui.components.FocusLogoView
import com.aryanvbw.focus.ui.guard.ScrollNudgeActivity

/** Main-thread UI shown by the guard: the "blocked" card, toasts, haptics and the scroll nudge. */
class GuardFeedback(private val service: AccessibilityService) {

    private val main = Handler(Looper.getMainLooper())
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private var card: View? = null
    private val hideCard = Runnable { animateOut() }

    /** Card near the bottom of the screen. It never takes focus and lets touches through. */
    fun showBlocked(title: String, subtitle: String, actionLabel: String?, onAction: () -> Unit) {
        dismiss()
        try {
            val ctx = ContextThemeWrapper(service, R.style.Theme_Focus)
            // Added straight to WindowManager, so there is no parent to inflate against.
            @SuppressLint("InflateParams")
            val view = LayoutInflater.from(ctx).inflate(R.layout.overlay_guard_feedback, null)
            view.findViewById<TextView>(R.id.tv_guard_title).text = title
            view.findViewById<TextView>(R.id.tv_guard_subtitle).text = subtitle
            view.findViewById<FocusLogoView>(R.id.logo_guard).apply {
                hapticsOnImpact = false
                showOrbit = false
                setActive(false, animate = false)
                post { setActive(true) }
            }
            val button = view.findViewById<Button>(R.id.btn_guard_pass)
            if (actionLabel == null) {
                button.visibility = View.GONE
            } else {
                button.text = actionLabel
                button.setOnClickListener {
                    onAction()
                    animateOut()
                }
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.BOTTOM
                y = (BOTTOM_OFFSET_DP * service.resources.displayMetrics.density).toInt()
            }
            windowManager.addView(view, params)
            card = view

            val lifetime = if (actionLabel == null) SHORT_MS else LONG_MS
            view.translationY = 80f * service.resources.displayMetrics.density
            view.alpha = 0f
            view.animate().translationY(0f).alpha(1f).setDuration(360).setInterpolator(EASE_OUT).start()
            view.findViewById<ProgressBar>(R.id.progress_guard_timeout)?.let { bar ->
                bar.max = 1000
                bar.progress = 1000
                ObjectAnimator.ofInt(bar, "progress", 1000, 0).apply {
                    duration = lifetime
                    interpolator = LinearInterpolator()
                    start()
                }
            }
            main.postDelayed(hideCard, lifetime)
        } catch (e: Exception) {
            Log.w(TAG, "Overlay failed, falling back to a toast: ${e.message}")
            toast("$title · $subtitle")
        }
    }

    private fun animateOut() {
        val view = card ?: return
        main.removeCallbacks(hideCard)
        view.animate()
            .translationY(60f * service.resources.displayMetrics.density)
            .alpha(0f)
            .setDuration(240)
            .setInterpolator(EASE_IN)
            .withEndAction { if (card === view) dismiss() }
            .start()
    }

    fun dismiss() {
        main.removeCallbacks(hideCard)
        card?.let { runCatching { windowManager.removeView(it) } }
        card = null
    }

    fun toast(message: String) {
        Toast.makeText(service, message, Toast.LENGTH_SHORT).show()
    }

    /** A short tick so the user feels that Focus stepped in. */
    fun tick() {
        val vibrator = service.getSystemService(Vibrator::class.java) ?: return
        if (!vibrator.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            } else {
                vibrator.vibrate(VibrationEffect.createOneShot(18, 120))
            }
        }
    }

    fun showNudge(packageName: String, appName: String, minutes: Int) {
        val intent = Intent(service, ScrollNudgeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(ScrollNudgeActivity.EXTRA_PACKAGE, packageName)
            .putExtra(ScrollNudgeActivity.EXTRA_APP_NAME, appName)
            .putExtra(ScrollNudgeActivity.EXTRA_MINUTES, minutes)
        runCatching { service.startActivity(intent) }
            .onFailure { Log.w(TAG, "Could not show the scroll nudge: ${it.message}") }
    }

    companion object {
        private const val TAG = "GuardFeedback"
        private const val BOTTOM_OFFSET_DP = 92
        private const val SHORT_MS = 2_400L
        private const val LONG_MS = 4_200L
        private val EASE_OUT = PathInterpolator(0.2f, 0f, 0f, 1f)
        private val EASE_IN = PathInterpolator(0.4f, 0f, 1f, 1f)
    }
}
