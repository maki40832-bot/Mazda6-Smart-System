package com.naseem.mazda6smart.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.naseem.mazda6smart.App
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.util.Compat
import com.naseem.mazda6smart.util.Prefs
import com.naseem.mazda6smart.vehicle.Connection
import com.naseem.mazda6smart.vehicle.VehicleService
import com.naseem.mazda6smart.vehicle.VehicleState

class SettingsActivity : BaseActivity() {
    companion object { private const val REQ_HERO = 61; private const val REQ_BG = 62 }

    override val observesVehicle = true

    private lateinit var spinner: Spinner
    private lateinit var connectBtn: MaterialButton
    private lateinit var connStatus: TextView
    private var devices: List<BluetoothDevice> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.menu_settings)

        val left = findViewById<LinearLayout>(R.id.panel_left)

        // --- OBD adapter ---
        left.addSection(getString(R.string.set_adapter))
        connStatus = left.addNote("", R.color.mz_text, 16f)
        spinner = Spinner(this).apply { setBackgroundResource(R.drawable.bg_input) }
        left.addView(spinner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 56.dp(this)))
        connectBtn = left.addButton(getString(R.string.diag_connect)) { onConnect() }
        left.addButton(getString(R.string.set_refresh_devices), outline = true) { loadDevices() }
        left.addView(switch(R.string.set_auto_connect, Prefs.autoConnect(this)) { Prefs.setAutoConnect(this, it) })
        left.addNote(getString(R.string.set_adapter_note), size = 13f)

        // --- Display ---
        left.addSection(getString(R.string.settings_language))
        left.addView(radios(listOf(R.string.lang_ar, R.string.lang_en), if (Prefs.language(this) == "ar") 0 else 1) { i ->
            val code = if (i == 0) "ar" else "en"
            if (code != Prefs.language(this)) { Prefs.setLanguage(this, code); App.applyLanguage(code) }
        })
        left.addSection(getString(R.string.settings_temp))
        left.addView(radios(listOf(R.string.temp_c, R.string.temp_f), if (Prefs.useFahrenheit(this)) 1 else 0) { i -> Prefs.setFahrenheit(this, i == 1) })
        left.addView(switch(R.string.settings_keep_screen, Prefs.keepScreenOn(this)) { Prefs.setKeepScreenOn(this, it); applyKeepScreen() })

        // --- Photos ---
        left.addSection(getString(R.string.set_photos))
        left.addNote(getString(R.string.set_hero), R.color.mz_text, 16f)
        left.addView(radios(listOf(R.string.photo_red_1, R.string.photo_red_2, R.string.photo_mine),
            when (com.naseem.mazda6smart.util.Prefs3.heroPhoto(this)) {
                "asset:photos/hero/mazda6_red_2.webp" -> 1; "user" -> 2; else -> 0
            }) { i ->
            when (i) {
                0 -> com.naseem.mazda6smart.util.Prefs3.setHeroPhoto(this, "asset:photos/hero/mazda6_red_1.webp")
                1 -> com.naseem.mazda6smart.util.Prefs3.setHeroPhoto(this, "asset:photos/hero/mazda6_red_2.webp")
                else -> pick(REQ_HERO)
            }
        })
        left.addNote(getString(R.string.set_bg), R.color.mz_text, 16f)
        left.addView(radios(listOf(R.string.photo_road_1, R.string.photo_road_2, R.string.photo_mine, R.string.photo_none),
            when (com.naseem.mazda6smart.util.Prefs3.background(this)) {
                "asset:photos/bg/road_2.webp" -> 1; "user" -> 2; "none" -> 3; else -> 0
            }) { i ->
            when (i) {
                0 -> com.naseem.mazda6smart.util.Prefs3.setBackground(this, "asset:photos/bg/road_1.webp")
                1 -> com.naseem.mazda6smart.util.Prefs3.setBackground(this, "asset:photos/bg/road_2.webp")
                2 -> pick(REQ_BG)
                else -> com.naseem.mazda6smart.util.Prefs3.setBackground(this, "none")
            }
        })
        left.addNote(getString(R.string.set_photos_note), size = 12f)

        // --- Infocar / notifications ---
        left.addSection(getString(R.string.menu_notes))
        left.addButton(getString(R.string.notes_grant), outline = true) {
            try { startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (e: Exception) { }
        }

        // --- Comfort opt-in ---
        left.addSection(getString(R.string.menu_comfort))
        lateinit var comfortSwitch: SwitchMaterial
        comfortSwitch = switch(R.string.set_comfort_opt_in, Prefs.comfortOptIn(this)) { on ->
            if (on) {
                AlertDialog.Builder(this).setTitle(R.string.set_comfort_opt_in).setMessage(R.string.set_comfort_warning)
                    .setPositiveButton(R.string.yes) { _, _ -> Prefs.setComfortOptIn(this, true) }
                    .setNegativeButton(R.string.no) { _, _ -> comfortSwitch.isChecked = false }
                    .setOnCancelListener { comfortSwitch.isChecked = false }
                    .show()
            } else Prefs.setComfortOptIn(this, false)
        }
        left.addView(comfortSwitch)

        // --- Right: compatibility & about ---
        val right = findViewById<LinearLayout>(R.id.panel_right)
        val scroll = android.widget.ScrollView(this)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(box)
        right.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        box.addSection(getString(R.string.compat_title))
        val r = Compat.report(this)
        fun ok(b: Boolean) = if (b) "  ✓" else "  ✗"
        box.addValueRow(getString(R.string.compat_device), r.model)
        box.addValueRow(getString(R.string.compat_android), "${r.androidVersion} (API ${r.sdk})" + ok(r.sdkOk))
        box.addValueRow(getString(R.string.compat_abi), r.abi)
        box.addValueRow(getString(R.string.compat_ram), "${r.totalRamMb} MB" + ok(r.ramOk))
        box.addValueRow(getString(R.string.compat_heap), "${r.heapLimitMb} MB")
        box.addValueRow(getString(R.string.compat_storage), "${Prefs.fmt(r.freeStorageGb)} / ${Prefs.fmt(r.totalStorageGb)} GB" + ok(r.storageOk))
        box.addValueRow(getString(R.string.compat_bluetooth), if (r.bluetooth) "✓" else "✗")

        box.addSection(getString(R.string.settings_about))
        box.addNote(getString(R.string.about_device), R.color.mz_text, 15f)
        val version = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "?" }
        box.addNote(getString(R.string.about_version, version))
        box.addNote(getString(R.string.about_safety), R.color.mz_warn, 15f)

        if (hasBtPermission()) loadDevices() else requestBtPermission()
    }

    private fun switch(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) = SwitchMaterial(this).apply {
        setText(label); textSize = 18f; setTextColor(getColor(R.color.mz_text)); isChecked = checked
        minHeight = 56.dp(context)
        setOnCheckedChangeListener { _, on -> onChange(on) }
    }

    private fun radios(labels: List<Int>, selected: Int, onSelect: (Int) -> Unit) = RadioGroup(this).apply {
        orientation = RadioGroup.HORIZONTAL
        labels.forEachIndexed { i, l ->
            addView(RadioButton(context).apply {
                id = 1000 + i; setText(l); maxLines = 1; textSize = 18f; setTextColor(getColor(R.color.mz_text))
                buttonTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.mz_red_bright))
            }, RadioGroup.LayoutParams(0, 56.dp(context), 1f))
        }
        check(1000 + selected)
        setOnCheckedChangeListener { _, id -> onSelect(id - 1000) }
    }

    private fun pick(req: Int) {
        val i = android.content.Intent(android.content.Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(android.content.Intent.CATEGORY_OPENABLE)
        try { startActivityForResult(android.content.Intent.createChooser(i, getString(R.string.photo_mine)), req) }
        catch (e: Exception) { toast(R.string.no_app) }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        val target = if (requestCode == REQ_HERO) com.naseem.mazda6smart.util.Photos.USER_HERO else com.naseem.mazda6smart.util.Photos.USER_BG
        if (com.naseem.mazda6smart.util.Photos.importUserPhoto(this, uri, target)) {
            if (requestCode == REQ_HERO) com.naseem.mazda6smart.util.Prefs3.setHeroPhoto(this, "user")
            else com.naseem.mazda6smart.util.Prefs3.setBackground(this, "user")
            toast(R.string.saved)
        } else toast(R.string.photo_failed)
    }

    private fun hasBtPermission() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun requestBtPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 41)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) loadDevices()
    }

    @SuppressLint("MissingPermission")
    private fun loadDevices() {
        val adapter = (getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        devices = when {
            adapter == null -> { toast(R.string.diag_bt_unsupported); emptyList() }
            !adapter.isEnabled -> { toast(R.string.diag_bt_off); emptyList() }
            else -> try { adapter.bondedDevices?.toList().orEmpty() } catch (e: SecurityException) { emptyList() }
        }
        devices = devices.sortedByDescending { d ->
            val n = (d.name ?: "").uppercase()
            n.contains("OBD") || n.contains("ELM") || n.contains("VLINK") || n.contains("V-LINK")
        }
        val names = devices.map { "${it.name ?: "?"}  (${it.address})" }
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            names.ifEmpty { listOf(getString(R.string.diag_no_paired)) })
        val saved = Prefs.adapterAddress(this)
        devices.indexOfFirst { it.address == saved }.takeIf { it >= 0 }?.let { spinner.setSelection(it) }
    }

    private fun onConnect() {
        if (com.naseem.mazda6smart.vehicle.VehicleHub.state.connection != Connection.DISCONNECTED) {
            VehicleService.disconnect(this); return
        }
        if (!hasBtPermission()) { requestBtPermission(); return }
        val d = devices.getOrNull(spinner.selectedItemPosition)
        if (d == null) { toast(R.string.diag_no_paired); return }
        Prefs.setAdapterAddress(this, d.address)
        VehicleService.connect(this, d.address)
    }

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_LONG).show()

    override fun onVehicle(state: VehicleState) {
        connStatus.text = getString(Labels.connection(state.connection)) + (state.error?.let { "\n" + getString(R.string.diag_error, it) } ?: "")
        connectBtn.setText(if (state.connection == Connection.DISCONNECTED) R.string.diag_connect else R.string.diag_disconnect)
    }
}
