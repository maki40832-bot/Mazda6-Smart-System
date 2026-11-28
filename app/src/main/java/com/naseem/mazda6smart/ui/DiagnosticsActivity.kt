package com.naseem.mazda6smart.ui

import android.os.Bundle
import android.text.format.DateFormat
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.button.MaterialButton
import com.naseem.mazda6.core.dtc.DtcDictionary
import com.naseem.mazda6.core.vin.VinDecoder
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.data.Db
import com.naseem.mazda6smart.vehicle.Connection
import com.naseem.mazda6smart.vehicle.VehicleService
import com.naseem.mazda6smart.vehicle.VehicleState
import java.util.Calendar
import java.util.Date

/** OBD-II diagnostics: MIL, stored / pending / permanent DTCs with descriptions, VIN, history. READ-ONLY. */
class DiagnosticsActivity : BaseActivity() {

    override val observesVehicle = true

    private lateinit var connection: TextView
    private lateinit var protocol: TextView
    private lateinit var vin: TextView
    private lateinit var mil: TextView
    private lateinit var lastRead: TextView
    private lateinit var list: ListView
    private lateinit var title: TextView
    private var showHistory = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.diag_title)

        val left = findViewById<LinearLayout>(R.id.panel_left)
        left.addSection(getString(R.string.diag_status))
        connection = left.addValueRow(getString(R.string.diag_connection), getString(R.string.no_value))
        protocol = left.addValueRow(getString(R.string.diag_protocol), getString(R.string.no_value))
        vin = left.addValueRow("VIN", getString(R.string.no_value))
        mil = left.addValueRow(getString(R.string.diag_mil), getString(R.string.no_value))
        lastRead = left.addValueRow(getString(R.string.diag_last_read), getString(R.string.no_value))
        left.addButton(getString(R.string.diag_read_codes)) {
            if (com.naseem.mazda6smart.vehicle.VehicleHub.state.connection != Connection.CONNECTED) {
                Toast.makeText(this, R.string.diag_not_connected, Toast.LENGTH_SHORT).show()
            } else {
                VehicleService.readDtcs(this)
                Toast.makeText(this, R.string.diag_reading, Toast.LENGTH_SHORT).show()
            }
        }
        val toggle: MaterialButton = left.addButton(getString(R.string.diag_history), outline = true) {}
        toggle.setOnClickListener {
            showHistory = !showHistory
            toggle.setText(if (showHistory) R.string.diag_current else R.string.diag_history)
            onVehicle(com.naseem.mazda6smart.vehicle.VehicleHub.state)
        }
        left.addNote(getString(R.string.diag_readonly_note), R.color.mz_warn)

        val right = findViewById<LinearLayout>(R.id.panel_right)
        title = right.addSection(getString(R.string.diag_codes_title))
        list = ListView(this).apply { divider = null }
        right.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun describe(code: String): String {
        val d = DtcDictionary.describe(code)
        return if (isArabic) d.ar else d.en
    }

    override fun onVehicle(state: VehicleState) {
        connection.text = getString(Labels.connection(state.connection)) + (state.deviceName?.let { " ($it)" } ?: "")
        protocol.text = state.protocol?.let { getString(R.string.protocol_value, it) } ?: getString(R.string.no_value)
        val v = state.vin
        vin.text = if (v == null) getString(R.string.no_value) else {
            val info = VinDecoder.decode(v, Calendar.getInstance().get(Calendar.YEAR) + 1)
            listOfNotNull(v, info?.manufacturer, info?.modelYear?.toString()).joinToString(" · ")
        }
        mil.text = when (state.milOn) {
            true -> getString(R.string.diag_mil_on, state.dtcCount ?: 0)
            false -> getString(R.string.diag_mil_off)
            null -> getString(R.string.no_value)
        }
        mil.setTextColor(getColor(if (state.milOn == true) R.color.mz_red_bright else R.color.mz_text))
        lastRead.text = if (state.dtcReadTime > 0) DateFormat.getTimeFormat(this).format(Date(state.dtcReadTime)) else getString(R.string.no_value)

        val rows = ArrayList<Row>()
        if (showHistory) {
            title.setText(R.string.diag_history)
            val df = DateFormat.getMediumDateFormat(this)
            Db.get(this).dtcHistory().forEach {
                rows += Row("${it.code}  ·  ${df.format(Date(it.time))}", describe(it.code) + "  (" + kind(it.kind) + ")")
            }
            if (rows.isEmpty()) rows += Row(getString(R.string.diag_no_history), "")
        } else {
            title.setText(R.string.diag_codes_title)
            state.storedDtcs?.forEach { rows += Row(it, describe(it) + "  (" + kind("stored") + ")", R.color.mz_red_bright) }
            state.pendingDtcs?.forEach { rows += Row(it, describe(it) + "  (" + kind("pending") + ")", R.color.mz_warn) }
            state.permanentDtcs?.forEach { rows += Row(it, describe(it) + "  (" + kind("permanent") + ")", R.color.mz_text) }
            if (rows.isEmpty()) {
                rows += Row(getString(if (state.storedDtcs == null) R.string.diag_not_read else R.string.diag_no_codes), "")
            }
        }
        list.adapter = RowAdapter(this, rows)
    }

    private fun kind(k: String) = getString(when (k) {
        "pending" -> R.string.dtc_pending
        "permanent" -> R.string.dtc_permanent
        else -> R.string.dtc_stored
    })
}
