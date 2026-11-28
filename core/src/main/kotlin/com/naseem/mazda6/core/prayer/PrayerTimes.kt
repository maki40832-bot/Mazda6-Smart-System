package com.naseem.mazda6.core.prayer

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

enum class Prayer { FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA }

/** Calculation conventions. [ishaMinutes] > 0 means Isha = Maghrib + minutes (Umm al-Qura style). */
enum class Method(val fajrAngle: Double, val ishaAngle: Double, val ishaMinutes: Int = 0) {
    OMAN(18.0, 18.0),
    MUSLIM_WORLD_LEAGUE(18.0, 17.0),
    UMM_AL_QURA(18.5, 0.0, 90),
    EGYPTIAN(19.5, 17.5),
    KARACHI(18.0, 18.0),
    DUBAI(18.2, 18.2),
}

enum class AsrMethod(val shadow: Int) { STANDARD(1), HANAFI(2) }

/** Times as minutes after local midnight. */
data class DayTimes(val minutes: Map<Prayer, Int>) {
    operator fun get(p: Prayer) = minutes.getValue(p)

    /** Next of the five prayers after [nowMinutes]; null when Isha has passed (tomorrow's Fajr is next). */
    fun next(nowMinutes: Int): Prayer? =
        listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA).firstOrNull { this[it] > nowMinutes }
}

/** Astronomical prayer-time calculation (sun position by the standard low-precision formulas, ~1 min accuracy). */
object PrayerCalculator {

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun fix(a: Double, b: Double): Double { val r = a - b * floor(a / b); return if (r < 0) r + b else r }

    private fun julian(year: Int, month: Int, day: Int): Double {
        var y = year; var m = month
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    /** Returns (declination°, equation of time in hours) for Julian date [jd]. */
    private fun sun(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fix(357.529 + 0.98560028 * d, 360.0)
        val q = fix(280.459 + 0.98564736 * d, 360.0)
        val l = fix(q + 1.915 * sin(rad(g)) + 0.020 * sin(rad(2 * g)), 360.0)
        val e = 23.439 - 0.00000036 * d
        val ra = fix(deg(atan2(cos(rad(e)) * sin(rad(l)), cos(rad(l)))) / 15.0, 24.0)
        val decl = deg(asin(sin(rad(e)) * sin(rad(l))))
        val eqt = q / 15.0 - ra
        return decl to eqt
    }

    fun compute(
        year: Int, month: Int, day: Int,
        latitude: Double, longitude: Double, utcOffsetHours: Double,
        method: Method = Method.OMAN, asr: AsrMethod = AsrMethod.STANDARD,
        adjustMinutes: Map<Prayer, Int> = emptyMap(),
    ): DayTimes {
        val jDate = julian(year, month, day) - longitude / (15 * 24.0)

        fun midDay(t: Double): Double { val eqt = sun(jDate + t).second; return fix(12 - eqt, 24.0) }
        fun angleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val decl = sun(jDate + t).first
            val noon = midDay(t)
            val c = (-sin(rad(angle)) - sin(rad(decl)) * sin(rad(latitude))) / (cos(rad(decl)) * cos(rad(latitude)))
            val h = deg(acos(c.coerceIn(-1.0, 1.0))) / 15.0
            return noon + if (ccw) -h else h
        }
        fun asrTime(factor: Int, t: Double): Double {
            val decl = sun(jDate + t).first
            val angle = -deg(atan(1.0 / (factor + tan(rad(abs(latitude - decl))))))
            return angleTime(angle, t, false)
        }

        // two iterations: first with rough times, then refined with the sun position at those times
        var fajr = 5.0; var sunrise = 6.0; var dhuhr = 12.0; var asrT = 13.0; var sunset = 18.0; var isha = 18.0
        repeat(2) {
            fajr = angleTime(method.fajrAngle, fajr / 24, true)
            sunrise = angleTime(0.833, sunrise / 24, true)
            dhuhr = midDay(dhuhr / 24)
            asrT = asrTime(asr.shadow, asrT / 24)
            sunset = angleTime(0.833, sunset / 24, false)
            isha = if (method.ishaMinutes > 0) sunset + method.ishaMinutes / 60.0 else angleTime(method.ishaAngle, isha / 24, false)
        }
        val tz = utcOffsetHours - longitude / 15.0
        fun m(h: Double, p: Prayer) = ((h + tz) * 60).let { Math.round(it).toInt() } + (adjustMinutes[p] ?: 0)
        return DayTimes(mapOf(
            Prayer.FAJR to m(fajr, Prayer.FAJR),
            Prayer.SUNRISE to m(sunrise, Prayer.SUNRISE),
            Prayer.DHUHR to m(dhuhr, Prayer.DHUHR) + 1, // safety minute after zenith (common practice)
            Prayer.ASR to m(asrT, Prayer.ASR),
            Prayer.MAGHRIB to m(sunset, Prayer.MAGHRIB) + 1,
            Prayer.ISHA to m(isha, Prayer.ISHA),
        ))
    }
}
