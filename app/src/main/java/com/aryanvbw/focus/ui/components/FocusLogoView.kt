package com.aryanvbw.focus.ui.components

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import com.aryanvbw.focus.R
import kotlin.math.min
import kotlin.math.sin

/**
 * The Focus mark: a target with scope ticks, a bullseye and an arrow, drawn in Iris.
 *
 * One view covers every place the logo moves:
 * - [playIntro]: rings draw in, ticks and bullseye pop, the arrow strikes, a shockwave rolls out.
 * - [setActive]: "lock on" (arrow strike plus glow) or "release" (arrow leaves, rings go quiet).
 * - [setIdle]: slow breathing glow and an orbiting dashed ring while protection is on.
 * - [progress]: a progress ring around the mark, for focus sessions.
 * - [startBreathing]: a paced inhale/exhale guide, for the scroll nudge.
 * - [celebrate]: a finished session, the strike again and then a calm release.
 *
 * Geometry lives in a 100 x 100 box centred in the view.
 */
class FocusLogoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    // ---- animated state (0..1 unless noted) ----
    private var outer = 1f
    private var inner = 1f
    private var ticks = 1f
    private var dot = 1f
    private var arrow = 1f // 1 = stuck in the bullseye, 0 = far away
    private var arrowAlpha = 1f
    private var shock = 0f
    private var kick = 1f // scale multiplier
    private var activeFraction = 1f
    private var glow = 0f
    private var orbitAngle = 0f
    private var breath = 1f // ring scale while breathing

    /** Session progress 0..1 drawn as a ring; negative hides it. */
    var progress: Float = -1f
        set(value) {
            field = value
            invalidate()
        }

    /** Draw the orbiting dashed ring while idle and active. */
    var showOrbit: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    var hapticsOnImpact: Boolean = true

    var isActive: Boolean = true
        private set

    private val brand = ContextCompat.getColor(context, R.color.iris_500)
    private val brandLight = ContextCompat.getColor(context, R.color.iris_300)
    private val brandDeep = ContextCompat.getColor(context, R.color.iris_700)
    private val muted = ContextCompat.getColor(context, R.color.ink_600)
    private val mutedLight = ContextCompat.getColor(context, R.color.ink_500)
    private val track = ContextCompat.getColor(context, R.color.ink_800)
    private val arrowColor = ContextCompat.getColor(context, R.color.iris_50)

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        shader = LinearGradient(12f, 12f, 88f, 88f, brandLight, brandDeep, Shader.TileMode.CLAMP)
    }
    private val mutedRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        shader = LinearGradient(12f, 12f, 88f, 88f, mutedLight, muted, Shader.TileMode.CLAMP)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = SHAFT
        color = arrowColor
    }
    private val featherPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = arrowColor
    }
    private val cutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = SHAFT + 5f
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            50f, 50f, 50f,
            intArrayOf(withAlpha(brand, 0.34f), withAlpha(brand, 0.12f), withAlpha(brand, 0f)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    private val orbitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.1f
        strokeCap = Paint.Cap.ROUND
        color = brandLight
        pathEffect = DashPathEffect(floatArrayOf(1.6f, 4.2f), 0f)
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        color = track
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        strokeCap = Paint.Cap.ROUND
        shader = LinearGradient(12f, 12f, 88f, 88f, brandLight, brand, Shader.TileMode.CLAMP)
    }
    private val shockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = brandLight
    }

    private val oval = RectF()
    private val tickPath = Path()
    private val featherPath = Path()

    private var intro: Animator? = null
    private var stateAnim: Animator? = null
    private var glowAnim: ValueAnimator? = null
    private var orbitAnim: ValueAnimator? = null
    private var breathAnim: Animator? = null
    private var idleWanted = false

    init {
        // CLEAR needs an offscreen layer to cut only our own pixels.
        setLayerType(LAYER_TYPE_HARDWARE, null)
        isClickable = false
    }

    // ------------------------------------------------------------------ public API

    /** Full entrance: rings, ticks, bullseye, arrow strike, shockwave. About 1.6 s. */
    fun playIntro(onImpact: (() -> Unit)? = null, onEnd: (() -> Unit)? = null) {
        removeCallbacks(release)
        cancelAll()
        outer = 0f; inner = 0f; ticks = 0f; dot = 0f; arrow = 0f; arrowAlpha = 0f; shock = 0f
        kick = 1f; activeFraction = 1f; isActive = true
        val set = AnimatorSet()
        set.playTogether(
            anim(0, 620, EASE_OUT) { outer = it },
            anim(160, 560, EASE_OUT) { inner = it },
            anim(420, 420, OvershootInterpolator(2.2f)) { ticks = it },
            anim(560, 360, OvershootInterpolator(3f)) { dot = it },
            strike(860, onImpact),
        )
        set.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) { cancelled = true }
            override fun onAnimationEnd(animation: Animator) {
                if (cancelled) return // whoever cancelled decides what comes next
                if (idleWanted) startIdleLoops()
                onEnd?.invoke()
            }
        })
        intro = set
        set.start()
    }

    /** Animate to on (lock on: arrow strike, glow) or off (release: arrow leaves, rings mute). */
    fun setActive(active: Boolean, animate: Boolean = true, onImpact: (() -> Unit)? = null) {
        removeCallbacks(release)
        if (intro?.isRunning == true) {
            if (active == isActive) return // the intro already ends locked on
            intro?.cancel()
            outer = 1f; inner = 1f; ticks = 1f; dot = 1f; shock = 0f; kick = 1f
        }
        if (active == isActive && stateAnim?.isRunning != true) {
            if (!animate) snapTo(active)
            return
        }
        isActive = active
        stateAnim?.cancel()
        if (!animate) {
            snapTo(active)
            return
        }
        val set = AnimatorSet()
        if (active) {
            arrow = 0f
            arrowAlpha = 0f
            set.playTogether(
                anim(0, 380, EASE_OUT, from = activeFraction) { activeFraction = it },
                strike(120, onImpact),
            )
        } else {
            set.playTogether(
                anim(0, 420, EASE_IN_OUT, from = activeFraction, to = 0f) { activeFraction = it },
                anim(0, 360, EASE_IN, from = arrow, to = 0f) { arrow = it; arrowAlpha = it },
                anim(0, 300, EASE_OUT, from = glow, to = 0f) { glow = it },
            )
        }
        set.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (isActive && idleWanted) startIdleLoops() else stopIdleLoops()
            }
        })
        stateAnim = set
        set.start()
    }

    /**
     * A finished focus session: the full strike and shockwave, a short hold, then a calm
     * release to the resting state. With [rest] false the mark stays locked on, for when
     * Focus Mode is still on by hand. Any later [setActive] or [playIntro] cancels the release.
     */
    fun celebrate(rest: Boolean = true, holdMs: Long = 900) {
        idleWanted = !rest && idleWanted
        playIntro(onEnd = { if (rest) postDelayed(release, holdMs) })
    }

    private val release = Runnable { if (isAttachedToWindow) setActive(false) }

    /** Breathing glow and orbit while active. Safe to call repeatedly. */
    fun setIdle(enabled: Boolean) {
        idleWanted = enabled
        if (enabled && isActive && intro?.isRunning != true) startIdleLoops() else if (!enabled) stopIdleLoops()
    }

    /** Paced breathing for the nudge screen. [onPhase] gets true on inhale, false on exhale. */
    fun startBreathing(inhaleMs: Long = 4000, exhaleMs: Long = 5000, onPhase: (Boolean) -> Unit = {}) {
        stopBreathing()
        showOrbit = false
        val inhale = ValueAnimator.ofFloat(0.84f, 1f).apply {
            duration = inhaleMs
            interpolator = EASE_IN_OUT
            addUpdateListener { breath = it.animatedValue as Float; glow = (breath - 0.84f) / 0.16f; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationStart(animation: Animator) = onPhase(true)
            })
        }
        val exhale = ValueAnimator.ofFloat(1f, 0.84f).apply {
            duration = exhaleMs
            interpolator = EASE_IN_OUT
            addUpdateListener { breath = it.animatedValue as Float; glow = (breath - 0.84f) / 0.16f; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationStart(animation: Animator) = onPhase(false)
            })
        }
        val cycle = AnimatorSet().apply { playSequentially(inhale, exhale) }
        cycle.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) { cancelled = true }
            override fun onAnimationEnd(animation: Animator) { if (!cancelled) animation.start() }
        })
        breathAnim = cycle
        cycle.start()
    }

    fun stopBreathing() {
        breathAnim?.cancel()
        breathAnim = null
        breath = 1f
        invalidate()
    }

    // ------------------------------------------------------------------ drawing

    override fun onDraw(canvas: Canvas) {
        val size = min(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom).toFloat()
        if (size <= 0f) return
        val scale = size / 100f
        canvas.save()
        canvas.translate(
            paddingLeft + (width - paddingLeft - paddingRight - size) / 2f,
            paddingTop + (height - paddingTop - paddingBottom - size) / 2f,
        )
        canvas.scale(scale, scale)

        // Glow behind everything.
        val glowAlpha = (0.55f + 0.45f * glow) * activeFraction
        if (glowAlpha > 0.01f) {
            glowPaint.alpha = (255 * glowAlpha).toInt()
            canvas.save()
            val g = 1f + 0.06f * glow
            canvas.scale(g, g, 50f, 50f)
            canvas.drawCircle(50f, 50f, 50f, glowPaint)
            canvas.restore()
        }

        // Progress ring, or the orbit while idle.
        if (progress >= 0f) {
            oval.set(3f, 3f, 97f, 97f)
            canvas.drawOval(oval, trackPaint)
            canvas.drawArc(oval, -90f, 360f * progress.coerceIn(0f, 1f), false, progressPaint)
        } else if (showOrbit && activeFraction > 0.01f) {
            orbitPaint.alpha = (150 * activeFraction).toInt()
            canvas.save()
            canvas.rotate(orbitAngle, 50f, 50f)
            canvas.drawCircle(50f, 50f, 47f, orbitPaint)
            canvas.restore()
        }

        // Mark: rings, ticks, bullseye, then cut a channel for the arrow.
        canvas.save()
        val k = kick * breath
        canvas.scale(k, k, 50f, 50f)
        drawMark(canvas, mutedRingPaint, muted, 1f - activeFraction)
        drawMark(canvas, ringPaint, brand, activeFraction)

        val reach = (1f - arrow) * FLY_DISTANCE
        if (arrowAlpha > 0.01f && arrow > 0.02f) {
            val a = arrowStart(reach + CUT_FROM)
            val b = arrowStart(reach + CUT_TO)
            canvas.drawLine(a, a, b, b, cutPaint)
        }
        drawArrow(canvas, reach)
        canvas.restore()

        // Impact shockwave.
        if (shock > 0f && shock < 1f) {
            shockPaint.alpha = (200 * (1f - shock)).toInt()
            shockPaint.strokeWidth = 2.4f * (1f - shock) + 0.4f
            canvas.drawCircle(50f, 50f, 6f + 44f * shock, shockPaint)
        }
        canvas.restore()
    }

    private fun drawMark(canvas: Canvas, ring: Paint, solid: Int, alpha: Float) {
        if (alpha <= 0.01f) return
        val a = (255 * alpha).toInt()
        ring.alpha = a
        ring.strokeWidth = OUTER_STROKE
        oval.set(50f - OUTER_R, 50f - OUTER_R, 50f + OUTER_R, 50f + OUTER_R)
        if (outer >= 1f) canvas.drawOval(oval, ring) else if (outer > 0f) canvas.drawArc(oval, -90f, 360f * outer, false, ring)

        ring.strokeWidth = INNER_STROKE
        oval.set(50f - INNER_R, 50f - INNER_R, 50f + INNER_R, 50f + INNER_R)
        if (inner >= 1f) canvas.drawOval(oval, ring) else if (inner > 0f) canvas.drawArc(oval, 90f, -360f * inner, false, ring)

        if (ticks > 0f) {
            fillPaint.shader = ring.shader
            fillPaint.alpha = a
            for (i in 0 until 4) {
                canvas.save()
                canvas.rotate(90f * i, 50f, 50f)
                val baseY = 50f - (OUTER_R - OUTER_STROKE / 2f) + 0.6f
                val tipY = baseY + TICK_LEN * ticks
                tickPath.reset()
                tickPath.moveTo(50f - TICK_HALF * ticks, baseY - 0.8f)
                tickPath.lineTo(50f + TICK_HALF * ticks, baseY - 0.8f)
                tickPath.lineTo(50f, tipY)
                tickPath.close()
                canvas.drawPath(tickPath, fillPaint)
                canvas.restore()
            }
        }
        if (dot > 0f) {
            fillPaint.shader = null
            fillPaint.color = if (ring === ringPaint) arrowColor else solid
            fillPaint.alpha = a
            canvas.drawCircle(50f, 50f, DOT_R * dot, fillPaint)
        }
    }

    private fun drawArrow(canvas: Canvas, reach: Float) {
        if (arrowAlpha <= 0.01f) return
        val alpha = (255 * arrowAlpha).toInt()
        arrowPaint.alpha = alpha
        featherPaint.alpha = alpha
        val tip = arrowStart(reach + 1.5f)
        val tail = arrowStart(reach + TAIL)
        canvas.drawLine(tip, tip, tail, tail, arrowPaint)

        // Fletching: two angled feathers either side of the shaft.
        featherPath.reset()
        feather(reach, +1f)
        feather(reach, -1f)
        canvas.drawPath(featherPath, featherPaint)
    }

    private fun feather(reach: Float, side: Float) {
        // Direction toward the tail is (-1,-1)/sqrt2; perpendicular is (1,-1)/sqrt2.
        fun pt(dist: Float, offset: Float): Pair<Float, Float> {
            val d = (reach + dist) * INV_SQRT2
            val o = offset * side * INV_SQRT2
            return (50f - d + o) to (50f - d - o)
        }
        val (x1, y1) = pt(37f, 0f)
        val (x2, y2) = pt(43f, 7f)
        val (x3, y3) = pt(53f, 7f)
        val (x4, y4) = pt(47f, 0f)
        featherPath.moveTo(x1, y1)
        featherPath.lineTo(x2, y2)
        featherPath.lineTo(x3, y3)
        featherPath.lineTo(x4, y4)
        featherPath.close()
    }

    /** Point at [dist] from the centre along the arrow's axis (toward the top-left); x == y. */
    private fun arrowStart(dist: Float): Float = 50f - dist * INV_SQRT2

    // ------------------------------------------------------------------ animation helpers

    private fun strike(delay: Long, onImpact: (() -> Unit)?): Animator {
        val fly = anim(delay, 300, PathInterpolator(0.3f, 0f, 0.1f, 1f)) {
            arrow = it
            arrowAlpha = (it * 3f).coerceAtMost(1f)
        }
        val impact = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = delay + 300
            duration = 520
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                val t = it.animatedValue as Float
                shock = t
                // A damped kick: squeeze then settle.
                kick = 1f - 0.07f * sin(t * Math.PI.toFloat()) * (1f - t)
                glow = (1f - t) * 0.9f
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationStart(animation: Animator) {
                    if (hapticsOnImpact) buzz()
                    onImpact?.invoke()
                }
                override fun onAnimationEnd(animation: Animator) {
                    shock = 0f
                    kick = 1f
                }
            })
        }
        return AnimatorSet().apply { playTogether(fly, impact) }
    }

    private fun anim(
        delay: Long,
        duration: Long,
        interpolator: android.animation.TimeInterpolator,
        from: Float = 0f,
        to: Float = 1f,
        update: (Float) -> Unit,
    ): ValueAnimator = ValueAnimator.ofFloat(from, to).apply {
        startDelay = delay
        this.duration = duration
        this.interpolator = interpolator
        addUpdateListener {
            update(it.animatedValue as Float)
            invalidate()
        }
    }

    private fun startIdleLoops() {
        if (glowAnim == null) {
            glowAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 2600
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                interpolator = EASE_IN_OUT
                addUpdateListener { glow = it.animatedValue as Float; invalidate() }
                start()
            }
        }
        if (orbitAnim == null) {
            orbitAnim = ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 24_000
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener { orbitAngle = it.animatedValue as Float; invalidate() }
                start()
            }
        }
    }

    private fun stopIdleLoops() {
        glowAnim?.cancel()
        glowAnim = null
        orbitAnim?.cancel()
        orbitAnim = null
        if (!isActive) glow = 0f
        invalidate()
    }

    private fun snapTo(active: Boolean) {
        isActive = active
        outer = 1f; inner = 1f; ticks = 1f; dot = 1f; shock = 0f; kick = 1f
        arrow = if (active) 1f else 0f
        arrowAlpha = arrow
        activeFraction = arrow
        if (active && idleWanted) startIdleLoops() else stopIdleLoops()
        invalidate()
    }

    private fun cancelAll() {
        intro?.cancel()
        stateAnim?.cancel()
        stopIdleLoops()
    }

    private fun buzz() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        performHapticFeedback(constant)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (idleWanted && isActive) startIdleLoops()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(release)
        intro?.cancel()
        stateAnim?.cancel()
        breathAnim?.cancel()
        stopIdleLoops()
        super.onDetachedFromWindow()
    }

    companion object {
        private const val OUTER_R = 36f
        private const val OUTER_STROKE = 9f
        private const val INNER_R = 19f
        private const val INNER_STROKE = 8f
        private const val DOT_R = 5.5f
        private const val TICK_LEN = 6.5f
        private const val TICK_HALF = 3.6f
        private const val SHAFT = 4.6f
        private const val TAIL = 50f
        private const val CUT_FROM = 8f
        private const val CUT_TO = 45f
        private const val FLY_DISTANCE = 75f
        private const val INV_SQRT2 = 0.70710677f

        private val EASE_OUT = PathInterpolator(0.2f, 0f, 0f, 1f)
        private val EASE_IN = PathInterpolator(0.4f, 0f, 1f, 1f)
        private val EASE_IN_OUT = PathInterpolator(0.45f, 0f, 0.25f, 1f)

        private fun withAlpha(color: Int, alpha: Float): Int =
            (color and 0x00FFFFFF) or ((255 * alpha).toInt() shl 24)
    }
}
