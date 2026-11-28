package com.naseem.mazda6smart.ui

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.naseem.mazda6.core.obd.Pid
import com.naseem.mazda6.core.safety.ComfortFunction
import com.naseem.mazda6.core.safety.ComfortGate
import com.naseem.mazda6.core.safety.ComfortResult
import com.naseem.mazda6.core.safety.SafeComfortController
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.comfort.ComfortBackends
import com.naseem.mazda6smart.vehicle.VehicleState

/**
 * Climate & comfort. Shows real temperatures read over OBD. Control is OPTIONAL and only unlocked by
 * [SafeComfortController] when a documented, vehicle-verified backend passes its self-test and the user opts in.
 */
class ComfortActivity : BaseActivity() {

    override val observesVehicle = true

    private lateinit var controller: SafeComfortController
    private lateinit var ambient: TextView
    private lateinit var intake: TextView
    private lateinit var coolant: TextView
    private lateinit var gateText: TextView
    private lateinit var controls: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.menu_comfort)
        controller = ComfortBackends.controller(this)

        val left = findViewById<LinearLayout>(R.id.panel_left)
        left.addSection(getString(R.string.comfort_temps))
        ambient = left.addValueRow(Labels.pid(this, Pid.AMBIENT_TEMP), getString(R.string.no_value), big = true)
        intake = left.addValueRow(Labels.pid(this, Pid.INTAKE_AIR_TEMP), getString(R.string.no_value))
        coolant = left.addValueRow(Labels.pid(this, Pid.COOLANT_TEMP), getString(R.string.no_value))
        left.addNote(getString(R.string.comfort_temps_note))

        val right = findViewById<LinearLayout>(R.id.panel_right)
        right.addSection(getString(R.string.comfort_control))
        gateText = right.addNote("", R.color.mz_warn, 16f)
        right.addNote(getString(R.string.comfort_conditions))
        right.addButton(getString(R.string.comfort_self_test), outline = true) {
            val ok = controller.runSelfTest()
            Toast.makeText(this, if (ok) R.string.comfort_self_test_ok else R.string.comfort_self_test_fail, Toast.LENGTH_LONG).show()
            render()
        }
        controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        right.addView(controls)
        right.addNote(getString(R.string.comfort_forbidden), R.color.mz_text_dim, 13f)
        render()
    }

    private fun render() {
        val gate = controller.gate()
        gateText.text = getString(when (gate) {
            ComfortGate.NO_BACKEND -> R.string.gate_no_backend
            ComfortGate.UNDOCUMENTED -> R.string.gate_undocumented
            ComfortGate.VEHICLE_NOT_VERIFIED -> R.string.gate_vehicle
            ComfortGate.SELF_TEST_REQUIRED -> R.string.gate_self_test
            ComfortGate.USER_DISABLED -> R.string.gate_user
            ComfortGate.READY -> R.string.gate_ready
        })
        controls.removeAllViews()
        if (gate != ComfortGate.READY) return
        val state = controller.readState()
        controls.addButton(getString(R.string.comfort_ac_toggle)) { send(ComfortFunction.AC_POWER, if ((state[ComfortFunction.AC_POWER] ?: 0) == 1) 0 else 1) }
        controls.addButton(getString(R.string.comfort_fan_up), outline = true) {
            send(ComfortFunction.FAN_SPEED, ((state[ComfortFunction.FAN_SPEED] ?: 0) + 1).coerceAtMost(ComfortFunction.FAN_SPEED.max))
        }
        controls.addButton(getString(R.string.comfort_fan_down), outline = true) {
            send(ComfortFunction.FAN_SPEED, ((state[ComfortFunction.FAN_SPEED] ?: 0) - 1).coerceAtLeast(0))
        }
        controls.addButton(getString(R.string.comfort_recirc), outline = true) {
            send(ComfortFunction.RECIRCULATION, if ((state[ComfortFunction.RECIRCULATION] ?: 0) == 1) 0 else 1)
        }
    }

    private fun send(f: ComfortFunction, value: Int) {
        val r = controller.set(f, value)
        if (r is ComfortResult.Rejected) Toast.makeText(this, getString(R.string.comfort_rejected, r.reason), Toast.LENGTH_SHORT).show()
        render()
    }

    override fun onVehicle(state: VehicleState) {
        ambient.text = Labels.value(this, Pid.AMBIENT_TEMP, state[Pid.AMBIENT_TEMP])
        intake.text = Labels.value(this, Pid.INTAKE_AIR_TEMP, state[Pid.INTAKE_AIR_TEMP])
        coolant.text = Labels.value(this, Pid.COOLANT_TEMP, state[Pid.COOLANT_TEMP])
    }
}
