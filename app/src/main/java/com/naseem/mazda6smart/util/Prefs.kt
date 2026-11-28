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

/** v3 settings (photos, prayer, radio, HUD…). */
object Prefs3 {
    private fun p(ctx: Context) = Prefs.get(ctx)

    /** "asset:<path>" or "user" (photo chosen by the user) — car shown on the dashboard. */
    fun heroPhoto(ctx: Context): String = p(ctx).getString("hero", "asset:photos/hero/mazda6_red_1.webp")!!
    fun setHeroPhoto(ctx: Context, v: String) = p(ctx).edit().putString("hero", v).apply()

    /** "asset:<path>", "user" or "none". */
    fun background(ctx: Context): String = p(ctx).getString("bg", "asset:photos/bg/road_1.webp")!!
    fun setBackground(ctx: Context, v: String) = p(ctx).edit().putString("bg", v).apply()

    fun prayerMethod(ctx: Context): String = p(ctx).getString("prayer_method", "OMAN")!!
    fun setPrayerMethod(ctx: Context, v: String) = p(ctx).edit().putString("prayer_method", v).apply()
    fun prayerAdjust(ctx: Context, prayer: String): Int = p(ctx).getInt("prayer_adj_$prayer", 0)
    fun setPrayerAdjust(ctx: Context, prayer: String, v: Int) = p(ctx).edit().putInt("prayer_adj_$prayer", v).apply()

    /** Last known position (GPS); defaults to Muscat until the first fix. */
    fun lastLat(ctx: Context): Double = p(ctx).getFloat("lat", 23.588f).toDouble()
    fun lastLng(ctx: Context): Double = p(ctx).getFloat("lng", 58.3829f).toDouble()
    fun hasFix(ctx: Context): Boolean = p(ctx).contains("lat")
    fun setLastPosition(ctx: Context, lat: Double, lng: Double) =
        p(ctx).edit().putFloat("lat", lat.toFloat()).putFloat("lng", lng.toFloat()).apply()

    fun mediaSource(ctx: Context): String = p(ctx).getString("media_source", "radio")!!
    fun setMediaSource(ctx: Context, v: String) = p(ctx).edit().putString("media_source", v).apply()

    fun hudMirror(ctx: Context) = p(ctx).getBoolean("hud_mirror", false)
    fun setHudMirror(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("hud_mirror", v).apply()

    fun best0to100(ctx: Context): Long = p(ctx).getLong("best_0_100", 0L)
    fun setBest0to100(ctx: Context, v: Long) = p(ctx).edit().putLong("best_0_100", v).apply()

    /** Package-name fragment of the app whose notifications are shown on the dashboard. */
    fun notesApp(ctx: Context): String = p(ctx).getString("notes_app", "infocar")!!
}
