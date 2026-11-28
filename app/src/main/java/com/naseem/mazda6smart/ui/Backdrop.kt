package com.naseem.mazda6smart.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import com.naseem.mazda6smart.util.Photos
import com.naseem.mazda6smart.util.Prefs3

/** Window background for every screen: the chosen road photo (center-crop) under a dark scrim. */
class BackdropDrawable(private val bmp: Bitmap?) : Drawable() {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val scrim = Paint()
    private val m = Matrix()

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        scrim.shader = LinearGradient(0f, 0f, 0f, bounds.height().toFloat(),
            intArrayOf(0xD9000000.toInt(), 0xA6000000.toInt(), 0xE6000000.toInt()), null, Shader.TileMode.CLAMP)
        val b = bmp ?: return
        val s = maxOf(bounds.width() / b.width.toFloat(), bounds.height() / b.height.toFloat())
        m.setScale(s, s)
        m.postTranslate((bounds.width() - b.width * s) / 2f, (bounds.height() - b.height * s) / 2f)
    }

    override fun draw(canvas: Canvas) {
        canvas.drawColor(0xFF0A0A0A.toInt())
        bmp?.let { canvas.drawBitmap(it, m, paint) }
        canvas.drawRect(bounds, scrim)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE

    companion object {
        private var cachedSpec: String? = null
        private var cached: Bitmap? = null

        /** Shared, down-sampled bitmap (one copy for all screens → low memory). */
        fun create(ctx: Context): BackdropDrawable {
            val spec = Prefs3.background(ctx)
            if (spec != cachedSpec) {
                cached = Photos.load(ctx, spec, Photos.USER_BG, 1024)
                cachedSpec = spec
            }
            return BackdropDrawable(cached)
        }
    }
}
