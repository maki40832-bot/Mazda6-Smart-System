package com.naseem.mazda6smart.ui

import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.naseem.mazda6.core.fuel.FuelCalculator
import com.naseem.mazda6.core.fuel.Refuel
import com.naseem.mazda6.core.obd.Pid
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.data.Db
import com.naseem.mazda6smart.util.Prefs
import com.naseem.mazda6smart.util.Prefs3
import com.naseem.mazda6smart.vehicle.VehicleHub
import com.naseem.mazda6smart.vehicle.VehicleService
import com.naseem.mazda6smart.vehicle.VehicleState
import java.util.Date

/** Full-screen driving view (HUD). Optional mirror mode for reflecting on the windshield at night. */
class HudActivity : BaseActivity() {
    override val usesBackdrop = false
    override val observesVehicle = true
    private lateinit var root: FrameLayout
    private lateinit var speed: TextView
    private lateinit var info: TextView
    private lateinit var src: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        speed = TextView(this).apply {
            textSize = 190f; setTextColor(0xFFFFFFFF.toInt()); typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            gravity = Gravity.CENTER; setShadowLayer(30f, 0f, 0f, 0xFFFF3B5C.toInt())
        }
        src = TextView(this).apply { textSize = 26f; setTextColor(0xFFFF3B5C.toInt()); gravity = Gravity.CENTER }
        info = TextView(this).apply { textSize = 30f; setTextColor(0xFFDDDDDD.toInt()); gravity = Gravity.CENTER }
        col.addView(speed); col.addView(src); col.addView(info)
        root.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(12.dp(context), 12.dp(context), 12.dp(context), 0) }
        bar.addButton(getString(R.string.back), outline = true) { finish() }.layoutParams = LinearLayout.LayoutParams(160.dp(this), ViewGroup.LayoutParams.WRAP_CONTENT)
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addButton(getString(R.string.hud_mirror), outline = true) {
            Prefs3.setHudMirror(this, !Prefs3.hudMirror(this)); applyMirror()
        }.layoutParams = LinearLayout.LayoutParams(200.dp(this), ViewGroup.LayoutParams.WRAP_CONTENT)
        root.addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(root)
        col.tag = "content"
        applyMirror()
    }

    private fun applyMirror() {
        root.findViewWithTag<View>("content")?.scaleX = if (Prefs3.hudMirror(this)) -1f else 1f
    }

    override fun onVehicle(state: VehicleState) {
        speed.text = state.speed?.toInt()?.toString() ?: "—"
        src.text = getString(R.string.unit_kmh) + (state.speedSource?.let { "  ·  $it" } ?: "")
        val parts = mutableListOf<String>()
        state[Pid.RPM]?.let { parts += "${it.toInt()} rpm" }
        state[Pid.COOLANT_TEMP]?.let { parts += Prefs.formatTemp(this, it) }
        state.activeTrip?.let { parts += getString(R.string.km_value, Prefs.fmt(it.distanceKm)) }
        info.text = parts.joinToString("   ·   ")
    }
}

/** 0–60 and 0–100 km/h timer using real speed (OBD preferred, GPS otherwise). */
class PerformanceActivity : BaseActivity() {
    override val observesVehicle = true
    private lateinit var big: TextView
    private lateinit var phase: TextView
    private lateinit var last: TextView
    private lateinit var best: TextView
    private lateinit var speedNow: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable { override fun run() { render(VehicleHub.state); handler.postDelayed(this, 50) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.menu_performance)
        val left = findViewById<LinearLayout>(R.id.panel_left)
        left.gravity = Gravity.CENTER_HORIZONTAL
        big = TextView(this).apply { textSize = 84f; setTextColor(getColor(R.color.mz_text)); typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD); gravity = Gravity.CENTER }
        left.addView(big)
        phase = left.addNote("", R.color.mz_pink, 20f).apply { gravity = Gravity.CENTER }
        speedNow = left.addValueRow(getString(R.string.pid_speed), "—", big = true)
        left.addButton(getString(R.string.perf_reset), outline = true) { VehicleService.resetPerf(this) }
        val right = findViewById<LinearLayout>(R.id.panel_right)
        right.addSection(getString(R.string.perf_results))
        last = right.addValueRow(getString(R.string.perf_last), "—", big = true)
        best = right.addValueRow(getString(R.string.perf_best), "—", big = true)
        right.addNote(getString(R.string.perf_note), R.color.mz_warn, 14f)
    }

    override fun onResume() { super.onResume(); handler.post(tick) }
    override fun onPause() { handler.removeCallbacks(tick); super.onPause() }

    private fun secs(ms: Long) = String.format(java.util.Locale.US, "%.2f s", ms / 1000.0)

    private fun render(s: VehicleState) {
        speedNow.text = s.speed?.let { "${it.toInt()} km/h  (${s.speedSource})" } ?: getString(R.string.no_speed_source)
        when (s.perfPhase) {
            "RUNNING" -> { big.text = secs(System.currentTimeMillis() - s.perfStart); phase.setText(R.string.perf_running) }
            "READY" -> { big.text = "0.00 s"; phase.setText(R.string.perf_ready) }
            "FINISHED" -> { big.text = s.perfLast0to100?.let { secs(it) } ?: "—"; phase.setText(R.string.perf_done) }
            else -> { big.text = "—"; phase.setText(R.string.perf_stop_first) }
        }
        last.text = s.perfLast0to100?.let { secs(it) + (s.perfLast0to60?.let { t -> "   (0–60: ${secs(t)})" } ?: "") } ?: "—"
        best.text = Prefs3.best0to100(this).takeIf { it > 0 }?.let { secs(it) } ?: "—"
    }

    override fun onVehicle(state: VehicleState) = render(state)
}

/** Fuel log: refuels, real consumption (full-to-full), cost per km, live consumption from MAF. */
class FuelActivity : BaseActivity() {
    override val observesVehicle = true
    private lateinit var list: ListView
    private lateinit var avg: TextView
    private lateinit var lastC: TextView
    private lateinit var cost: TextView
    private lateinit var price: TextView
    private lateinit var live: TextView
    private var rows: List<Pair<Long, Refuel>> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.menu_fuel)
        val left = findViewById<LinearLayout>(R.id.panel_left)
        left.addSection(getString(R.string.fuel_stats))
        live = left.addValueRow(getString(R.string.economy_now), "—", big = true)
        avg = left.addValueRow(getString(R.string.fuel_avg), "—", big = true)
        lastC = left.addValueRow(getString(R.string.fuel_last), "—")
        cost = left.addValueRow(getString(R.string.fuel_cost_km), "—")
        price = left.addValueRow(getString(R.string.fuel_price), "—")
        left.addSection(getString(R.string.fuel_add))
        val odo = left.addInput(getString(R.string.fuel_odo_hint), NUMBER)
        val liters = left.addInput(getString(R.string.fuel_liters_hint), DECIMAL)
        val paid = left.addInput(getString(R.string.fuel_paid_hint), DECIMAL)
        val full = com.google.android.material.switchmaterial.SwitchMaterial(this).apply {
            setText(R.string.fuel_full); isChecked = true; textSize = 17f; setTextColor(getColor(R.color.mz_text))
        }
        left.addView(full)
        left.addButton(getString(R.string.save)) {
            val km = odo.text.toString().trim().toIntOrNull() ?: MaintenanceScreen.currentOdometer(this)
            val l = liters.text.toString().trim().replace(',', '.').toDoubleOrNull()
            if (km == null || l == null || l <= 0) {
                Toast.makeText(this, R.string.fuel_invalid, Toast.LENGTH_SHORT).show()
            } else {
                Db.get(this).addRefuel(Refuel(System.currentTimeMillis(), km, l, paid.text.toString().trim().replace(',', '.').toDoubleOrNull(), full.isChecked))
                odo.text.clear(); liters.text.clear(); paid.text.clear(); refresh()
            }
        }
        val right = findViewById<LinearLayout>(R.id.panel_right)
        right.addSection(getString(R.string.fuel_history))
        list = ListView(this).apply { divider = null }
        right.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        right.addNote(getString(R.string.fuel_note), size = 12f)
        list.setOnItemLongClickListener { _, _, pos, _ -> rows.getOrNull(pos)?.let { Db.get(this).deleteRefuel(it.first); refresh() }; true }
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun refresh() {
        rows = Db.get(this).refuels()
        val s = FuelCalculator.stats(rows.map { it.second })
        avg.text = s.avgLitersPer100?.let { getString(R.string.l100_value, Prefs.fmt(it)) } ?: getString(R.string.fuel_need_two)
        lastC.text = s.lastLitersPer100?.let { getString(R.string.l100_value, Prefs.fmt(it)) } ?: "—"
        cost.text = s.costPerKm?.let { Prefs.fmt(it * 1000, 0) + " " + getString(R.string.baisa_km) } ?: "—"
        price.text = s.pricePerLiter?.let { Prefs.fmt(it, 3) + " " + getString(R.string.omr_l) } ?: "—"
        val df = DateFormat.getMediumDateFormat(this)
        list.adapter = RowAdapter(this, if (rows.isEmpty()) listOf(Row(getString(R.string.fuel_empty), "")) else rows.map { (_, r) ->
            Row("${Prefs.fmt(r.liters)} L" + (r.cost?.let { " · ${Prefs.fmt(it, 3)} OMR" } ?: "") + if (r.fullTank) "  ⛽" else "",
                "${df.format(Date(r.timeMs))} · ${getString(R.string.odometer_value, r.odometerKm)}")
        })
    }

    override fun onVehicle(state: VehicleState) {
        val maf = state[Pid.MAF]
        val v = state.speed
        live.text = when {
            maf == null -> getString(R.string.fuel_need_obd)
            v != null && v >= 5 -> getString(R.string.l100_value, Prefs.fmt(FuelCalculator.litersPer100(maf, v) ?: 0.0))
            else -> Prefs.fmt(FuelCalculator.litersPerHour(maf)) + " L/h"
        }
    }
}
