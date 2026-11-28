package com.naseem.mazda6smart.ui

import android.content.Context
import com.naseem.mazda6.core.alerts.AlertType
import com.naseem.mazda6.core.battery.BatteryState
import com.naseem.mazda6.core.maintenance.DueLevel
import com.naseem.mazda6.core.maintenance.MaintenanceType
import com.naseem.mazda6.core.obd.Pid
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.util.Prefs
import com.naseem.mazda6smart.vehicle.Connection

/** Localized names and value formatting for core enums. */
object Labels {

    fun pid(ctx: Context, p: Pid): String = ctx.getString(when (p) {
        Pid.ENGINE_LOAD -> R.string.pid_engine_load
        Pid.COOLANT_TEMP -> R.string.pid_coolant
        Pid.SHORT_FUEL_TRIM_B1 -> R.string.pid_stft
        Pid.LONG_FUEL_TRIM_B1 -> R.string.pid_ltft
        Pid.INTAKE_PRESSURE -> R.string.pid_map
        Pid.RPM -> R.string.pid_rpm
        Pid.SPEED -> R.string.pid_speed
        Pid.TIMING_ADVANCE -> R.string.pid_timing
        Pid.INTAKE_AIR_TEMP -> R.string.pid_iat
        Pid.MAF -> R.string.pid_maf
        Pid.THROTTLE_POSITION -> R.string.pid_throttle
        Pid.O2_B1S1 -> R.string.pid_o2_s1
        Pid.O2_B1S2 -> R.string.pid_o2_s2
        Pid.RUN_TIME -> R.string.pid_runtime
        Pid.FUEL_LEVEL -> R.string.pid_fuel_level
        Pid.BAROMETRIC -> R.string.pid_baro
        Pid.CATALYST_TEMP_B1S1 -> R.string.pid_cat_temp
        Pid.MODULE_VOLTAGE -> R.string.pid_voltage
        Pid.AMBIENT_TEMP -> R.string.pid_ambient
    })

    fun value(ctx: Context, p: Pid, v: Double?): String {
        if (v == null) return ctx.getString(R.string.no_value)
        return when (p.unit) {
            "°C" -> Prefs.formatTemp(ctx, v)
            "s" -> duration(v.toLong() * 1000)
            "rpm", "km/h", "kPa" -> "${v.toInt()} ${p.unit}"
            "V" -> "${Prefs.fmt(v, if (p == Pid.MODULE_VOLTAGE) 1 else 3)} V"
            else -> "${Prefs.fmt(v)} ${p.unit}"
        }
    }

    fun duration(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, sec)
        else String.format(java.util.Locale.US, "%d:%02d", m, sec)
    }

    fun connection(c: Connection) = when (c) {
        Connection.CONNECTED -> R.string.obd_connected
        Connection.CONNECTING -> R.string.obd_connecting
        Connection.RECONNECTING -> R.string.obd_reconnecting
        Connection.DISCONNECTED -> R.string.obd_disconnected
    }

    fun battery(ctx: Context, s: BatteryState): String = ctx.getString(when (s) {
        BatteryState.CHARGING_OK -> R.string.bat_charging_ok
        BatteryState.UNDERCHARGING -> R.string.bat_undercharging
        BatteryState.OVERCHARGING -> R.string.bat_overcharging
        BatteryState.FULL -> R.string.bat_full
        BatteryState.GOOD -> R.string.bat_good
        BatteryState.LOW -> R.string.bat_low
        BatteryState.DISCHARGED -> R.string.bat_discharged
        BatteryState.UNKNOWN -> R.string.bat_unknown
    })

    fun batteryColor(s: BatteryState) = when (s) {
        BatteryState.CHARGING_OK, BatteryState.FULL, BatteryState.GOOD -> R.color.mz_ok
        BatteryState.LOW, BatteryState.UNDERCHARGING -> R.color.mz_warn
        BatteryState.DISCHARGED, BatteryState.OVERCHARGING -> R.color.mz_red_bright
        BatteryState.UNKNOWN -> R.color.mz_text_dim
    }

    fun maintenance(ctx: Context, t: MaintenanceType): String = ctx.getString(when (t) {
        MaintenanceType.ENGINE_OIL -> R.string.mt_engine_oil
        MaintenanceType.OIL_FILTER -> R.string.mt_oil_filter
        MaintenanceType.AIR_FILTER -> R.string.mt_air_filter
        MaintenanceType.CABIN_FILTER -> R.string.mt_cabin_filter
        MaintenanceType.SPARK_PLUGS -> R.string.mt_spark_plugs
        MaintenanceType.COOLANT -> R.string.mt_coolant
        MaintenanceType.BRAKE_INSPECTION -> R.string.mt_brakes
        MaintenanceType.TIRE_ROTATION -> R.string.mt_tires
        MaintenanceType.TRANSMISSION_FLUID -> R.string.mt_transmission
        MaintenanceType.BATTERY_CHECK -> R.string.mt_battery
    })

    fun due(ctx: Context, l: DueLevel): String = ctx.getString(when (l) {
        DueLevel.OK -> R.string.due_ok
        DueLevel.DUE_SOON -> R.string.due_soon
        DueLevel.OVERDUE -> R.string.due_overdue
        DueLevel.NEVER_RECORDED -> R.string.due_never
    })

    fun dueColor(l: DueLevel) = when (l) {
        DueLevel.OK -> R.color.mz_ok
        DueLevel.DUE_SOON -> R.color.mz_warn
        DueLevel.OVERDUE -> R.color.mz_red_bright
        DueLevel.NEVER_RECORDED -> R.color.mz_text_dim
    }

    fun body(ctx: Context, body: String): String = ctx.getString(when (body) {
        "sedan" -> R.string.body_sedan
        "suv" -> R.string.body_suv
        "hatchback" -> R.string.body_hatchback
        "coupe" -> R.string.body_coupe
        "pickup" -> R.string.body_pickup
        "roadster" -> R.string.body_roadster
        "wagon" -> R.string.body_wagon
        else -> R.string.no_value
    })
}

object AlertText {
    fun title(ctx: Context, t: AlertType): String = ctx.getString(when (t) {
        AlertType.COOLANT_HOT -> R.string.alert_coolant_hot
        AlertType.COOLANT_CRITICAL -> R.string.alert_coolant_critical
        AlertType.CHARGING_LOW -> R.string.alert_charging_low
        AlertType.CHARGING_HIGH -> R.string.alert_charging_high
        AlertType.BATTERY_LOW -> R.string.alert_battery_low
        AlertType.CHECK_ENGINE -> R.string.alert_check_engine
        AlertType.NEW_FAULT_CODE -> R.string.alert_new_dtc
        AlertType.FUEL_LOW -> R.string.alert_fuel_low
        AlertType.MAINTENANCE_DUE -> R.string.alert_maintenance
    })
}
