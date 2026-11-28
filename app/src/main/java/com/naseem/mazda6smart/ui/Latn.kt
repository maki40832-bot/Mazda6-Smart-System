package com.naseem.mazda6smart.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Number/date formatting with Western digits (0-9) in both Arabic and English, like the car's launcher. */
object Latn {
    fun locale(ctx: Context): Locale =
        if (ctx.resources.configuration.locales[0].language == "ar") Locale.forLanguageTag("ar-u-nu-latn") else Locale.ENGLISH
}

/** getString(id, args) but always with Western digits. */
fun Context.fmt(id: Int, vararg args: Any?): String = String.format(Locale.US, getString(id), *args)

/** Clock text (12/24 h per system setting) with Western digits; [big] hides the AM/PM marker. */
class ClockTextView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : AppCompatTextView(ctx, attrs) {
    var big = false
    private val h = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            update()
            h.postDelayed(this, 1000L - System.currentTimeMillis() % 1000L)
        }
    }

    fun update() {
        val pattern = when {
            DateFormat.is24HourFormat(context) -> "HH:mm"
            big -> "h:mm"
            else -> "h:mm a"
        }
        text = SimpleDateFormat(pattern, Latn.locale(context)).format(Date())
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); h.post(tick) }
    override fun onDetachedFromWindow() { h.removeCallbacks(tick); super.onDetachedFromWindow() }
}
