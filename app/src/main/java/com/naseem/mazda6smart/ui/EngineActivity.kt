package com.naseem.mazda6smart.ui

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.naseem.mazda6.core.obd.Pid
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.vehicle.Connection
import com.naseem.mazda6smart.vehicle.VehicleState

/** Engine & sensors: every standard PID the ECU reports, live. Unsupported PIDs are labelled, never faked. */
class EngineActivity : BaseActivity() {

    override val observesVehicle = true
    private val rows = LinkedHashMap<Pid, TextView>()
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.menu_engine)

        val left = findViewById<LinearLayout>(R.id.panel_left)
        left.addSection(getString(R.string.live_sensors))
        status = left.addNote(getString(R.string.obd_disconnected))
        val order = listOf(Pid.RPM, Pid.SPEED, Pid.COOLANT_TEMP, Pid.ENGINE_LOAD, Pid.THROTTLE_POSITION, Pid.MAF,
            Pid.INTAKE_AIR_TEMP, Pid.INTAKE_PRESSURE, Pid.TIMING_ADVANCE, Pid.SHORT_FUEL_TRIM_B1, Pid.LONG_FUEL_TRIM_B1,
            Pid.O2_B1S1, Pid.O2_B1S2, Pid.CATALYST_TEMP_B1S1, Pid.FUEL_LEVEL, Pid.MODULE_VOLTAGE, Pid.BAROMETRIC,
            Pid.AMBIENT_TEMP, Pid.RUN_TIME)
        for (p in order) rows[p] = left.addValueRow(Labels.pid(this, p), getString(R.string.no_value))

        val right = findViewById<LinearLayout>(R.id.panel_right)
        val scroll = ScrollView(this)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(box)
        right.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        box.addSection(getString(R.string.engine_specs_title))
        box.addValueRow(getString(R.string.spec_code), "MZR L5-VE")
        box.addValueRow(getString(R.string.spec_type), getString(R.string.spec_type_value))
        box.addValueRow(getString(R.string.spec_displacement), "2488 cc")
        box.addValueRow(getString(R.string.spec_power), "170 hp @ 6000 rpm")
        box.addValueRow(getString(R.string.spec_torque), "226 Nm @ 4000 rpm")
        box.addValueRow(getString(R.string.spec_bore_stroke), "89 × 100 mm")
        box.addValueRow(getString(R.string.spec_compression), "9.7 : 1")
        box.addValueRow(getString(R.string.spec_fuel), getString(R.string.spec_fuel_value))
        box.addValueRow(getString(R.string.spec_oil), getString(R.string.spec_oil_value))
        box.addNote(getString(R.string.spec_note), R.color.mz_warn, 13f)
    }

    override fun onVehicle(state: VehicleState) {
        status.text = getString(Labels.connection(state.connection)) +
            (state.protocol?.let { "  ·  " + getString(R.string.protocol_value, it) } ?: "")
        val known = state.connection == Connection.CONNECTED && state.supported.isNotEmpty()
        for ((pid, view) in rows) {
            view.text = when {
                state.live.containsKey(pid) -> Labels.value(this, pid, state.live[pid])
                known && pid.number !in state.supported -> getString(R.string.not_supported)
                else -> getString(R.string.no_value)
            }
        }
    }
}
