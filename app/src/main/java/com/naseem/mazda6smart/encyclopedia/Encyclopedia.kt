package com.naseem.mazda6smart.encyclopedia

import android.content.Context
import org.json.JSONObject

data class CarModel(val name: String, val years: String, val body: String, val wiki: String)

data class Maker(
    val name: String,
    val nameAr: String,
    val country: String,
    val countryAr: String,
    val founded: Int,
    val parent: String,
    val wiki: String,
    val models: List<CarModel>,
)

/** Offline catalogue of manufacturers and models (assets/encyclopedia.json). */
object Encyclopedia {
    @Volatile private var cache: List<Maker>? = null

    fun makers(ctx: Context): List<Maker> = cache ?: synchronized(this) {
        cache ?: load(ctx).also { cache = it }
    }

    private fun load(ctx: Context): List<Maker> {
        val text = ctx.assets.open("encyclopedia.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val arr = JSONObject(text).getJSONArray("makers")
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val ms = o.getJSONArray("models")
            Maker(
                o.getString("name"), o.getString("nameAr"), o.getString("country"), o.getString("countryAr"),
                o.getInt("founded"), o.optString("parent"), o.getString("wiki"),
                List(ms.length()) { j ->
                    val m = ms.getJSONObject(j)
                    CarModel(m.getString("name"), m.getString("years"), m.getString("body"), m.getString("wiki"))
                },
            )
        }.sortedBy { it.name }
    }
}
