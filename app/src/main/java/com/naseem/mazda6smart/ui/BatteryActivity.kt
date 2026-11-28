package com.naseem.mazda6smart.ui

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import com.naseem.mazda6.core.battery.BatteryAnalyzer
import com.naseem.mazda6.core.obd.Pid
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.data.Db
import com.naseem.mazda6smart.util.Prefs
import com.naseem.mazda6smart.vehicle.VehicleState

/** Battery & charging system from real voltage (ECU PID 42, or the adapter's own ATRV measurement). */
class BatteryActivity : BaseActivity() {

    override val observesVehicle = true

    private lateinit var voltage: TextView
    private lateinit var stateText: TextView
    private lateinit var soc: TextView
    private lateinit var engine: TextView
    private lateinit var source: TextView
    private lateinit var chart: SparklineView
    private lateinit var minMax: TextView
    private var lastChartLoad = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.menu_battery)

        val left = findViewById<LinearLayout>(R.id.panel_left)
        left.addSection(getString(R.string.bat_now))
        voltage = left.addValueRow(getString(R.string.pid_voltage), getString(R.string.no_value), big = true)
        stateText = left.addValueRow(getString(R.string.bat_state), getString(R.string.no_value))
        soc = left.addValueRow(getString(R.string.bat_soc), getString(R.string.no_value))
        engine = left.addValueRow(getString(R.string.bat_engine), getString(R.string.no_value))
        source = left.addValueRow(getString(R.string.bat_source), getString(R.string.no_value))
        left.addNote(getString(R.string.bat_help))

        val right = findViewById<LinearLayout>(R.id.panel_right)
        right.addSection(getString(R.string.bat_history))
        chart = SparklineView(this).apply {
            references = listOf(12.0f, 12.6f, 13.4f, 14.8f); minY = 11f; maxY = 15.5f; emptyText = getString(R.string.bat_no_history)
        }
        right.addView(chart, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        minMax = right.addNote("")
    }

    override fun onResume() {
        super.onResume()
        loadChart()
    }

    private fun loadChart() {
        lastChartLoad = System.currentTimeMillis()
        val pts = Db.get(this).batteryHistory(lastChartLoad - 24 * 3_600_000L)
        chart.points = pts.map { it.voltage.toFloat() }.toFloatArray()
        minMax.text = if (pts.isEmpty()) "" else getString(R.string.bat_minmax,
            Prefs.fmt(pts.minOf { it.voltage }), Prefs.fmt(pts.maxOf { it.voltage }), Prefs.fmt(pts.map { it.voltage }.average()))
    }

    override fun onVehicle(state: VehicleState) {
        val v = state.bestVoltage
        val report = BatteryAnalyzer.analyze(v, state[Pid.RPM])
        voltage.text = v?.let { "${Prefs.fmt(it, 2)} V" } ?: getString(R.string.no_value)
        stateText.text = Labels.battery(this, report.state)
        stateText.setTextColor(getColor(Labels.batteryColor(report.state)))
        soc.text = report.stateOfChargePercent?.let { "$it %" } ?: getString(R.string.no_value)
        engine.text = when {
            v == null -> getString(R.string.no_value)
            report.engineRunning -> getString(R.string.bat_engine_running)
            else -> getString(R.string.bat_engine_off)
        }
        source.text = when {
            state.live.containsKey(Pid.MODULE_VOLTAGE) -> getString(R.string.bat_source_ecu)
            state.adapterVoltage != null -> getString(R.string.bat_source_adapter)
            else -> getString(R.string.no_value)
        }
        if (System.currentTimeMillis() - lastChartLoad > 30_000) loadChart()
    }
}
