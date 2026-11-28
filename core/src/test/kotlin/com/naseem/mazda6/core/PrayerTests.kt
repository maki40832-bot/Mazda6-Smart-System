package com.naseem.mazda6.core

import com.naseem.mazda6.core.prayer.Prayer
import com.naseem.mazda6.core.prayer.PrayerCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerTests {
    private fun hm(h: Int, m: Int) = h * 60 + m

    /** Muscat centre, 28 Nov 2026 (±5 min: the user's exact location differs slightly) — reference: the user's own head-unit app showed 05:06, 11:56, 14:59, 17:22, 18:39. */
    @Test fun muscat() {
        val t = PrayerCalculator.compute(2026, 11, 28, 23.5880, 58.3829, 4.0)
        val ref = mapOf(Prayer.FAJR to hm(5, 6), Prayer.DHUHR to hm(11, 56), Prayer.ASR to hm(14, 59),
            Prayer.MAGHRIB to hm(17, 22), Prayer.ISHA to hm(18, 39))
        for ((p, r) in ref) {
            println("$p ${t[p] / 60}:${"%02d".format(t[p] % 60)} (ref ${r / 60}:${"%02d".format(r % 60)})")
            if (System.getenv("CALIB") == null) assertTrue("$p off by ${t[p] - r} min", kotlin.math.abs(t[p] - r) <= 5)
        }
        assertEquals(Prayer.DHUHR, t.next(hm(9, 0)))
        assertEquals(null, t.next(hm(23, 0)))
    }
}
