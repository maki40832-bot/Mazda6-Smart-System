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
    // --- head-unit GPS (real, independent of OBD) ---
    val gpsFix: Boolean = false,
    val gpsSpeed: Double? = null,
    val gpsBearing: Float? = null,
    val gpsAltitude: Double? = null,
    val gpsAccuracy: Float? = null,
    val gpsSatellites: Int? = null,
    val gpsTrip: TripSummary? = null,
    // --- 0-100 timer ---
    val perfPhase: String = "WAITING_FOR_STOP",
    val perfStart: Long = 0,
    val perfLast0to100: Long? = null,
    val perfLast0to60: Long? = null,
) {
    operator fun get(pid: Pid): Double? = live[pid]
    /** Best available real speed: OBD first, then GPS. */
    val speed: Double? get() = live[Pid.SPEED] ?: gpsSpeed
    val speedSource: String? get() = if (live[Pid.SPEED] != null) "OBD" else if (gpsSpeed != null) "GPS" else null
    /** Trip in progress: OBD-recorded if connected, otherwise GPS-recorded. */
    val activeTrip: TripSummary? get() = currentTrip ?: gpsTrip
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
