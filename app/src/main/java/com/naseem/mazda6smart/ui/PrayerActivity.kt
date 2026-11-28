package com.naseem.mazda6smart.ui

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import com.naseem.mazda6.core.prayer.Method
import com.naseem.mazda6.core.prayer.Prayer
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.info.Prayers
import com.naseem.mazda6smart.util.Prefs
import com.naseem.mazda6smart.util.Prefs3
import java.util.Calendar

/** Prayer times for today & tomorrow, calculation method and per-prayer minute adjustment. */
class PrayerActivity : BaseActivity() {
    private val values = HashMap<Prayer, TextView>()
    private val tomorrowValues = HashMap<Prayer, TextView>()
    private val adjust = HashMap<Prayer, TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.prayer_times)

        val left = findViewById<LinearLayout>(R.id.panel_left)
        left.addSection(getString(R.string.prayer_today))
        for (p in Prayer.entries) values[p] = left.addValueRow(Prayers.name(this, p), "", big = p != Prayer.SUNRISE)
        left.addSection(getString(R.string.prayer_tomorrow))
        for (p in Prayers.FIVE) tomorrowValues[p] = left.addValueRow(Prayers.name(this, p), "")
        left.addNote(getString(R.string.prayer_location_note, Prefs.fmt(Prefs3.lastLat(this), 4), Prefs.fmt(Prefs3.lastLng(this), 4)), size = 13f)

        val right = findViewById<LinearLayout>(R.id.panel_right)
        val sv = android.widget.ScrollView(this)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sv.addView(box); right.addView(sv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        box.addSection(getString(R.string.prayer_method))
        val methods = Method.entries
        val names = listOf(R.string.pm_oman, R.string.pm_mwl, R.string.pm_umm, R.string.pm_egypt, R.string.pm_karachi, R.string.pm_dubai).map { getString(it) }
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@PrayerActivity, android.R.layout.simple_spinner_dropdown_item, names)
            setBackgroundResource(R.drawable.bg_input)
            setSelection(methods.indexOfFirst { it.name == Prefs3.prayerMethod(this@PrayerActivity) }.coerceAtLeast(0))
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                    Prefs3.setPrayerMethod(this@PrayerActivity, methods[pos].name); render()
                }
                override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
            }
        }
        box.addView(spinner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 56.dp(this)))
        box.addSection(getString(R.string.prayer_adjust))
        box.addNote(getString(R.string.prayer_adjust_note), size = 13f)
        for (p in Prayers.FIVE) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
            box.addView(row)
            row.addView(TextView(this).apply { text = Prayers.name(context, p); textSize = 17f; setTextColor(getColor(R.color.mz_text)) },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val minus = row.addButton("−", outline = true) { change(p, -1) }
            val value = TextView(this).apply { textSize = 18f; setTextColor(getColor(R.color.mz_text)); gravity = android.view.Gravity.CENTER }
            row.addView(value, LinearLayout.LayoutParams(70.dp(this), LinearLayout.LayoutParams.WRAP_CONTENT))
            val plus = row.addButton("+", outline = true) { change(p, +1) }
            listOf(minus, plus).forEach { it.layoutParams = LinearLayout.LayoutParams(64.dp(this), LinearLayout.LayoutParams.WRAP_CONTENT) }
            adjust[p] = value
        }
        render()
    }

    private fun change(p: Prayer, d: Int) {
        Prefs3.setPrayerAdjust(this, p.name, (Prefs3.prayerAdjust(this, p.name) + d).coerceIn(-30, 30)); render()
    }

    private fun render() {
        val now = Calendar.getInstance()
        val t = Prayers.forDay(this, now)
        val next = Prayers.next(this, now).prayer
        for ((p, v) in values) {
            v.text = Prayers.clock(t[p])
            v.setTextColor(getColor(if (p == next) R.color.mz_pink else R.color.mz_text))
        }
        val tm = Prayers.forDay(this, (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) })
        for ((p, v) in tomorrowValues) v.text = Prayers.clock(tm[p])
        for ((p, v) in adjust) v.text = Prefs3.prayerAdjust(this, p.name).let { if (it > 0) "+$it" else "$it" }
    }
}
