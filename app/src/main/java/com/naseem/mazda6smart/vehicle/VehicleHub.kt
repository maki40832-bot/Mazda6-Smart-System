package com.naseem.mazda6smart.vehicle

import android.os.Handler
import android.os.Looper
import com.naseem.mazda6.core.alerts.Alert
import com.naseem.mazda6.core.battery.BatteryReport
import com.naseem.mazda6.core.obd.Pid
import com.naseem.mazda6.core.trip.TripSummary
import java.util.concurrent.CopyOnWriteArraySet

enum class Connection { DISCONNECTED, CONNECTING, CONNECTED, RECONNECTING }

/** Everything the UI shows about the car. Every value comes from the real OBD adapter; null/absent = not reported. */
data class VehicleState(
    val connection: Connection = Connection.DISCONNECTED,
    val deviceName: String? = null,
    val live: Map<Pid, Double> = emptyMap(),
    val supported: Set<Int> = emptySet(),
    val adapterVoltage: Double? = null,
    val battery: BatteryReport? = null,
    val milOn: Boolean? = null,
    val dtcCount: Int? = null,
    val storedDtcs: List<String>? = null,
    val pendingDtcs: List<String>? = null,
    val permanentDtcs: List<String>? = null,
    val dtcReadTime: Long = 0,
    val vin: String? = null,
    val protocol: String? = null,
    val adapterVersion: String? = null,
    val currentTrip: TripSummary? = null,
    val alerts: List<Alert> = emptyList(),
    val lastUpdate: Long = 0,
    val error: String? = null,
) {
    operator fun get(pid: Pid): Double? = live[pid]
    val bestVoltage: Double? get() = live[Pid.MODULE_VOLTAGE] ?: adapterVoltage
}

/** Process-wide observable vehicle state (written by [VehicleService], read by screens). */
object VehicleHub {
    fun interface Listener { fun onVehicleState(state: VehicleState) }

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<Listener>()

    @Volatile var state = VehicleState()
        private set

    fun update(transform: (VehicleState) -> VehicleState) {
        synchronized(this) { state = transform(state) }
        val s = state
        main.post { listeners.forEach { it.onVehicleState(s) } }
    }

    fun observe(l: Listener) { listeners += l; l.onVehicleState(state) }
    fun remove(l: Listener) { listeners -= l }
}
