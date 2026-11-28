package com.naseem.mazda6.core

import com.naseem.mazda6.core.fuel.FuelCalculator
import com.naseem.mazda6.core.fuel.Refuel
import com.naseem.mazda6.core.perf.PerformanceTimer
import com.naseem.mazda6.core.trip.TripRecorder
import com.naseem.mazda6.core.trip.TripSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class V3Tests {
    @Test fun zeroToHundred() {
        val p = PerformanceTimer()
        p.feed(0, 0.0)
        assertEquals(PerformanceTimer.Phase.READY, p.phase)
        var r: PerformanceTimer.Result? = null
        var t = 1000L
        var v = 0.0
        while (r == null && t < 20_000) { v += 1.0; r = p.feed(t, v); t += 100 } // +10 km/h per second
        assertNotNull(r)
        assertEquals(9_900L, r!!.zeroTo100Ms)
        assertEquals(5_900L, r.zeroTo60Ms)
    }

    @Test fun zeroToHundredAbortsWhenSlowing() {
        val p = PerformanceTimer()
        p.feed(0, 0.0); p.feed(1000, 20.0); p.feed(2000, 40.0)
        assertNull(p.feed(3000, 30.0))
        assertEquals(PerformanceTimer.Phase.WAITING_FOR_STOP, p.phase)
    }

    @Test fun fuelFullToFull() {
        val s = FuelCalculator.stats(listOf(
            Refuel(1, 10_000, 40.0, 9.0, true),
            Refuel(2, 10_300, 20.0, 4.5, false),
            Refuel(3, 10_600, 25.0, 5.6, true),
        ))
        // (20 + 25) L over 600 km = 7.5 L/100km
        assertEquals(7.5, s.avgLitersPer100!!, 0.001)
        assertEquals(85.0, s.totalLiters, 0.001)
        assertEquals(19.1 / 85.0, s.pricePerLiter!!, 0.0001)
    }

    @Test fun instantEconomy() {
        // 10 g/s at 100 km/h ≈ 3.31 L/h... per 100 km ≈ 3.31
        assertEquals(3.309, FuelCalculator.litersPerHour(10.0) / 1.0 / 1.0 * 1.0 / 1.0, 0.01)
        assertEquals(3.309, FuelCalculator.litersPer100(10.0, 100.0)!!, 0.01)
        assertNull(FuelCalculator.litersPer100(10.0, 2.0))
    }

    @Test fun gpsTrip() {
        val r = TripRecorder(endAfterMs = 300_000)
        var t = 0L
        repeat(1201) { r.feed(TripSample(t, 36.0, null, null, engineOn = true)); t += 1000 } // 20 min at 36 km/h
        var done = r.feed(TripSample(t + 301_000, 0.0, null, null, engineOn = false))
        assertNotNull(done)
        assertEquals(12.0, done!!.distanceKm, 0.05)
        assertNull(done.fuelLiters)
    }
}
