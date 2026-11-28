package com.naseem.mazda6smart.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/** Loads bundled (assets) or user-chosen photos, down-sampled to keep memory low on the head unit. */
object Photos {
    const val USER_HERO = "user_hero.jpg"
    const val USER_BG = "user_bg.jpg"

    fun load(ctx: Context, spec: String, userFile: String, maxPx: Int): Bitmap? = try {
        when {
            spec.startsWith("asset:") -> ctx.assets.open(spec.removePrefix("asset:")).use { decode(it.readBytes(), maxPx) }
            spec == "user" -> File(ctx.filesDir, userFile).takeIf { it.exists() }?.readBytes()?.let { decode(it, maxPx) }
            else -> null
        }
    } catch (e: Exception) { null }

    fun decode(bytes: ByteArray, maxPx: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= maxPx) s *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })
    }

    /** Copies a picked image into app storage (re-encoded, max 1600 px). */
    fun importUserPhoto(ctx: Context, uri: Uri, target: String): Boolean = try {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
        val bmp = decode(bytes, 1600)
        if (bmp == null) false else {
            File(ctx.filesDir, target).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            true
        }
    } catch (e: Exception) { false }

    /** Bundled photo for an encyclopedia model (same slug rule as scripts/fetch_photos.py). */
    fun modelAsset(wikiTitle: String): String =
        "photos/models/" + wikiTitle.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_') + ".webp"

    fun assetExists(ctx: Context, path: String): Boolean = try { ctx.assets.open(path).close(); true } catch (e: Exception) { false }
}
