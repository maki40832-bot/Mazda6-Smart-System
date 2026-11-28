package com.naseem.mazda6smart.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

/** Simple line chart for voltage history with optional reference bands. */
class SparklineView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {

    var points: FloatArray = FloatArray(0)
        set(v) { field = v; invalidate() }
    var references: List<Float> = emptyList()
    var minY = 10f
    var maxY = 16f
    var emptyText = "—"

    private val d = resources.displayMetrics.density
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFE8213B.toInt(); strokeWidth = 2.5f * d }
    private val ref = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = 0xFF555555.toInt(); strokeWidth = 1f * d
        pathEffect = DashPathEffect(floatArrayOf(6f * d, 6f * d), 0f)
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9E9E9E.toInt(); textSize = 12f * d }
    private val path = Path()

    private fun y(v: Float) = height - (v - minY) / (maxY - minY) * height

    override fun onDraw(canvas: Canvas) {
        for (r in references) {
            val yy = y(r)
            canvas.drawLine(0f, yy, width.toFloat(), yy, ref)
            canvas.drawText(String.format(java.util.Locale.US, "%.1f", r), 4 * d, yy - 3 * d, label)
        }
        if (points.size < 2) {
            canvas.drawText(emptyText, width / 2f - label.measureText(emptyText) / 2, height / 2f, label)
            return
        }
        path.reset()
        val step = width.toFloat() / (points.size - 1)
        points.forEachIndexed { i, v ->
            val x = i * step
            val yy = y(v.coerceIn(minY, maxY))
            if (i == 0) path.moveTo(x, yy) else path.lineTo(x, yy)
        }
        canvas.drawPath(path, line)
    }
}
