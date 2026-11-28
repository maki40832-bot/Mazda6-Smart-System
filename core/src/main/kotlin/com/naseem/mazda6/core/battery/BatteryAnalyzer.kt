package com.naseem.mazda6.core.battery

enum class BatteryState {
    /** Engine running, alternator output 13.4–14.8 V */
    CHARGING_OK,
    /** Engine running, below 13.2 V — alternator / belt / wiring problem likely */
    UNDERCHARGING,
    /** Engine running, above 14.9 V — regulator problem likely */
    OVERCHARGING,
    /** Engine off, ≥ 12.6 V */
    FULL,
    /** Engine off, 12.3–12.6 V */
    GOOD,
    /** Engine off, 12.0–12.3 V */
    LOW,
    /** Engine off, < 12.0 V */
    DISCHARGED,
    UNKNOWN,
}

data class BatteryReport(
    val voltage: Double?,
    val engineRunning: Boolean,
    val state: BatteryState,
    /** Estimated state of charge (engine off only, after ≥ 1 h rest for best accuracy). */
    val stateOfChargePercent: Int?,
)

/** Lead-acid 12 V battery interpretation (typical flooded / AGM starter battery). */
object BatteryAnalyzer {

    // Open-circuit voltage → state of charge (approx., 25 °C)
    private val SOC_TABLE = listOf(11.90 to 0, 12.06 to 25, 12.24 to 50, 12.45 to 75, 12.65 to 100)

    fun stateOfCharge(v: Double): Int {
        if (v <= SOC_TABLE.first().first) return 0
        if (v >= SOC_TABLE.last().first) return 100
        for (i in 1 until SOC_TABLE.size) {
            val (v1, s1) = SOC_TABLE[i - 1]
            val (v2, s2) = SOC_TABLE[i]
            if (v <= v2) return (s1 + (v - v1) / (v2 - v1) * (s2 - s1)).toInt()
        }
        return 100
    }

    fun analyze(voltage: Double?, rpm: Double?): BatteryReport {
        val running = (rpm ?: 0.0) > 400
        if (voltage == null || voltage < 6 || voltage > 18) return BatteryReport(voltage, running, BatteryState.UNKNOWN, null)
        val state = if (running) {
            when {
                voltage < 13.2 -> BatteryState.UNDERCHARGING
                voltage > 14.9 -> BatteryState.OVERCHARGING
                else -> BatteryState.CHARGING_OK
            }
        } else {
            when {
                voltage >= 12.6 -> BatteryState.FULL
                voltage >= 12.3 -> BatteryState.GOOD
                voltage >= 12.0 -> BatteryState.LOW
                else -> BatteryState.DISCHARGED
            }
        }
        return BatteryReport(voltage, running, state, if (running) null else stateOfCharge(voltage))
    }
}
