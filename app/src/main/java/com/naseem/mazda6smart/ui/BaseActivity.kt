package com.naseem.mazda6smart.ui

import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.util.Prefs
import com.naseem.mazda6smart.vehicle.VehicleHub
import com.naseem.mazda6smart.vehicle.VehicleState

/** Common behaviour for every head-unit screen. Screens that show live data override [onVehicle]. */
abstract class BaseActivity : AppCompatActivity(), VehicleHub.Listener {

    protected open val observesVehicle: Boolean = false

    /** Photo backdrop behind the glass panels (the home screen draws its own). */
    protected open val usesBackdrop: Boolean = true

    override fun onPostCreate(savedInstanceState: android.os.Bundle?) {
        super.onPostCreate(savedInstanceState)
        if (usesBackdrop) window.setBackgroundDrawable(BackdropDrawable.create(this))
    }

    protected fun setupHeader(@StringRes title: Int) {
        findViewById<TextView>(R.id.txt_header_title)?.setText(title)
        findViewById<View>(R.id.btn_back)?.setOnClickListener { finish() }
    }

    override fun onStart() {
        super.onStart()
        if (observesVehicle) VehicleHub.observe(this)
    }

    override fun onStop() {
        VehicleHub.remove(this)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        applyKeepScreen()
    }

    protected fun applyKeepScreen() {
        if (Prefs.keepScreenOn(this)) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onVehicleState(state: VehicleState) {
        onVehicle(state)
    }

    protected open fun onVehicle(state: VehicleState) {}

    protected val isArabic: Boolean get() = resources.configuration.locales[0].language == "ar"
}
