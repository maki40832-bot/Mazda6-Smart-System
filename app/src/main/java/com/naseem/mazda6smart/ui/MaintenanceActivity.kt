package com.naseem.mazda6smart.ui

import android.content.Context
import android.os.Bundle
import android.text.format.DateFormat
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.naseem.mazda6.core.maintenance.DueStatus
import com.naseem.mazda6.core.maintenance.MaintenancePlanner
import com.naseem.mazda6.core.maintenance.MaintenanceType
import com.naseem.mazda6.core.maintenance.ServiceRecord
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.data.Db
import com.naseem.mazda6smart.util.Prefs
import java.util.Date

object MaintenanceScreen {
    /** User-entered odometer + distance of OBD-recorded trips since then. */
    fun currentOdometer(ctx: Context): Int? {
        val base = Prefs.odometerBaseKm(ctx) ?: return null
        return base + Db.get(ctx).kmSince(Prefs.odometerBaseTime(ctx)).toInt()
    }

    fun intervals(ctx: Context): Map<MaintenanceType, Pair<Int, Int>> = MaintenanceType.entries.associateWith {
        Prefs.intervalKm(ctx, it.name, it.defaultKm) to Prefs.intervalMonths(ctx, it.name, it.defaultMonths)
    }
}

/** Service log + due reminders (km and time based). */
class MaintenanceActivity : BaseActivity() {

    private lateinit var odoText: TextView
    private lateinit var list: ListView
    private var plan: List<DueStatus> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.menu_maintenance)

        val left = findViewById<LinearLayout>(R.id.panel_left)
        left.addSection(getString(R.string.odometer))
        odoText = left.addValueRow(getString(R.string.odometer_current), getString(R.string.no_value), big = true)
        val odoInput = left.addInput(getString(R.string.odometer_hint), NUMBER)
        left.addButton(getString(R.string.odometer_update), outline = true) {
            val km = odoInput.text.toString().trim().toIntOrNull()
            if (km == null || km < 0 || km > 2_000_000) Toast.makeText(this, R.string.invalid_number, Toast.LENGTH_SHORT).show()
            else { Prefs.setOdometer(this, km); odoInput.text.clear(); refresh() }
        }
        left.addNote(getString(R.string.odometer_note), size = 13f)

        left.addSection(getString(R.string.service_add))
        val types = MaintenanceType.entries
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MaintenanceActivity, android.R.layout.simple_spinner_dropdown_item, types.map { Labels.maintenance(this@MaintenanceActivity, it) })
            setBackgroundResource(R.drawable.bg_input)
        }
        left.addView(spinner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 56.dp(this)))
        val odo = left.addInput(getString(R.string.service_odo_hint), NUMBER)
        val cost = left.addInput(getString(R.string.service_cost_hint), DECIMAL)
        val note = left.addInput(getString(R.string.service_note_hint))
        left.addButton(getString(R.string.service_save)) {
            val km = odo.text.toString().trim().toIntOrNull() ?: MaintenanceScreen.currentOdometer(this)
            if (km == null) {
                Toast.makeText(this, R.string.service_need_odo, Toast.LENGTH_SHORT).show()
            } else {
                Db.get(this).addService(ServiceRecord(types[spinner.selectedItemPosition], km, System.currentTimeMillis(),
                    cost.text.toString().trim().replace(',', '.').toDoubleOrNull(), note.text.toString().trim()))
                odo.text.clear(); cost.text.clear(); note.text.clear()
                Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
                refresh()
            }
        }

        val right = findViewById<LinearLayout>(R.id.panel_right)
        right.addSection(getString(R.string.service_plan))
        list = ListView(this).apply { divider = null }
        right.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        right.addNote(getString(R.string.service_plan_note), size = 13f)
        list.setOnItemClickListener { _, _, pos, _ -> plan.getOrNull(pos)?.let { showDetails(it.type) } }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val odo = MaintenanceScreen.currentOdometer(this)
        odoText.text = odo?.let { getString(R.string.odometer_value, it) } ?: getString(R.string.no_value)
        val records = Db.get(this).services().map { it.record }
        plan = MaintenancePlanner.plan(records, odo, System.currentTimeMillis(), MaintenanceScreen.intervals(this))
        list.adapter = RowAdapter(this, plan.map { s ->
            val parts = mutableListOf(Labels.due(this, s.level))
            s.remainingKm?.let { parts += getString(if (it >= 0) R.string.remaining_km else R.string.over_km, kotlin.math.abs(it)) }
            s.remainingDays?.let { parts += getString(if (it >= 0) R.string.remaining_days else R.string.over_days, kotlin.math.abs(it)) }
            Row(Labels.maintenance(this, s.type), parts.joinToString("  ·  "), Labels.dueColor(s.level))
        })
    }

    private fun showDetails(type: MaintenanceType) {
        val df = DateFormat.getMediumDateFormat(this)
        val rows = Db.get(this).services().filter { it.record.type == type }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24.dp(context), 8.dp(context), 24.dp(context), 0) }
        box.addSection(getString(R.string.service_history))
        if (rows.isEmpty()) box.addNote(getString(R.string.service_none))
        rows.take(8).forEach { r ->
            box.addNote("• ${df.format(Date(r.record.dateMs))}  ·  ${getString(R.string.odometer_value, r.record.odometerKm)}" +
                (r.record.cost?.let { "  ·  ${Prefs.fmt(it, 3)}" } ?: "") + (if (r.record.note.isNotBlank()) "  ·  ${r.record.note}" else ""), R.color.mz_text, 16f)
        }
        box.addSection(getString(R.string.service_interval))
        val km: EditText = box.addInput(getString(R.string.interval_km_hint), NUMBER).apply { setText(Prefs.intervalKm(context, type.name, type.defaultKm).toString()) }
        val months: EditText = box.addInput(getString(R.string.interval_months_hint), NUMBER).apply { setText(Prefs.intervalMonths(context, type.name, type.defaultMonths).toString()) }
        AlertDialog.Builder(this)
            .setTitle(Labels.maintenance(this, type))
            .setView(box)
            .setPositiveButton(R.string.save) { _, _ ->
                val k = km.text.toString().toIntOrNull()
                val m = months.text.toString().toIntOrNull()
                if (k != null && m != null && k > 0 && m > 0) Prefs.setInterval(this, type.name, k, m)
                refresh()
            }
            .setNeutralButton(R.string.service_delete_last) { _, _ ->
                rows.firstOrNull()?.let { Db.get(this).deleteService(it.id) }
                refresh()
            }
            .setNegativeButton(R.string.close, null)
            .show()
    }
}
