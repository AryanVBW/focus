package com.aryanvbw.focus.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.aryanvbw.focus.R
import kotlin.math.max

/** Seven rounded bars in Iris: today in full brand, earlier days in a deep tone. Bars grow in. */
class BarChartView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private var values: List<Float> = emptyList()
    private var labels: List<String> = emptyList()
    private var valueText: List<String> = emptyList()
    private var grow = 1f

    private val density = resources.displayMetrics.density
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.surface_3) }
    private val dimColor = ContextCompat.getColor(context, R.color.iris_800)
    private val brandTop = ContextCompat.getColor(context, R.color.iris_300)
    private val brandBottom = ContextCompat.getColor(context, R.color.iris_600)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 12f * density
        color = ContextCompat.getColor(context, R.color.text_3)
        typeface = ResourcesCompat.getFont(context, R.font.inter_medium)
    }
    private val todayLabelPaint = Paint(labelPaint).apply { color = ContextCompat.getColor(context, R.color.iris_200) }
    private val valuePaint = Paint(labelPaint).apply {
        textSize = 11f * density
        color = ContextCompat.getColor(context, R.color.text_2)
        typeface = ResourcesCompat.getFont(context, R.font.inter_semibold)
    }
    private val rect = RectF()
    private val todayShader = LinearGradient(0f, 0f, 0f, 1f, brandTop, brandBottom, Shader.TileMode.CLAMP)
    private val shaderMatrix = Matrix()

    fun setData(values: List<Float>, labels: List<String>, valueText: List<String>, animate: Boolean = true) {
        this.values = values
        this.labels = labels
        this.valueText = valueText
        if (animate) {
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 720
                interpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
                addUpdateListener { grow = it.animatedValue as Float; invalidate() }
                start()
            }
        } else {
            grow = 1f
            invalidate()
        }
        contentDescription = labels.zip(valueText).joinToString { "${it.first} ${it.second}" }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = resolveSize((180 * density).toInt(), heightMeasureSpec)
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
    }

    override fun onDraw(canvas: Canvas) {
        if (values.isEmpty()) return
        val n = values.size
        val labelSpace = 22f * density
        val valueSpace = 18f * density
        val chartTop = paddingTop + valueSpace
        val chartBottom = height - paddingBottom - labelSpace
        val slot = (width - paddingLeft - paddingRight).toFloat() / n
        val barWidth = slot * 0.52f
        val radius = barWidth / 2.6f
        val maxValue = max(values.maxOrNull() ?: 0f, 1f)
        val minBar = 6f * density

        values.forEachIndexed { i, v ->
            val cx = paddingLeft + slot * i + slot / 2f
            val full = (chartBottom - chartTop) * (v / maxValue)
            val h = if (v <= 0f) minBar else max(full * grow, minBar)
            rect.set(cx - barWidth / 2f, chartBottom - h, cx + barWidth / 2f, chartBottom)
            val today = i == n - 1
            when {
                v <= 0f -> canvas.drawRoundRect(rect, radius, radius, emptyPaint)
                today -> {
                    shaderMatrix.setScale(1f, rect.height())
                    shaderMatrix.postTranslate(0f, rect.top)
                    todayShader.setLocalMatrix(shaderMatrix)
                    barPaint.shader = todayShader
                    canvas.drawRoundRect(rect, radius, radius, barPaint)
                }
                else -> {
                    barPaint.shader = null
                    barPaint.color = dimColor
                    canvas.drawRoundRect(rect, radius, radius, barPaint)
                }
            }
            if (v > 0f && grow > 0.6f) {
                valuePaint.alpha = (255 * ((grow - 0.6f) / 0.4f)).toInt()
                canvas.drawText(valueText.getOrElse(i) { "" }, cx, rect.top - 6f * density, valuePaint)
            }
            canvas.drawText(labels.getOrElse(i) { "" }, cx, height - paddingBottom - 4f * density, if (today) todayLabelPaint else labelPaint)
        }
    }
}
