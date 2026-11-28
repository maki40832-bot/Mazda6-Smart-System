package com.naseem.mazda6smart.radio

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.CopyOnWriteArraySet

data class Station(val id: String, val name: String, val url: String, val country: String, val tags: String, val bitrate: Int) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("url", url)
        .put("country", country).put("tags", tags).put("bitrate", bitrate)

    companion object {
        fun fromJson(o: JSONObject) = Station(o.optString("id"), o.optString("name"), o.optString("url"),
            o.optString("country"), o.optString("tags"), o.optInt("bitrate"))
    }
}

/** Client for the public Radio Browser directory (radio-browser.info) — real, community-maintained station list. */
object RadioDirectory {
    private val SERVERS = listOf("https://de1.api.radio-browser.info", "https://nl1.api.radio-browser.info",
        "https://at1.api.radio-browser.info", "https://fi1.api.radio-browser.info")

    private fun fetch(path: String): String {
        var last: Exception? = null
        for (s in SERVERS) {
            try {
                val c = (URL(s + path).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7000; readTimeout = 9000
                    setRequestProperty("User-Agent", "Mazda6SmartSystem/3.0")
                }
                try { return c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
            } catch (e: Exception) { last = e }
        }
        throw last ?: IllegalStateException("no server")
    }

    private fun parse(text: String): List<Station> {
        val a = JSONArray(text)
        return List(a.length()) { i ->
            val o = a.getJSONObject(i)
            Station(o.optString("stationuuid"), o.optString("name").trim(), o.optString("url_resolved").ifBlank { o.optString("url") },
                o.optString("country"), o.optString("tags"), o.optInt("bitrate"))
        }.filter { it.url.startsWith("http") && it.name.isNotBlank() }.distinctBy { it.name.lowercase() }
    }

    fun search(query: String): List<Station> =
        parse(fetch("/json/stations/search?name=" + URLEncoder.encode(query, "UTF-8") +
            "&limit=80&hidebroken=true&order=clickcount&reverse=true"))

    fun byCountry(code: String): List<Station> =
        parse(fetch("/json/stations/search?countrycode=$code&limit=80&hidebroken=true&order=clickcount&reverse=true"))
}

object Favorites {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("radio", Context.MODE_PRIVATE)

    fun all(ctx: Context): List<Station> = try {
        val a = JSONArray(prefs(ctx).getString("fav", "[]"))
        List(a.length()) { Station.fromJson(a.getJSONObject(it)) }
    } catch (e: Exception) { emptyList() }

    private fun save(ctx: Context, list: List<Station>) {
        val a = JSONArray(); list.forEach { a.put(it.toJson()) }
        prefs(ctx).edit().putString("fav", a.toString()).apply()
    }

    fun isFav(ctx: Context, s: Station) = all(ctx).any { it.url == s.url }
    fun toggle(ctx: Context, s: Station) {
        val l = all(ctx)
        save(ctx, if (l.any { it.url == s.url }) l.filterNot { it.url == s.url } else l + s)
    }

    fun last(ctx: Context): Station? = prefs(ctx).getString("last", null)?.let { runCatching { Station.fromJson(JSONObject(it)) }.getOrNull() }
    fun setLast(ctx: Context, s: Station) = prefs(ctx).edit().putString("last", s.toJson().toString()).apply()
}

enum class RadioStatus { IDLE, BUFFERING, PLAYING, PAUSED, ERROR }

object RadioHub {
    fun interface Listener { fun onRadio(station: Station?, status: RadioStatus) }

    private val listeners = CopyOnWriteArraySet<Listener>()
    private val main = Handler(Looper.getMainLooper())
    @Volatile var station: Station? = null
        private set
    @Volatile var status = RadioStatus.IDLE
        private set

    fun set(s: Station?, st: RadioStatus) {
        station = s; status = st
        main.post { listeners.forEach { it.onRadio(s, st) } }
    }

    fun observe(l: Listener) { listeners += l; l.onRadio(station, status) }
    fun remove(l: Listener) { listeners -= l }
}
