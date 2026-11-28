package com.naseem.mazda6smart.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.encyclopedia.CarModel
import com.naseem.mazda6smart.encyclopedia.Encyclopedia
import com.naseem.mazda6smart.encyclopedia.Maker
import com.naseem.mazda6smart.encyclopedia.WikiImageLoader

/** Offline encyclopedia of manufacturers & models; photos are fetched from Wikipedia when online. */
class EncyclopediaActivity : BaseActivity() {

    private lateinit var makers: List<Maker>
    private var filtered: List<Maker> = emptyList()
    private lateinit var makerList: ListView
    private lateinit var header: TextView
    private lateinit var info: TextView
    private lateinit var models: ListView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.menu_encyclopedia)
        makers = Encyclopedia.makers(this)

        // Left: search + makers (list needs its own scrolling, so replace the ScrollView content)
        val scroll = findViewById<View>(R.id.scroll_left)
        val parent = scroll.parent as LinearLayout
        val idx = parent.indexOfChild(scroll)
        parent.removeView(scroll)
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundResource(R.drawable.bg_panel); setPadding(12.dp(context), 12.dp(context), 12.dp(context), 12.dp(context)) }
        parent.addView(left, idx, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.8f).apply { marginEnd = 10.dp(this@EncyclopediaActivity) })
        val search = left.addInput(getString(R.string.enc_search))
        makerList = ListView(this).apply { divider = null }
        left.addView(makerList, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { filter(s?.toString().orEmpty()) }
        })
        makerList.setOnItemClickListener { _, _, pos, _ -> filtered.getOrNull(pos)?.let { show(it) } }

        val right = findViewById<LinearLayout>(R.id.panel_right)
        header = right.addSection("")
        header.textSize = 24f
        info = right.addNote("", R.color.mz_text_dim, 15f)
        models = ListView(this).apply { divider = null }
        right.addView(models, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        right.addNote(getString(R.string.enc_attribution), size = 12f)

        filter("")
        (makers.firstOrNull { it.name == "Mazda" } ?: makers.firstOrNull())?.let { show(it) }
    }

    private fun makerName(m: Maker) = if (isArabic) m.nameAr else m.name

    private fun filter(q: String) {
        val query = q.trim().lowercase()
        filtered = if (query.isEmpty()) makers else makers.filter { m ->
            m.name.lowercase().contains(query) || m.nameAr.contains(query) || m.models.any { it.name.lowercase().contains(query) }
        }
        makerList.adapter = RowAdapter(this, filtered.map { Row(makerName(it), (if (isArabic) it.countryAr else it.country) + " · " + it.founded) })
    }

    private fun show(m: Maker) {
        header.text = makerName(m)
        val parts = mutableListOf(
            getString(R.string.enc_country, if (isArabic) m.countryAr else m.country),
            getString(R.string.enc_founded, m.founded),
        )
        if (m.parent.isNotBlank()) parts += getString(R.string.enc_parent, m.parent)
        parts += getString(R.string.enc_models_count, m.models.size)
        info.text = parts.joinToString("  ·  ")
        models.adapter = ModelAdapter(m.models)
    }

    private val cache = object : android.util.LruCache<String, android.graphics.Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: android.graphics.Bitmap) = value.byteCount
    }

    private inner class ModelAdapter(private val items: List<CarModel>) : ArrayAdapter<CarModel>(this@EncyclopediaActivity, R.layout.item_model, items) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = convertView ?: LayoutInflater.from(context).inflate(R.layout.item_model, parent, false)
            val m = items[position]
            v.findViewById<TextView>(R.id.model_name).text = m.name
            v.findViewById<TextView>(R.id.model_info).text = "${m.years}  ·  ${Labels.body(context, m.body)}"
            val img = v.findViewById<ImageView>(R.id.model_image)
            val asset = com.naseem.mazda6smart.util.Photos.modelAsset(m.wiki)
            val local = cache[asset] ?: try {
                context.assets.open(asset).use { com.naseem.mazda6smart.util.Photos.decode(it.readBytes(), 320) }
            } catch (e: Exception) { null }
            img.tag = m.wiki
            if (local != null) {
                cache.put(asset, local)
                img.setImageBitmap(local)
            } else {
                // not bundled → try Wikipedia online
                val fallback = if (m.name.startsWith("Mazda6")) R.drawable.car_mazda6 else R.drawable.ic_cars
                WikiImageLoader.get(context).load(m.wiki, img, fallback)
            }
            return v
        }
    }
}
