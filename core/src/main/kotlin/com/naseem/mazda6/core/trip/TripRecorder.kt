package com.naseem.mazda6.core.trip

data class TripSample(
    val timeMs: Long,
    val speedKmh: Double?,
    val rpm: Double?,
    val mafGs: Double?,
    /** Override for sources without RPM (GPS): true while the car is moving. null = derive from RPM. */
    val engineOn: Boolean? = null,
)

data class TripSummary(
    val startMs: Long,
    val endMs: Long,
    val distanceKm: Double,
    val maxSpeedKmh: Double,
    val idleMs: Long,
    /** Estimated from MAF (stoichiometric gasoline); null when the ECU does not report MAF. */
    val fuelLiters: Double?,
) {
    val durationMs: Long get() = endMs - startMs
    val avgSpeedKmh: Double get() = if (durationMs > 0) distanceKm / (durationMs / 3_600_000.0) else 0.0
    val litersPer100Km: Double? get() = fuelLiters?.takeIf { distanceKm > 0.5 }?.let { it * 100 / distanceKm }
}

/**
 * Builds trips from REAL OBD samples: a trip starts when the engine runs (RPM > 300)
 * and ends after the engine has been off (or data has stopped) for [endAfterMs].
 * Distance = ∫ speed dt (gaps longer than [maxGapMs] are not integrated).
 */
class TripRecorder(
    private val endAfterMs: Long = 60_000,
    private val maxGapMs: Long = 5_000,
) {
    private var start = -1L
    private var last = -1L
    private var lastEngineOn = -1L
    private var distanceKm = 0.0
    private var maxSpeed = 0.0
    private var idleMs = 0L
    private var fuelGrams = 0.0
    private var mafSeen = false

    val active: Boolean get() = start >= 0

    fun current(nowMs: Long): TripSummary? = if (!active) null else summary(nowMs)

    private fun summary(end: Long) = TripSummary(
        start, end, distanceKm, maxSpeed, idleMs,
        if (mafSeen) fuelGrams / GASOLINE_G_PER_L else null,
    )

    /** Feeds one sample; returns a finished trip when one ends. */
    fun feed(s: TripSample): TripSummary? {
        val engineOn = s.engineOn ?: ((s.rpm ?: 0.0) > 300)
        var finished: TripSummary? = null

        // Engine has been off (or no data) long enough → the previous trip is over.
        if (active && lastEngineOn >= 0 && s.timeMs - lastEngineOn >= endAfterMs) {
            finished = finish(lastEngineOn)
        }
        if (engineOn) {
            if (!active) reset(s.timeMs)
            val dt = if (last >= 0) s.timeMs - last else 0L
            if (dt in 1..maxGapMs) {
                val speed = s.speedKmh ?: 0.0
                distanceKm += speed * dt / 3_600_000.0
                if (speed < 1) idleMs += dt
                s.mafGs?.let { mafSeen = true; fuelGrams += it / STOICH_AFR * dt / 1000.0 }
            }
            s.speedKmh?.let { if (it > maxSpeed) maxSpeed = it }
            lastEngineOn = s.timeMs
            last = s.timeMs
        }
        return finished
    }

    /** Ends the trip now (e.g. adapter disconnected). Returns null for trips shorter than 30 s. */
    fun finish(endMs: Long = last): TripSummary? {
        if (!active) return null
        val t = summary(endMs)
        start = -1; last = -1; lastEngineOn = -1
        return t.takeIf { it.durationMs >= 30_000 }
    }

    private fun reset(now: Long) {
        start = now; last = -1; lastEngineOn = now
        distanceKm = 0.0; maxSpeed = 0.0; idleMs = 0; fuelGrams = 0.0; mafSeen = false
    }

    companion object {
        const val STOICH_AFR = 14.7
        const val GASOLINE_G_PER_L = 740.0
    }
}
