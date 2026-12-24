package com.aryanvbw.focus.guard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import com.aryanvbw.focus.R
import com.aryanvbw.focus.ui.guard.ScrollNudgeActivity

/** Main-thread UI shown by the guard: the "blocked" card, toasts and the scroll nudge. */
class GuardFeedback(private val service: AccessibilityService) {

    private val main = Handler(Looper.getMainLooper())
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private var card: View? = null
    private val hideCard = Runnable { dismiss() }

    /** Small card near the bottom of the screen. It never takes focus and lets touches through. */
    fun showBlocked(title: String, subtitle: String, actionLabel: String?, onAction: () -> Unit) {
        dismiss()
        try {
            val ctx = ContextThemeWrapper(service, R.style.Theme_Focus)
            val view = LayoutInflater.from(ctx).inflate(R.layout.overlay_guard_feedback, null)
            view.findViewById<TextView>(R.id.tv_guard_title).text = title
            view.findViewById<TextView>(R.id.tv_guard_subtitle).text = subtitle
            val button = view.findViewById<Button>(R.id.btn_guard_pass)
            if (actionLabel == null) {
                button.visibility = View.GONE
            } else {
                button.text = actionLabel
                button.setOnClickListener {
                    onAction()
                    dismiss()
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
            main.postDelayed(hideCard, if (actionLabel == null) SHORT_MS else LONG_MS)
        } catch (e: Exception) {
            Log.w(TAG, "Overlay failed, falling back to a toast: ${e.message}")
            toast("$title · $subtitle")
        }
    }

    fun dismiss() {
        main.removeCallbacks(hideCard)
        card?.let { runCatching { windowManager.removeView(it) } }
        card = null
    }

    fun toast(message: String) {
        Toast.makeText(service, message, Toast.LENGTH_SHORT).show()
    }

    fun showNudge(packageName: String, appName: String, minutes: Int) {
        val intent = Intent(service, ScrollNudgeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            .putExtra(ScrollNudgeActivity.EXTRA_PACKAGE, packageName)
            .putExtra(ScrollNudgeActivity.EXTRA_APP_NAME, appName)
            .putExtra(ScrollNudgeActivity.EXTRA_MINUTES, minutes)
        runCatching { service.startActivity(intent) }
            .onFailure { Log.w(TAG, "Could not show the scroll nudge: ${it.message}") }
    }

    companion object {
        private const val TAG = "GuardFeedback"
        private const val BOTTOM_OFFSET_DP = 88
        private const val SHORT_MS = 2_200L
        private const val LONG_MS = 4_000L
    }
}
