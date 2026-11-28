package com.naseem.mazda6smart.ui

import android.os.Bundle
import android.text.format.DateFormat
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.naseem.mazda6.core.trip.TripSummary
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.data.Db
import com.naseem.mazda6smart.data.TripRow
import com.naseem.mazda6smart.util.Prefs
import com.naseem.mazda6smart.vehicle.VehicleState
import java.util.Date

/** Trips are recorded automatically from real OBD speed/RPM by the vehicle service; manual entries are optional. */
class TripsActivity : BaseActivity() {

    override val observesVehicle = true

    private lateinit var curDuration: TextView
    private lateinit var curDistance: TextView
    private lateinit var curAvg: TextView
    private lateinit var curMax: TextView
    private lateinit var curIdle: TextView
    private lateinit var curFuel: TextView
    private lateinit var totals: TextView
    private lateinit var list: ListView
    private var trips: List<TripRow> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.menu_trips)

        val left = findViewById<LinearLayout>(R.id.panel_left)
        left.addSection(getString(R.string.trip_current))
        curDuration = left.addValueRow(getString(R.string.trip_duration), getString(R.string.no_value), big = true)
        curDistance = left.addValueRow(getString(R.string.trip_distance), getString(R.string.no_value), big = true)
        curAvg = left.addValueRow(getString(R.string.trip_avg_speed), getString(R.string.no_value))
        curMax = left.addValueRow(getString(R.string.trip_max_speed), getString(R.string.no_value))
        curIdle = left.addValueRow(getString(R.string.trip_idle), getString(R.string.no_value))
        curFuel = left.addValueRow(getString(R.string.trip_fuel_est), getString(R.string.no_value))
        left.addNote(getString(R.string.trip_auto_note))

        left.addSection(getString(R.string.trip_manual))
        val km = left.addInput(getString(R.string.trip_distance_hint), DECIMAL)
        val fuel = left.addInput(getString(R.string.trip_fuel_hint), DECIMAL)
        val note = left.addInput(getString(R.string.trip_note_hint))
        left.addButton(getString(R.string.trip_save)) {
            val d = parse(km.text.toString())
            if (d == null || d <= 0) {
                Toast.makeText(this, R.string.trip_invalid, Toast.LENGTH_SHORT).show()
            } else {
                val now = System.currentTimeMillis()
                Db.get(this).addTrip(TripSummary(now, now, d, 0.0, 0, parse(fuel.text.toString())), "manual", note.text.toString().trim())
                km.text.clear(); fuel.text.clear(); note.text.clear()
                refresh()
            }
        }

        val right = findViewById<LinearLayout>(R.id.panel_right)
        right.addSection(getString(R.string.trips_title))
        totals = right.addNote("", R.color.mz_red_bright, 16f)
        list = ListView(this).apply { divider = null }
        right.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        right.addNote(getString(R.string.trip_delete_hint), size = 13f)
        list.setOnItemLongClickListener { _, _, pos, _ ->
            val t = trips.getOrNull(pos) ?: return@setOnItemLongClickListener true
            AlertDialog.Builder(this).setMessage(R.string.trip_confirm_delete)
                .setPositiveButton(R.string.yes) { _, _ -> Db.get(this).deleteTrip(t.id); refresh() }
                .setNegativeButton(R.string.no, null).show()
            true
        }
    }

    private fun parse(s: String): Double? = s.trim().replace(',', '.').replace('٫', '.').toDoubleOrNull()?.takeIf { it > 0 }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val db = Db.get(this)
        trips = db.trips()
        val t = db.totals()
        totals.text = getString(R.string.trip_totals, t.count, Prefs.fmt(t.km), Labels.duration(t.durationMs), Prefs.fmt(t.fuel))
        val df = DateFormat.getMediumDateFormat(this)
        val tf = DateFormat.getTimeFormat(this)
        list.adapter = RowAdapter(this, trips.map { r ->
            val s = r.summary
            val title = "${Prefs.fmt(s.distanceKm)} km" + (if (s.durationMs > 0) "  ·  ${Labels.duration(s.durationMs)}" else "") +
                (if (r.note.isNotBlank()) "  ·  ${r.note}" else "")
            val parts = mutableListOf("${df.format(Date(s.startMs))} ${tf.format(Date(s.startMs))}")
            if (s.durationMs > 0) parts += getString(R.string.trip_avg_value, s.avgSpeedKmh.toInt(), s.maxSpeedKmh.toInt())
            s.litersPer100Km?.let { parts += getString(R.string.trip_consumption, Prefs.fmt(it)) }
            parts += getString(if (r.source == "obd") R.string.trip_source_obd else R.string.trip_source_manual)
            Row(title, parts.joinToString("  ·  "))
        })
        if (trips.isEmpty()) list.adapter = RowAdapter(this, listOf(Row(getString(R.string.trip_empty), "")))
    }

    override fun onVehicle(state: VehicleState) {
        val t = state.currentTrip
        val dash = getString(R.string.no_value)
        curDuration.text = t?.let { Labels.duration(it.durationMs) } ?: dash
        curDistance.text = t?.let { "${Prefs.fmt(it.distanceKm, 2)} km" } ?: dash
        curAvg.text = t?.let { "${it.avgSpeedKmh.toInt()} km/h" } ?: dash
        curMax.text = t?.let { "${it.maxSpeedKmh.toInt()} km/h" } ?: dash
        curIdle.text = t?.let { Labels.duration(it.idleMs) } ?: dash
        curFuel.text = t?.fuelLiters?.let { "${Prefs.fmt(it, 2)} L" } ?: dash
    }
}
