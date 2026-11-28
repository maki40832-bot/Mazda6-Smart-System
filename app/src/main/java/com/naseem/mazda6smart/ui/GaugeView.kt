package com.naseem.mazda6smart.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/** Round sport gauge (black / red). value == null shows "—" (no fake data). */
class GaugeView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {

    var label = ""
    var unit = ""
    var minValue = 0f
    var maxValue = 100f
    var warnAt: Float? = null
    var lowWarnAt: Float? = null
    var decimals = 0
    var valueText: String? = null
    var value: Float? = null
        set(v) { field = v; invalidate() }

    private val d = resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFF2A2A2A.toInt(); strokeCap = Paint.Cap.ROUND }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9E9E9E.toInt(); textAlign = Paint.Align.CENTER }
    private val rect = RectF()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val s = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) w else min(w, h)
        setMeasuredDimension(if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) w else s, if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) h else s)
    }

    override fun onDraw(canvas: Canvas) {
        val size = min(width, height).toFloat()
        val stroke = size * 0.085f
        track.strokeWidth = stroke
        arc.strokeWidth = stroke
        val cx = width / 2f
        val cy = height / 2f + size * 0.04f
        val r = size / 2f - stroke
        rect.set(cx - r, cy - r, cx + r, cy + r)
        canvas.drawArc(rect, 150f, 240f, false, track)

        val v = value
        if (v != null) {
            val f = ((v - minValue) / (maxValue - minValue)).coerceIn(0f, 1f)
            val warn = (warnAt != null && v >= warnAt!!) || (lowWarnAt != null && v <= lowWarnAt!!)
            arc.color = if (warn) 0xFFF5A623.toInt() else 0xFFE8213B.toInt()
            canvas.drawArc(rect, 150f, 240f * f, false, arc)
        }
        big.textSize = size * 0.22f
        small.textSize = size * 0.105f
        val text = valueText ?: v?.let { if (decimals == 0) it.toInt().toString() else String.format(java.util.Locale.US, "%.${decimals}f", it) } ?: "—"
        canvas.drawText(text, cx, cy + big.textSize * 0.35f, big)
        canvas.drawText(unit, cx, cy + big.textSize * 0.35f + small.textSize * 1.3f, small)
        canvas.drawText(label, cx, height - small.textSize * 0.3f, small)
    }
}
