package com.naseem.mazda6smart.info

import android.content.Context
import com.naseem.mazda6.core.prayer.DayTimes
import com.naseem.mazda6.core.prayer.Method
import com.naseem.mazda6.core.prayer.Prayer
import com.naseem.mazda6.core.prayer.PrayerCalculator
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.util.Prefs3
import java.util.Calendar
import java.util.TimeZone

object Prayers {
    val FIVE = listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)

    fun forDay(ctx: Context, cal: Calendar): DayTimes {
        val method = runCatching { Method.valueOf(Prefs3.prayerMethod(ctx)) }.getOrDefault(Method.OMAN)
        val offsetH = TimeZone.getDefault().getOffset(cal.timeInMillis) / 3_600_000.0
        val adj = Prayer.entries.associateWith { Prefs3.prayerAdjust(ctx, it.name) }
        return PrayerCalculator.compute(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH),
            Prefs3.lastLat(ctx), Prefs3.lastLng(ctx), offsetH, method, adjustMinutes = adj)
    }

    data class Next(val prayer: Prayer, val atMinutes: Int, val minutesLeft: Int)

    fun next(ctx: Context, now: Calendar = Calendar.getInstance()): Next {
        val today = forDay(ctx, now)
        val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val p = today.next(nowMin)
        if (p != null) return Next(p, today[p], today[p] - nowMin)
        val tomorrow = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val f = forDay(ctx, tomorrow)[Prayer.FAJR]
        return Next(Prayer.FAJR, f, 24 * 60 - nowMin + f)
    }

    fun name(ctx: Context, p: Prayer): String = ctx.getString(when (p) {
        Prayer.FAJR -> R.string.pr_fajr
        Prayer.SUNRISE -> R.string.pr_sunrise
        Prayer.DHUHR -> R.string.pr_dhuhr
        Prayer.ASR -> R.string.pr_asr
        Prayer.MAGHRIB -> R.string.pr_maghrib
        Prayer.ISHA -> R.string.pr_isha
    })

    fun clock(min: Int): String = String.format(java.util.Locale.US, "%02d:%02d", (min / 60) % 24, min % 60)
}
