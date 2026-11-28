package com.naseem.mazda6smart.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.naseem.mazda6.core.maintenance.DueLevel
import com.naseem.mazda6.core.maintenance.MaintenancePlanner
import com.naseem.mazda6.core.obd.Pid
import com.naseem.mazda6smart.App
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.util.Prefs
import com.naseem.mazda6smart.vehicle.Connection
import com.naseem.mazda6smart.vehicle.VehicleService
import com.naseem.mazda6smart.vehicle.VehicleState

class MainActivity : BaseActivity() {

    override val observesVehicle = true

    private lateinit var obdStatus: TextView
    private lateinit var alertsBar: TextView
    private lateinit var carSub: TextView
    private lateinit var rpm: GaugeView
    private lateinit var speed: GaugeView
    private lateinit var coolant: GaugeView
    private lateinit var voltage: GaugeView
    private var maintenanceDue = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        obdStatus = findViewById(R.id.txt_obd_status)
        alertsBar = findViewById(R.id.txt_alerts)
        carSub = findViewById(R.id.txt_car_sub)
        rpm = findViewById<GaugeView>(R.id.gauge_rpm).apply { label = getString(R.string.pid_rpm); unit = "rpm"; maxValue = 7000f; warnAt = 6500f }
        speed = findViewById<GaugeView>(R.id.gauge_speed).apply { label = getString(R.string.pid_speed); unit = "km/h"; maxValue = 240f }
        coolant = findViewById<GaugeView>(R.id.gauge_coolant).apply {
            label = getString(R.string.pid_coolant); unit = if (Prefs.useFahrenheit(context)) "°F" else "°C"; minValue = 40f; maxValue = 130f; warnAt = 104f
        }
        voltage = findViewById<GaugeView>(R.id.gauge_voltage).apply {
            label = getString(R.string.pid_voltage); unit = "V"; minValue = 10f; maxValue = 16f; warnAt = 14.9f; lowWarnAt = 12.0f; decimals = 1
        }

        val screens = mapOf(
            R.id.tile_engine to EngineActivity::class.java,
            R.id.tile_diagnostics to DiagnosticsActivity::class.java,
            R.id.tile_battery to BatteryActivity::class.java,
            R.id.tile_trips to TripsActivity::class.java,
            R.id.tile_comfort to ComfortActivity::class.java,
            R.id.tile_media to MediaActivity::class.java,
            R.id.tile_maintenance to MaintenanceActivity::class.java,
            R.id.tile_encyclopedia to EncyclopediaActivity::class.java,
            R.id.tile_settings to SettingsActivity::class.java,
        )
        screens.forEach { (id, cls) -> findViewById<View>(id).setOnClickListener { startActivity(Intent(this, cls)) } }

        obdStatus.setOnClickListener { onObdPillClicked() }
        alertsBar.setOnClickListener { startActivity(Intent(this, DiagnosticsActivity::class.java)) }
        findViewById<View>(R.id.btn_lang).setOnClickListener {
            val next = if (Prefs.language(this) == "ar") "en" else "ar"
            Prefs.setLanguage(this, next)
            App.applyLanguage(next)
        }

        if (savedInstanceState == null && Prefs.autoConnect(this) && Prefs.adapterAddress(this) != null) {
            runCatching { VehicleService.connect(this, null) }
        }
    }

    private fun onObdPillClicked() {
        val s = com.naseem.mazda6smart.vehicle.VehicleHub.state
        when {
            s.connection == Connection.CONNECTED -> startActivity(Intent(this, DiagnosticsActivity::class.java))
            Prefs.adapterAddress(this) == null -> startActivity(Intent(this, SettingsActivity::class.java))
            s.connection == Connection.DISCONNECTED -> VehicleService.connect(this, null)
            else -> startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        // Maintenance reminders (from the service log)
        val db = com.naseem.mazda6smart.data.Db.get(this)
        val odo = MaintenanceScreen.currentOdometer(this)
        maintenanceDue = MaintenancePlanner.plan(db.services().map { it.record }, odo, System.currentTimeMillis(),
            MaintenanceScreen.intervals(this)).count { it.level == DueLevel.OVERDUE || it.level == DueLevel.DUE_SOON }
        coolant.unit = if (Prefs.useFahrenheit(this)) "°F" else "°C"
        onVehicle(com.naseem.mazda6smart.vehicle.VehicleHub.state)
    }

    override fun onVehicle(state: VehicleState) {
        obdStatus.setText(Labels.connection(state.connection))
        obdStatus.setTextColor(ContextCompat.getColor(this,
            if (state.connection == Connection.CONNECTED) R.color.mz_ok else R.color.mz_text_dim))

        rpm.value = state[Pid.RPM]?.toFloat()
        speed.value = state[Pid.SPEED]?.toFloat()
        val c = state[Pid.COOLANT_TEMP]
        coolant.value = c?.let { if (Prefs.useFahrenheit(this)) (it * 9 / 5 + 32).toFloat() else it.toFloat() }
        coolant.warnAt = if (Prefs.useFahrenheit(this)) 219f else 104f
        coolant.minValue = if (Prefs.useFahrenheit(this)) 104f else 40f
        coolant.maxValue = if (Prefs.useFahrenheit(this)) 266f else 130f
        voltage.value = state.bestVoltage?.toFloat()

        val odo = MaintenanceScreen.currentOdometer(this)
        val parts = mutableListOf(getString(R.string.car_sub))
        if (odo != null) parts += getString(R.string.odometer_value, odo)
        carSub.text = parts.joinToString("  ·  ")

        val messages = state.alerts.map { AlertText.title(this, it.type) + (if (it.detail.isNotEmpty()) " (${it.detail})" else "") }.toMutableList()
        if (maintenanceDue > 0) messages += getString(R.string.alert_maintenance_count, maintenanceDue)
        alertsBar.visibility = if (messages.isEmpty()) View.GONE else View.VISIBLE
        alertsBar.text = "⚠  " + messages.joinToString("   •   ")
    }
}
