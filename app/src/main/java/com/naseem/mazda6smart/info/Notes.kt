package com.naseem.mazda6smart.info

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArraySet

data class Note(val time: Long, val app: String, val title: String, val text: String)

/** Notifications captured from Infocar (or another chosen app) — shown on the dashboard. Last 30 kept. */
object NotesHub {
    fun interface Listener { fun onNotes(notes: List<Note>) }

    private val listeners = CopyOnWriteArraySet<Listener>()
    private val main = Handler(Looper.getMainLooper())
    @Volatile var notes: List<Note> = emptyList()
        private set
    private var loaded = false

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val raw = ctx.getSharedPreferences("notes", Context.MODE_PRIVATE).getString("list", null) ?: return
        notes = try {
            val a = JSONArray(raw)
            List(a.length()) { val o = a.getJSONObject(it); Note(o.getLong("t"), o.getString("a"), o.getString("h"), o.getString("x")) }
        } catch (e: Exception) { emptyList() }
    }

    fun add(ctx: Context, n: Note) {
        load(ctx)
        // same title+text as the newest → just refresh the time (ongoing notifications update often)
        val list = notes.toMutableList()
        if (list.isNotEmpty() && list[0].title == n.title && list[0].text == n.text) list[0] = n else list.add(0, n)
        notes = list.take(30)
        val a = JSONArray()
        notes.forEach { a.put(JSONObject().put("t", it.time).put("a", it.app).put("h", it.title).put("x", it.text)) }
        ctx.getSharedPreferences("notes", Context.MODE_PRIVATE).edit().putString("list", a.toString()).apply()
        val snapshot = notes
        main.post { listeners.forEach { it.onNotes(snapshot) } }
    }

    fun observe(ctx: Context, l: Listener) { load(ctx); listeners += l; l.onNotes(notes) }
    fun remove(l: Listener) { listeners -= l }
}
