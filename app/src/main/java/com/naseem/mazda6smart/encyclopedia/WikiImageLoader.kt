package com.naseem.mazda6smart.encyclopedia

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * Loads a representative photo for a Wikipedia article (Wikimedia Commons image, shown with attribution).
 * Memory-light for a 4 GB head unit: bitmaps are down-sampled, memory cache is capped, disk cache ≤ 40 MB.
 */
class WikiImageLoader private constructor(ctx: Context) {

    private val app = ctx.applicationContext
    private val dir = File(app.cacheDir, "wiki").apply { mkdirs() }
    private val pool = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private val memory = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 16).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun load(title: String, target: ImageView, fallbackRes: Int, maxPx: Int = 480) {
        target.tag = title
        memory.get(title)?.let { target.setImageBitmap(it); return }
        target.setImageResource(fallbackRes)
        pool.execute {
            val bmp = try { fetch(title, maxPx) } catch (e: Exception) { null }
            if (bmp != null) memory.put(title, bmp)
            main.post { if (target.tag == title && bmp != null) target.setImageBitmap(bmp) }
        }
    }

    private fun online(): Boolean {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        @Suppress("DEPRECATION")
        return cm.activeNetworkInfo?.isConnected == true
    }

    private fun fetch(title: String, maxPx: Int): Bitmap? {
        val file = File(dir, title.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".img")
        if (!file.exists()) {
            if (!online()) return null
            val api = "https://en.wikipedia.org/api/rest_v1/page/summary/" + URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20")
            val json = JSONObject(httpText(api))
            val src = json.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.isNotBlank() } ?: return null
            httpToFile(src, file)
            trimDisk()
        }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, opts)
        var sample = 1
        while (opts.outWidth / (sample * 2) >= maxPx) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
            inSampleSize = sample; inPreferredConfig = Bitmap.Config.RGB_565
        })
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8_000; readTimeout = 12_000
        setRequestProperty("User-Agent", "Mazda6SmartSystem/2.0 (Android head-unit app)")
    }

    private fun httpText(url: String): String {
        val c = open(url)
        try { return c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }

    private fun httpToFile(url: String, file: File) {
        val c = open(url)
        try {
            val tmp = File(file.path + ".tmp")
            c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.renameTo(file)
        } finally { c.disconnect() }
    }

    private fun trimDisk() {
        val files = dir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= 40L * 1024 * 1024) break
            total -= f.length(); f.delete()
        }
    }

    companion object {
        @Volatile private var instance: WikiImageLoader? = null
        fun get(ctx: Context) = instance ?: synchronized(this) { instance ?: WikiImageLoader(ctx).also { instance = it } }
    }
}
