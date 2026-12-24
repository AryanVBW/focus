package com.aryanvbw.focus.ui.common

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import com.aryanvbw.focus.R
import com.google.android.material.snackbar.Snackbar
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/** Shared motion curves: "emphasized decelerate" for entrances, standard for everything else. */
object Motion {
    val enter = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
    val standard = PathInterpolator(0.2f, 0f, 0f, 1f)
    val exit = PathInterpolator(0.3f, 0f, 0.8f, 0.15f)
}

/** Adds the system-bar insets to this view's padding, keeping the padding it already has. */
fun View.padForSystemBars(top: Boolean = true, bottom: Boolean = false) {
    val start = paddingTop
    val end = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        v.updatePadding(
            top = if (top) start + bars.top else start,
            bottom = if (bottom) end + bars.bottom else end,
        )
        insets
    }
    ViewCompat.requestApplyInsets(this)
}

/** Counts a number up from 0 (or [from]) the first time it is shown. */
fun TextView.countUp(to: Int, from: Int = 0, durationMs: Long = 700, format: (Int) -> String = { it.toString() }) {
    if (to <= from) {
        text = format(to)
        return
    }
    ValueAnimator.ofInt(from, to).apply {
        duration = durationMs
        interpolator = Motion.standard
        addUpdateListener { text = format(it.animatedValue as Int) }
        start()
    }
}

/** Children of [group] rise and fade in one after another. */
fun staggerIn(group: ViewGroup, startDelay: Long = 60, step: Long = 45) {
    val dy = 18f * group.resources.displayMetrics.density
    for (i in 0 until group.childCount) {
        val child = group.getChildAt(i)
        if (child.visibility != View.VISIBLE) continue
        child.alpha = 0f
        child.translationY = dy
        child.animate()
            .alpha(1f).translationY(0f)
            .setStartDelay(startDelay + i * step)
            .setDuration(420)
            .setInterpolator(Motion.enter)
            .start()
    }
}

/** Light tick for toggles and selections. */
fun View.tick() {
    performHapticFeedback(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) HapticFeedbackConstants.SEGMENT_TICK
        else HapticFeedbackConstants.CLOCK_TICK
    )
}

/** Stronger confirm for "on" moments (Focus Mode on, session done). */
fun View.confirm() {
    performHapticFeedback(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
        else HapticFeedbackConstants.VIRTUAL_KEY
    )
}

/** A snackbar that sits above the bottom navigation instead of covering it. */
fun Fragment.snack(text: CharSequence) {
    val root = view ?: return
    Snackbar.make(root, text, Snackbar.LENGTH_LONG).apply {
        activity?.findViewById<View>(R.id.nav_view)?.let { anchorView = it }
    }.show()
}

/** App icons are shown in greyscale so the screen keeps one hue. */
fun Drawable.greyscale(): Drawable = mutate().apply {
    colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    alpha = 230
}

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
