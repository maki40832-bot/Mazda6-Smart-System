package com.naseem.mazda6smart.ui

import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView
import com.naseem.mazda6smart.R

data class Tile(val title: String, val icon: Drawable?, val iconRes: Int, val tint: Boolean, val action: () -> Unit)

class TileAdapter(private val items: List<Tile>) : BaseAdapter() {
    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val v = convertView ?: LayoutInflater.from(parent.context).inflate(R.layout.item_tile, parent, false)
        val t = items[position]
        val img = v.findViewById<ImageView>(R.id.tile_icon)
        if (t.icon != null) img.setImageDrawable(t.icon) else img.setImageResource(t.iconRes)
        if (t.tint) img.setColorFilter(parent.context.getColor(R.color.mz_red_bright)) else img.clearColorFilter()
        v.findViewById<TextView>(R.id.tile_text).text = t.title
        return v
    }
}

/** All car functions in one place. */
class CarMenuActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_grid)
        setupHeader(R.string.dock_car)
        fun t(title: Int, icon: Int, cls: Class<*>) = Tile(getString(title), null, icon, true) { startActivity(Intent(this, cls)) }
        val tiles = listOf(
            t(R.string.menu_engine, R.drawable.ic_engine, EngineActivity::class.java),
            t(R.string.menu_diagnostics, R.drawable.ic_diagnostics, DiagnosticsActivity::class.java),
            t(R.string.menu_battery, R.drawable.ic_battery, BatteryActivity::class.java),
            t(R.string.menu_trips, R.drawable.ic_trips, TripsActivity::class.java),
            t(R.string.menu_fuel, R.drawable.ic_fuel, FuelActivity::class.java),
            t(R.string.menu_hud, R.drawable.ic_hud, HudActivity::class.java),
            t(R.string.menu_performance, R.drawable.ic_timer, PerformanceActivity::class.java),
            t(R.string.menu_comfort, R.drawable.ic_comfort, ComfortActivity::class.java),
            t(R.string.menu_maintenance, R.drawable.ic_maintenance, MaintenanceActivity::class.java),
            t(R.string.menu_notes, R.drawable.ic_notes, NotesActivity::class.java),
            t(R.string.menu_encyclopedia, R.drawable.ic_encyclopedia, EncyclopediaActivity::class.java),
            t(R.string.menu_settings, R.drawable.ic_settings, SettingsActivity::class.java),
        )
        val grid = findViewById<GridView>(R.id.grid)
        grid.adapter = TileAdapter(tiles)
        grid.setOnItemClickListener { _, _, pos, _ -> tiles[pos].action() }
    }
}

/** App drawer: every launchable app installed on the head unit. */
class AppsActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_grid)
        setupHeader(R.string.dock_apps)
        val grid = findViewById<GridView>(R.id.grid)
        grid.columnWidth = 120.dp(this)
        val pm = packageManager
        val apps: List<ResolveInfo> = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
        val tiles = apps.map { ri ->
            Tile(ri.loadLabel(pm).toString(), ri.loadIcon(pm), 0, false) {
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(ri.activityInfo.packageName, ri.activityInfo.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        grid.adapter = TileAdapter(tiles)
        grid.setOnItemClickListener { _, _, pos, _ -> tiles[pos].action() }
    }
}
