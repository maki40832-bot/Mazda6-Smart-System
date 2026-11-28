package com.naseem.mazda6smart.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Large sport speedometer (0–260 km/h) with glowing red-pink ring, tick marks, big digital speed and an inner
 * RPM ring (shown only when the OBD adapter reports RPM). Needles animate smoothly; null values show "—".
 */
class SpeedArcView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {

    var maxSpeed = 260f
    var unitText = "km/h"
    var sourceText = ""
    private var shownSpeed = 0f
    private var targetSpeed: Float? = null
    private var shownRpm = 0f
    private var rpm: Float? = null
    private var anim: ValueAnimator? = null

    private val d = resources.displayMetrics.density
    private val START = 135f
    private val SWEEP = 270f

    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFFF3B5C.toInt(); strokeWidth = 3f * d }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = 0xAAFF3B5C.toInt(); strokeWidth = 7f * d; maskFilter = BlurMaskFilter(9f * d, BlurMaskFilter.Blur.NORMAL)
    }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x33FFFFFF; strokeCap = Paint.Cap.ROUND }
    private val progress = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val rpmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = 0xFFFFB020.toInt() }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeCap = Paint.Cap.ROUND }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        setShadowLayer(12f * d, 0f, 0f, 0xCCFF3B5C.toInt())
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xDDFFFFFF.toInt(); textAlign = Paint.Align.CENTER }
    private val oval = RectF()
    private val inner = RectF()

    init { setLayerType(LAYER_TYPE_SOFTWARE, null) } // needed for blur glow & text shadow

    fun setValues(speedKmh: Double?, rpmValue: Double?) {
        val newSpeed = speedKmh?.toFloat()?.coerceIn(0f, maxSpeed)
        val newRpm = rpmValue?.toFloat()?.coerceIn(0f, 8000f)
        targetSpeed = newSpeed
        rpm = newRpm
        anim?.cancel()
        val fromS = shownSpeed; val toS = newSpeed ?: 0f
        val fromR = shownRpm; val toR = newRpm ?: 0f
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 350; interpolator = DecelerateInterpolator()
            addUpdateListener { a ->
                val f = a.animatedValue as Float
                shownSpeed = fromS + (toS - fromS) * f
                shownRpm = fromR + (toR - fromR) * f
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val size = min(width, (height * 1.12f).toInt()).toFloat()
        val cx = width / 2f
        val r = size / 2f - 12f * d
        val cy = r + 10f * d
        oval.set(cx - r, cy - r, cx + r, cy + r)

        // outer glowing ring
        canvas.drawArc(oval, START, SWEEP, false, glow)
        canvas.drawArc(oval, START, SWEEP, false, ring)

        // ticks + numbers
        tick.strokeWidth = 2f * d
        label.textSize = r * 0.105f
        val steps = (maxSpeed / 10).toInt()
        for (i in 0..steps) {
            val v = i * 10f
            val a = Math.toRadians((START + SWEEP * v / maxSpeed).toDouble())
            val major = i % 2 == 0
            val r1 = r - 8f * d
            val r2 = r - (if (major) 22f else 14f) * d
            tick.alpha = if (major) 255 else 150
            canvas.drawLine(cx + (r1 * cos(a)).toFloat(), cy + (r1 * sin(a)).toFloat(),
                cx + (r2 * cos(a)).toFloat(), cy + (r2 * sin(a)).toFloat(), tick)
            if (major) {
                val rl = r - 40f * d
                canvas.drawText(v.toInt().toString(), cx + (rl * cos(a)).toFloat(), cy + (rl * sin(a)).toFloat() + label.textSize * 0.35f, label)
            }
        }

        // speed progress arc (inside the numbers)
        val pr = r - 62f * d
        inner.set(cx - pr, cy - pr, cx + pr, cy + pr)
        track.strokeWidth = 10f * d
        progress.strokeWidth = 10f * d
        canvas.drawArc(inner, START, SWEEP, false, track)
        if (targetSpeed != null && shownSpeed > 0.5f) {
            progress.shader = SweepGradient(cx, cy, intArrayOf(0xFFFF8A9B.toInt(), 0xFFE8213B.toInt(), 0xFFFF3B5C.toInt()), null)
            canvas.drawArc(inner, START, SWEEP * shownSpeed / maxSpeed, false, progress)
        }

        // RPM ring (only with OBD)
        if (rpm != null) {
            val rr = pr - 16f * d
            inner.set(cx - rr, cy - rr, cx + rr, cy + rr)
            track.strokeWidth = 4f * d; rpmPaint.strokeWidth = 4f * d
            rpmPaint.color = if (shownRpm > 6500) 0xFFFF3B30.toInt() else 0xFFFFB020.toInt()
            canvas.drawArc(inner, START, SWEEP, false, track)
            canvas.drawArc(inner, START, SWEEP * shownRpm / 8000f, false, rpmPaint)
        }

        // digital speed
        big.textSize = r * 0.42f
        val text = if (targetSpeed == null) "—" else shownSpeed.toInt().toString()
        canvas.drawText(text, cx, cy + big.textSize * 0.12f, big)
        small.textSize = r * 0.1f
        canvas.drawText(unitText, cx, cy + big.textSize * 0.12f + small.textSize * 1.5f, small)
        if (rpm != null) {
            small.textSize = r * 0.085f
            canvas.drawText("${(shownRpm / 10).toInt() * 10} rpm", cx, cy - big.textSize * 0.78f, small)
        }
        if (sourceText.isNotEmpty()) {
            small.textSize = r * 0.075f
            canvas.drawText(sourceText, cx, cy - big.textSize * 0.62f - (if (rpm != null) small.textSize * 1.6f else 0f), small)
        }
    }
}
