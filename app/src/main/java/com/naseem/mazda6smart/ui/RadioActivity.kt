package com.naseem.mazda6smart.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.radio.Favorites
import com.naseem.mazda6smart.radio.RadioDirectory
import com.naseem.mazda6smart.radio.RadioHub
import com.naseem.mazda6smart.radio.RadioService
import com.naseem.mazda6smart.radio.RadioStatus
import com.naseem.mazda6smart.radio.Station

/** Internet radio: search the public directory (Quran, news, music…), favourites, play. */
class RadioActivity : BaseActivity(), RadioHub.Listener {

    private lateinit var results: ListView
    private lateinit var favList: ListView
    private lateinit var status: TextView
    private lateinit var resultsTitle: TextView
    private var found: List<Station> = emptyList()
    private var favs: List<Station> = emptyList()
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.radio_title)

        // left: now playing + favourites (list needs its own scroll → replace ScrollView)
        val scroll = findViewById<android.view.View>(R.id.scroll_left)
        val parent = scroll.parent as LinearLayout
        val idx = parent.indexOfChild(scroll)
        parent.removeView(scroll)
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundResource(R.drawable.bg_panel); setPadding(12.dp(context), 12.dp(context), 12.dp(context), 12.dp(context)) }
        parent.addView(left, idx, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = 10.dp(this@RadioActivity) })
        left.addSection(getString(R.string.radio_now))
        status = left.addNote("", R.color.mz_text, 17f)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        left.addView(row)
        val prev = row.addButton("⏮", outline = true) { RadioService.prev(this) }
        val toggle = row.addButton("⏯", outline = false) { RadioService.toggle(this) }
        val next = row.addButton("⏭", outline = true) { RadioService.next(this) }
        listOf(prev, toggle, next).forEach { it.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(3.dp(this@RadioActivity), 0, 3.dp(this@RadioActivity), 0) } }
        left.addSection(getString(R.string.radio_favorites))
        favList = ListView(this).apply { divider = null }
        left.addView(favList, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        left.addNote(getString(R.string.radio_fav_hint), size = 12f)
        favList.setOnItemClickListener { _, _, pos, _ -> favs.getOrNull(pos)?.let { RadioService.play(this, it) } }
        favList.setOnItemLongClickListener { _, _, pos, _ -> favs.getOrNull(pos)?.let { Favorites.toggle(this, it); renderFavs() }; true }

        // right: search
        val right = findViewById<LinearLayout>(R.id.panel_right)
        val search = right.addInput(getString(R.string.radio_search_hint))
        search.imeOptions = EditorInfo.IME_ACTION_SEARCH
        search.setOnEditorActionListener { v, _, _ -> load(v.text.toString()); true }
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        right.addView(chips)
        listOf(R.string.radio_q_quran to "quran", R.string.radio_q_oman to "#OM", R.string.radio_q_news to "news", R.string.radio_q_arabic to "arabic")
            .forEach { (label, q) ->
                chips.addButton(getString(label), outline = true) { load(q) }.layoutParams =
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(3.dp(this@RadioActivity), 0, 3.dp(this@RadioActivity), 0) }
            }
        resultsTitle = right.addSection(getString(R.string.radio_results))
        results = ListView(this).apply { divider = null }
        right.addView(results, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        right.addNote(getString(R.string.radio_result_hint), size = 12f)
        results.setOnItemClickListener { _, _, pos, _ -> found.getOrNull(pos)?.let { RadioService.play(this, it) } }
        results.setOnItemLongClickListener { _, _, pos, _ ->
            found.getOrNull(pos)?.let { Favorites.toggle(this, it); renderFavs(); renderResults() }; true
        }

        renderFavs()
        load("quran")
    }

    private fun load(q: String) {
        resultsTitle.setText(R.string.radio_loading)
        Thread {
            val list = try { if (q.startsWith("#")) RadioDirectory.byCountry(q.substring(1)) else RadioDirectory.search(q) } catch (e: Exception) { null }
            main.post {
                if (isFinishing) return@post
                if (list == null) {
                    resultsTitle.setText(R.string.radio_offline)
                    Toast.makeText(this, R.string.radio_offline, Toast.LENGTH_SHORT).show()
                } else {
                    found = list
                    resultsTitle.text = getString(R.string.radio_found, list.size)
                    renderResults()
                }
            }
        }.start()
    }

    private fun sub(s: Station) = listOf(s.country, s.tags.split(',').take(3).joinToString(", "), if (s.bitrate > 0) "${s.bitrate} kbps" else "")
        .filter { it.isNotBlank() }.joinToString(" · ")

    private fun renderResults() {
        results.adapter = RowAdapter(this, found.map { Row((if (Favorites.isFav(this, it)) "★ " else "") + it.name, sub(it)) })
    }

    private fun renderFavs() {
        favs = Favorites.all(this)
        favList.adapter = RowAdapter(this, if (favs.isEmpty()) listOf(Row(getString(R.string.radio_no_favs), ""))
            else favs.map { Row("★ " + it.name, sub(it), R.color.mz_text) })
    }

    override fun onStart() { super.onStart(); RadioHub.observe(this) }
    override fun onStop() { RadioHub.remove(this); super.onStop() }

    override fun onRadio(station: Station?, status: RadioStatus) {
        this.status.text = (station?.name ?: getString(R.string.radio_choose)) + "\n" + getString(when (status) {
            RadioStatus.PLAYING -> R.string.radio_playing
            RadioStatus.BUFFERING -> R.string.radio_buffering
            RadioStatus.PAUSED -> R.string.radio_paused
            RadioStatus.ERROR -> R.string.radio_error
            RadioStatus.IDLE -> R.string.radio_idle
        })
    }
}
