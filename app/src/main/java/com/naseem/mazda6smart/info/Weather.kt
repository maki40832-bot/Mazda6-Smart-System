package com.naseem.mazda6smart.info

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.naseem.mazda6smart.util.Prefs3
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class Weather(val tempC: Double, val isDay: Boolean, val code: Int, val time: Long)

/** Current weather from Open-Meteo (free, no API key) for the car's GPS position; cached 20 min. */
object WeatherRepo {
    @Volatile var current: Weather? = null
        private set
    @Volatile private var loading = false
    private val main = Handler(Looper.getMainLooper())

    fun refresh(ctx: Context, done: (Weather?) -> Unit) {
        val c = current
        if (c != null && System.currentTimeMillis() - c.time < 20 * 60_000) { done(c); return }
        if (loading) return
        loading = true
        val lat = Prefs3.lastLat(ctx); val lng = Prefs3.lastLng(ctx)
        Thread {
            val w = try {
                val url = String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,is_day,weather_code", lat, lng)
                val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000 }
                val text = try { conn.inputStream.bufferedReader().use { it.readText() } } finally { conn.disconnect() }
                val cur = JSONObject(text).getJSONObject("current")
                Weather(cur.getDouble("temperature_2m"), cur.optInt("is_day", 1) == 1, cur.optInt("weather_code", 0), System.currentTimeMillis())
            } catch (e: Exception) { null }
            if (w != null) current = w
            loading = false
            main.post { done(w ?: current) }
        }.start()
    }

    /** Simple symbol for WMO weather codes. */
    fun symbol(w: Weather): String = when {
        w.code in 95..99 -> "⛈"
        w.code in 51..67 || w.code in 80..82 -> "🌧"
        w.code in 71..77 -> "❄"
        w.code in 45..48 -> "🌫"
        w.code in 1..3 -> if (w.isDay) "⛅" else "☁"
        else -> if (w.isDay) "☀" else "☾"
    }
}
