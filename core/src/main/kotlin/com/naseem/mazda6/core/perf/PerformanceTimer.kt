package com.naseem.mazda6.core.perf

/**
 * Measures 0–60 and 0–100 km/h from REAL speed samples (OBD or GPS).
 * Armed when the car is stopped (≤ 1 km/h); the run starts as soon as it moves; aborted if it slows down
 * by more than 5 km/h or takes longer than [timeoutMs].
 */
class PerformanceTimer(private val timeoutMs: Long = 30_000) {

    enum class Phase { WAITING_FOR_STOP, READY, RUNNING, FINISHED }

    data class Result(val zeroTo60Ms: Long?, val zeroTo100Ms: Long, val endMs: Long)

    var phase = Phase.WAITING_FOR_STOP
        private set
    var startMs = 0L
        private set
    var lastSpeed = 0.0
        private set
    private var t60: Long? = null
    private var lastStillMs = 0L
    private var peak = 0.0
    var result: Result? = null
        private set

    fun elapsed(nowMs: Long): Long = when (phase) {
        Phase.RUNNING -> nowMs - startMs
        Phase.FINISHED -> result?.zeroTo100Ms ?: 0
        else -> 0
    }

    fun reset() { phase = Phase.WAITING_FOR_STOP; result = null; t60 = null; peak = 0.0 }

    /** Returns a result when a 0–100 run completes. */
    fun feed(timeMs: Long, speedKmh: Double?): Result? {
        val v = speedKmh ?: return null
        lastSpeed = v
        when (phase) {
            Phase.WAITING_FOR_STOP, Phase.FINISHED -> if (v <= 1.0) {
                if (phase == Phase.WAITING_FOR_STOP) phase = Phase.READY
                lastStillMs = timeMs
            }
            Phase.READY -> if (v > 1.0) {
                // the run started right after the last stationary sample
                startMs = lastStillMs; phase = Phase.RUNNING; t60 = null; peak = v
            } else lastStillMs = timeMs
            Phase.RUNNING -> {
                if (v > peak) peak = v
                if (t60 == null && v >= 60) t60 = timeMs - startMs
                if (v >= 100) {
                    val r = Result(t60, timeMs - startMs, timeMs)
                    result = r; phase = Phase.FINISHED
                    return r
                }
                if (peak - v > 5 || timeMs - startMs > timeoutMs) phase = Phase.WAITING_FOR_STOP
            }
        }
        return null
    }
}
