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
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import com.aryanvbw.focus.R
import com.aryanvbw.focus.ui.theme.themeColor
import kotlin.math.min
import kotlin.math.sin

/**
 * The Focus mark: a target with scope ticks and a bullseye, drawn in the palette's accent.
 *
 * One view covers every place the logo moves:
 * - [playIntro]: rings draw in, ticks and bullseye pop, then it locks on with a shockwave.
 * - [setActive]: "lock on" (ticks snap in, shockwave, glow) or "release" (rings go quiet).
 * - [setIdle]: slow breathing glow and an orbiting dashed ring while protection is on.
 * - [electric]: while active, a lightning bolt beats in the centre, waves spread from the mark
 *   and lightning arcs crackle around it on each beat (Home's Focus Mode switch). It runs on
 *   its own frame clock, so it moves even when the phone's animations are off; with [moves]
 *   false it holds one still frame.
 * - [startBreathing]: a paced inhale/exhale guide, for the scroll nudge.
 *
 * Geometry lives in a 100 x 100 box centred inside the padding. Waves and lightning reach into
 * the padding, so give an [electric] mark about a quarter of its size as padding.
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
    private var shock = 0f
    private var kick = 1f // scale multiplier
    private var activeFraction = 1f
    private var glow = 0f
    private var orbitAngle = 0f
    private var breath = 1f // ring scale while breathing
    private var beat = 0f // heartbeat envelope
    private var flash = 0f // lightning brightness
    private var beatCount = 0
    private var wavePhase = -1f // continuous beat clock for the waves; negative hides them

    /** Draw the orbiting dashed ring while idle and active. */
    var showOrbit: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    /** Bolt, waves and lightning while active (the Home mark). */
    var electric: Boolean = false
        set(value) {
            field = value
            val wasRunning = orbitAnim != null || moving
            stopIdleLoops()
            if (wasRunning) startIdleLoops()
            invalidate()
        }

    /** Whether the [electric] mark moves. The user can turn this off in Settings. */
    var moves: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            stopIdleLoops()
            if (idleWanted && isActive) startIdleLoops()
        }

    var hapticsOnImpact: Boolean = true

    var isActive: Boolean = true
        private set

    private val brand = context.themeColor(R.attr.fxAccent500)
    private val brandLight = context.themeColor(R.attr.fxAccent300)
    private val muted = context.themeColor(R.attr.fxNeutral600)
    private val mutedLight = context.themeColor(R.attr.fxNeutral500)
    private val highlight = context.themeColor(R.attr.fxAccent50)
    private val markStart = context.themeColor(R.attr.fxMarkStart)
    private val markEnd = context.themeColor(R.attr.fxMarkEnd)

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        shader = LinearGradient(12f, 12f, 88f, 88f, markStart, markEnd, Shader.TileMode.CLAMP)
    }
    private val mutedRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        shader = LinearGradient(12f, 12f, 88f, 88f, mutedLight, muted, Shader.TileMode.CLAMP)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeWidth = 1.6f // rounds the bolt's corners
        strokeJoin = Paint.Join.ROUND
        color = highlight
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
    private val shockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = brandLight
    }
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = brandLight
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val arcPath = Path()

    private val oval = RectF()
    private val tickPath = Path()
    private val boltPath = Path().apply {
        moveTo(52.5f, 38f)
        lineTo(43.5f, 51.5f)
        lineTo(49f, 51.5f)
        lineTo(47.5f, 62f)
        lineTo(56.5f, 48.5f)
        lineTo(51f, 48.5f)
        close()
    }

    private var intro: Animator? = null
    private var stateAnim: Animator? = null
    private var glowAnim: ValueAnimator? = null
    private var motionStart = 0L
    private var moving = false
    private var crackle = 0 // steps a few times per flash, so the arcs jump like electricity
    private val motionFrame = object : Runnable {
        override fun run() {
            if (!moving) return
            beatAt(SystemClock.uptimeMillis() - motionStart)
            invalidate()
            postOnAnimation(this)
        }
    }
    private var orbitAnim: ValueAnimator? = null
    private var breathAnim: Animator? = null
    private var breathStep: Runnable? = null // paces the breathing when animations are off
    private var idleWanted = false

    init {
        isClickable = false
    }

    // ------------------------------------------------------------------ public API

    /** Full entrance: rings, ticks, bullseye, lock-on shockwave. About 1.4 s. */
    fun playIntro(onImpact: (() -> Unit)? = null, onEnd: (() -> Unit)? = null) {
        cancelAll()
        outer = 0f; inner = 0f; ticks = 0f; dot = 0f; shock = 0f
        kick = 1f; activeFraction = 1f; isActive = true
        val set = AnimatorSet()
        set.playTogether(
            anim(0, 620, EASE_OUT) { outer = it },
            anim(160, 560, EASE_OUT) { inner = it },
            anim(420, 420, OvershootInterpolator(2.2f)) { ticks = it },
            anim(560, 360, OvershootInterpolator(3f)) { dot = it },
            lockPulse(900, onImpact),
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

    /** Animate to on (lock on: ticks snap in, shockwave, glow) or off (release: rings mute). */
    fun setActive(active: Boolean, animate: Boolean = true, onImpact: (() -> Unit)? = null) {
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
            set.playTogether(
                anim(0, 380, EASE_OUT, from = activeFraction) { activeFraction = it },
                anim(0, 420, OvershootInterpolator(3f), from = 0.35f) { ticks = it },
                anim(0, 420, OvershootInterpolator(3f), from = 0.2f) { dot = it },
                lockPulse(160, onImpact),
            )
        } else {
            stopIdleLoops()
            set.playTogether(
                anim(0, 420, EASE_IN_OUT, from = activeFraction, to = 0f) { activeFraction = it },
                anim(0, 300, EASE_OUT, from = glow, to = 0f) { glow = it },
            )
        }
        set.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) { cancelled = true }
            override fun onAnimationEnd(animation: Animator) {
                if (cancelled) return
                ticks = 1f; dot = 1f
                if (isActive && idleWanted) startIdleLoops() else stopIdleLoops()
            }
        })
        stateAnim = set
        set.start()
    }

    /** Breathing glow (or heartbeat) and orbit while active. Safe to call repeatedly. */
    fun setIdle(enabled: Boolean) {
        idleWanted = enabled
        if (enabled && isActive && intro?.isRunning != true) startIdleLoops() else if (!enabled) stopIdleLoops()
    }

    /** Paced breathing for the nudge screen. [onPhase] gets true on inhale, false on exhale. */
    fun startBreathing(inhaleMs: Long = 4000, exhaleMs: Long = 5000, onPhase: (Boolean) -> Unit = {}) {
        stopBreathing()
        showOrbit = false
        // With animations off an animator ends at once, and restarting it would spin every frame.
        if (!ValueAnimator.areAnimatorsEnabled()) {
            stepBreath(true, inhaleMs, exhaleMs, onPhase)
            return
        }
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
        breathStep?.let(::removeCallbacks)
        breathStep = null
        breathAnim?.cancel()
        breathAnim = null
        breath = 1f
        invalidate()
    }

    /** One phase of the guide without motion: the circle steps to its size and waits there. */
    private fun stepBreath(inhale: Boolean, inhaleMs: Long, exhaleMs: Long, onPhase: (Boolean) -> Unit) {
        breath = if (inhale) 1f else 0.84f
        glow = if (inhale) 1f else 0f
        invalidate()
        onPhase(inhale)
        val next = Runnable { stepBreath(!inhale, inhaleMs, exhaleMs, onPhase) }
        breathStep = next
        postDelayed(next, if (inhale) inhaleMs else exhaleMs)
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

        // Waves spreading from the mark, three at a time, in step with the heartbeat.
        if (wavePhase >= 0f && activeFraction > 0.01f) {
            for (i in 0 until 3) {
                val t = (wavePhase / 2f + i / 3f) % 1f
                val fade = (1f - t) * kotlin.math.sqrt(1f - t)
                wavePaint.alpha = (105 * fade * activeFraction).toInt()
                wavePaint.strokeWidth = 2.4f * (1f - t) + 0.5f
                canvas.drawCircle(50f, 50f, WAVE_FROM + (WAVE_TO - WAVE_FROM) * t, wavePaint)
            }
        }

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

        // Orbit while idle; an electric mark has its waves instead.
        if (showOrbit && !electric && activeFraction > 0.01f) {
            orbitPaint.alpha = (150 * activeFraction).toInt()
            canvas.save()
            canvas.rotate(orbitAngle, 50f, 50f)
            canvas.drawCircle(50f, 50f, 47f, orbitPaint)
            canvas.restore()
        }

        // Mark: rings, ticks and bullseye (or bolt).
        canvas.save()
        val k = kick * breath * (1f + 0.018f * beat)
        canvas.scale(k, k, 50f, 50f)
        drawMark(canvas, mutedRingPaint, muted, 1f - activeFraction, centreDot = true)
        drawMark(canvas, ringPaint, highlight, activeFraction, centreDot = !electric)
        if (electric) drawBolt(canvas)
        canvas.restore()

        if (flash > 0.01f && activeFraction > 0.01f) drawLightning(canvas)

        // Lock-on shockwave.
        if (shock > 0f && shock < 1f) {
            shockPaint.alpha = (200 * (1f - shock)).toInt()
            shockPaint.strokeWidth = 2.4f * (1f - shock) + 0.4f
            canvas.drawCircle(50f, 50f, 6f + 44f * shock, shockPaint)
        }
        canvas.restore()
    }

    private fun drawMark(canvas: Canvas, ring: Paint, dotColor: Int, alpha: Float, centreDot: Boolean) {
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
        if (centreDot && dot > 0f) {
            fillPaint.shader = null
            fillPaint.color = dotColor
            fillPaint.alpha = a
            canvas.drawCircle(50f, 50f, DOT_R * dot, fillPaint)
        }
    }

    private fun drawBolt(canvas: Canvas) {
        if (activeFraction <= 0.01f || dot <= 0f) return
        boltPaint.alpha = (255 * activeFraction).toInt()
        val s = dot * (1f + 0.16f * beat)
        canvas.save()
        canvas.scale(s, s, 50f, 50f)
        canvas.drawPath(boltPath, boltPaint)
        canvas.restore()
    }

    /**
     * Three thin lightning arcs just outside the mark. Their places come from the beat count,
     * so each beat strikes somewhere new, and they hold still while a flash fades.
     */
    private fun drawLightning(canvas: Canvas) {
        val flicker = 0.75f + 0.25f * sin(flash * 40f)
        val strength = flash * flicker * activeFraction
        for (k in 0 until 3) {
            val angle = Math.toRadians(((beatCount * 137.5f) + k * 120f + (k * 23f)).toDouble() % 360.0)
            val dx = kotlin.math.cos(angle).toFloat()
            val dy = kotlin.math.sin(angle).toFloat()
            arcPath.reset()
            for (step in 0..ARC_STEPS) {
                val t = step / ARC_STEPS.toFloat()
                val r = ARC_FROM + (ARC_TO - ARC_FROM) * t
                // zig-zag across the radius, different for every arc and crackle step
                val side = if (step == 0 || step == ARC_STEPS) 0f
                else (if (step % 2 == 0) -1f else 1f) * (1.6f + ((crackle * 5 + k * 3 + step * 2) % 4))
                val x = 50f + dx * r - dy * side
                val y = 50f + dy * r + dx * side
                if (step == 0) arcPath.moveTo(x, y) else arcPath.lineTo(x, y)
            }
            arcPaint.color = brandLight // soft glow under a bright core
            arcPaint.alpha = (70 * strength).toInt()
            arcPaint.strokeWidth = 3.4f
            canvas.drawPath(arcPath, arcPaint)
            arcPaint.color = highlight
            arcPaint.alpha = (225 * strength).toInt()
            arcPaint.strokeWidth = 1.05f
            canvas.drawPath(arcPath, arcPaint)
        }
    }

    // ------------------------------------------------------------------ animation helpers

    /** The moment the mark locks on: a shockwave, a small damped squeeze, a glow and a buzz. */
    private fun lockPulse(delay: Long, onImpact: (() -> Unit)?): Animator = ValueAnimator.ofFloat(0f, 1f).apply {
        startDelay = delay
        duration = 520
        interpolator = DecelerateInterpolator(1.6f)
        addUpdateListener {
            val t = it.animatedValue as Float
            shock = t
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
        if (electric) {
            startMotion()
            return
        }
        // With animations turned off (accessibility or battery saver) the mark stays still.
        if (!ValueAnimator.areAnimatorsEnabled()) return
        if (glowAnim == null) glowAnim = loop(2600, EASE_IN_OUT, ValueAnimator.REVERSE) { glow = it }
        if (orbitAnim == null) {
            orbitAnim = loop(24_000, LinearInterpolator()) { orbitAngle = 360f * it }
        }
    }

    /**
     * Waves, heartbeat and lightning, timed by the clock. A ValueAnimator would stop with the
     * phone's animation setting; this one only stops when the user turns [moves] off.
     */
    private fun startMotion() {
        if (!moves) {
            // One frame of waves and lightning, so "on" still looks different.
            wavePhase = STILL_WAVE_PHASE
            flash = STILL_FLASH
            invalidate()
            return
        }
        if (moving) return
        moving = true
        motionStart = SystemClock.uptimeMillis()
        motionFrame.run()
    }

    private fun beatAt(elapsed: Long) {
        val p = (elapsed % BEAT_MS) / BEAT_MS.toFloat()
        beatCount = (elapsed / BEAT_MS).toInt()
        beat = pulse(p, 0f, 0.16f) + 0.55f * pulse(p, 0.22f, 0.14f) // lub-dub
        flash = if (p < FLASH_SPAN) 1f - p / FLASH_SPAN else 0f
        crackle = (elapsed / CRACKLE_MS).toInt()
        wavePhase = (elapsed % (2 * BEAT_MS)) / BEAT_MS.toFloat()
        glow = 0.3f + 0.7f * beat
    }

    private fun loop(
        durationMs: Long,
        interpolator: android.animation.TimeInterpolator,
        mode: Int = ValueAnimator.RESTART,
        update: (Float) -> Unit,
    ): ValueAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = durationMs
        this.interpolator = interpolator
        repeatMode = mode
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener { update(it.animatedValue as Float); invalidate() }
        start()
    }

    private fun stopIdleLoops() {
        glowAnim?.cancel()
        glowAnim = null
        moving = false
        removeCallbacks(motionFrame)
        orbitAnim?.cancel()
        orbitAnim = null
        beat = 0f
        flash = 0f
        crackle = 0
        wavePhase = -1f
        if (!isActive) glow = 0f
        invalidate()
    }

    private fun snapTo(active: Boolean) {
        isActive = active
        outer = 1f; inner = 1f; ticks = 1f; dot = 1f; shock = 0f; kick = 1f
        activeFraction = if (active) 1f else 0f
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

    /** No beating or spinning while nobody can see it. */
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (!isVisible) stopIdleLoops()
        else if (idleWanted && isActive && intro?.isRunning != true && stateAnim?.isRunning != true) startIdleLoops()
    }

    override fun onDetachedFromWindow() {
        intro?.cancel()
        stateAnim?.cancel()
        stopBreathing()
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
        private const val BEAT_MS = 1600L
        private const val FLASH_SPAN = 0.45f
        private const val CRACKLE_MS = 80L
        private const val WAVE_FROM = 42f
        private const val WAVE_TO = 76f
        private const val ARC_FROM = 43f
        private const val ARC_TO = 64f
        private const val ARC_STEPS = 4
        private const val STILL_WAVE_PHASE = 0.2f
        private const val STILL_FLASH = 0.8f

        private val EASE_OUT = PathInterpolator(0.2f, 0f, 0f, 1f)
        private val EASE_IN_OUT = PathInterpolator(0.45f, 0f, 0.25f, 1f)

        private fun withAlpha(color: Int, alpha: Float): Int =
            (color and 0x00FFFFFF) or ((255 * alpha).toInt() shl 24)

        /** A smooth bump from 0 to 1 and back while [phase] is inside [start, start + length]. */
        private fun pulse(phase: Float, start: Float, length: Float): Float =
            if (phase < start || phase > start + length) 0f
            else sin(Math.PI.toFloat() * (phase - start) / length)
    }
}
