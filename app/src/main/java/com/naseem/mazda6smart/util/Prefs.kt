package com.naseem.mazda6smart.util

import android.content.Context
import android.content.SharedPreferences
import java.util.Locale

object Prefs {
    private const val FILE = "mazda6_smart"

    fun get(ctx: Context): SharedPreferences = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun str(ctx: Context, k: String, d: String?) = get(ctx).getString(k, d)
    private fun put(ctx: Context, k: String, v: String?) = get(ctx).edit().putString(k, v).apply()
    private fun bool(ctx: Context, k: String, d: Boolean) = get(ctx).getBoolean(k, d)
    private fun putBool(ctx: Context, k: String, v: Boolean) = get(ctx).edit().putBoolean(k, v).apply()

    fun language(ctx: Context): String = str(ctx, "lang", "ar") ?: "ar"
    fun setLanguage(ctx: Context, v: String) = put(ctx, "lang", v)

    fun useFahrenheit(ctx: Context) = bool(ctx, "temp_f", false)
    fun setFahrenheit(ctx: Context, v: Boolean) = putBool(ctx, "temp_f", v)

    fun keepScreenOn(ctx: Context) = bool(ctx, "keep_screen", true)
    fun setKeepScreenOn(ctx: Context, v: Boolean) = putBool(ctx, "keep_screen", v)

    /** MAC address of the ELM327 adapter used last time. */
    fun adapterAddress(ctx: Context): String? = str(ctx, "adapter", null)
    fun setAdapterAddress(ctx: Context, v: String?) = put(ctx, "adapter", v)

    fun autoConnect(ctx: Context) = bool(ctx, "auto_connect", true)
    fun setAutoConnect(ctx: Context, v: Boolean) = putBool(ctx, "auto_connect", v)

    fun vin(ctx: Context): String? = str(ctx, "vin", null)
    fun setVin(ctx: Context, v: String?) = put(ctx, "vin", v)

    /** Odometer reading entered by the user, and when; OBD trips recorded afterwards are added to it. */
    fun odometerBaseKm(ctx: Context): Int? = get(ctx).getInt("odo_km", -1).takeIf { it >= 0 }
    fun odometerBaseTime(ctx: Context): Long = get(ctx).getLong("odo_time", 0L)
    fun setOdometer(ctx: Context, km: Int, time: Long = System.currentTimeMillis()) =
        get(ctx).edit().putInt("odo_km", km).putLong("odo_time", time).apply()

    /** Comfort control opt-in (only effective when a documented, verified backend exists). */
    fun comfortOptIn(ctx: Context) = bool(ctx, "comfort_opt_in", false)
    fun setComfortOptIn(ctx: Context, v: Boolean) = putBool(ctx, "comfort_opt_in", v)

    fun intervalKm(ctx: Context, key: String, default: Int) = get(ctx).getInt("int_km_$key", default)
    fun intervalMonths(ctx: Context, key: String, default: Int) = get(ctx).getInt("int_mo_$key", default)
    fun setInterval(ctx: Context, key: String, km: Int, months: Int) =
        get(ctx).edit().putInt("int_km_$key", km).putInt("int_mo_$key", months).apply()

    fun formatTemp(ctx: Context, celsius: Double): String =
        if (useFahrenheit(ctx)) "${(celsius * 9 / 5 + 32).toInt()} °F" else "${celsius.toInt()} °C"

    fun fmt(v: Double, decimals: Int = 1): String = String.format(Locale.US, "%.${decimals}f", v)
}
