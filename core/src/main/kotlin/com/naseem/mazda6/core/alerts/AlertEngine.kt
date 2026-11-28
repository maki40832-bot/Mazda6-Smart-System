package com.naseem.mazda6.core.alerts

import com.naseem.mazda6.core.battery.BatteryAnalyzer
import com.naseem.mazda6.core.battery.BatteryState

enum class Severity { INFO, WARNING, CRITICAL }

enum class AlertType(val severity: Severity) {
    COOLANT_HOT(Severity.WARNING),
    COOLANT_CRITICAL(Severity.CRITICAL),
    CHARGING_LOW(Severity.WARNING),
    CHARGING_HIGH(Severity.CRITICAL),
    BATTERY_LOW(Severity.WARNING),
    CHECK_ENGINE(Severity.WARNING),
    NEW_FAULT_CODE(Severity.WARNING),
    FUEL_LOW(Severity.INFO),
    MAINTENANCE_DUE(Severity.INFO),
}

data class Alert(val type: AlertType, val detail: String = "")

/** Live values the alert rules look at (all nullable = "not reported by this car"). */
data class VehicleReadings(
    val rpm: Double? = null,
    val coolantC: Double? = null,
    val voltage: Double? = null,
    val fuelPercent: Double? = null,
    val milOn: Boolean? = null,
    val dtcs: List<String> = emptyList(),
)

/**
 * Turns readings into alerts with debounce: a condition must hold for [confirmSamples] consecutive
 * updates before it fires, and an alert fires only once until it has cleared.
 */
class AlertEngine(private val confirmSamples: Int = 3) {
    private val counters = mutableMapOf<AlertType, Int>()
    private val active = linkedMapOf<AlertType, Alert>()
    private val knownDtcs = mutableSetOf<String>()

    val activeAlerts: List<Alert> get() = active.values.toList()

    /** Returns alerts that became active in this update. */
    fun update(r: VehicleReadings): List<Alert> {
        val conditions = mutableMapOf<AlertType, String?>()
        r.coolantC?.let {
            if (it >= 110) conditions[AlertType.COOLANT_CRITICAL] = "${it.toInt()} °C"
            else if (it >= 104) conditions[AlertType.COOLANT_HOT] = "${it.toInt()} °C"
        }
        val battery = BatteryAnalyzer.analyze(r.voltage, r.rpm)
        when (battery.state) {
            BatteryState.UNDERCHARGING -> conditions[AlertType.CHARGING_LOW] = "%.1f V".format(java.util.Locale.ROOT, r.voltage)
            BatteryState.OVERCHARGING -> conditions[AlertType.CHARGING_HIGH] = "%.1f V".format(java.util.Locale.ROOT, r.voltage)
            BatteryState.DISCHARGED -> conditions[AlertType.BATTERY_LOW] = "%.1f V".format(java.util.Locale.ROOT, r.voltage)
            else -> {}
        }
        r.fuelPercent?.let { if (it < 10) conditions[AlertType.FUEL_LOW] = "${it.toInt()}%" }
        if (r.milOn == true) conditions[AlertType.CHECK_ENGINE] = null

        val newOnes = mutableListOf<Alert>()
        for (t in AlertType.entries) {
            if (t == AlertType.NEW_FAULT_CODE || t == AlertType.MAINTENANCE_DUE) continue
            if (conditions.containsKey(t)) {
                val n = (counters[t] ?: 0) + 1
                counters[t] = n
                if (n >= confirmSamples && t !in active) {
                    val a = Alert(t, conditions[t] ?: "")
                    active[t] = a
                    newOnes += a
                }
            } else {
                counters.remove(t)
                active.remove(t)
            }
        }
        val fresh = r.dtcs.filter { it !in knownDtcs }
        if (fresh.isNotEmpty()) {
            knownDtcs += fresh
            val a = Alert(AlertType.NEW_FAULT_CODE, fresh.joinToString(", "))
            active[AlertType.NEW_FAULT_CODE] = a
            newOnes += a
        }
        return newOnes
    }

    fun clearFaultAlert() { active.remove(AlertType.NEW_FAULT_CODE) }
}
