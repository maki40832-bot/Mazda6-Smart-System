package com.naseem.mazda6smart.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.media.MediaHelper

/** Media & audio for whichever player is active (Bluetooth audio, USB, streaming apps). */
class MediaActivity : BaseActivity() {

    private lateinit var media: MediaHelper
    private lateinit var art: ImageView
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var playBtn: ImageView
    private lateinit var volume: SeekBar
    private lateinit var volumeText: TextView
    private lateinit var access: View
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { refresh(); handler.postDelayed(this, 1000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.menu_media)
        media = MediaHelper(this)

        val left = findViewById<LinearLayout>(R.id.panel_left)
        left.gravity = Gravity.CENTER_HORIZONTAL
        art = ImageView(this).apply { setImageResource(R.drawable.ic_music); setColorFilter(getColor(R.color.mz_red_bright)); scaleType = ImageView.ScaleType.FIT_CENTER }
        left.addView(art, LinearLayout.LayoutParams(200.dp(this), 200.dp(this)))
        title = left.addNote(getString(R.string.media_nothing), R.color.mz_text, 22f).apply { gravity = Gravity.CENTER }
        artist = left.addNote("", R.color.mz_text_dim, 16f).apply { gravity = Gravity.CENTER }
        access = left.addButton(getString(R.string.media_allow_access), outline = true) {
            try { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (e: ActivityNotFoundException) { }
        }
        left.addNote(getString(R.string.media_access_note), size = 13f)

        val right = findViewById<LinearLayout>(R.id.panel_right)
        right.addSection(getString(R.string.media_controls))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun control(icon: Int, desc: Int, action: () -> Unit) = ImageView(this).apply {
            setImageResource(icon); setColorFilter(getColor(R.color.mz_text)); contentDescription = getString(desc)
            setBackgroundResource(R.drawable.bg_tile); setPadding(18.dp(context), 18.dp(context), 18.dp(context), 18.dp(context))
            setOnClickListener { action(); handler.postDelayed({ refresh() }, 300) }
        }.also { row.addView(it, LinearLayout.LayoutParams(0, 110.dp(this), 1f).apply { setMargins(6.dp(this@MediaActivity), 0, 6.dp(this@MediaActivity), 0) }) }
        control(R.drawable.ic_prev, R.string.music_prev) { media.previous() }
        playBtn = control(R.drawable.ic_play, R.string.music_play) { media.playPause() }
        control(R.drawable.ic_next, R.string.music_next) { media.next() }
        right.addView(row)

        right.addSection(getString(R.string.media_volume))
        volumeText = right.addNote("", R.color.mz_text, 18f)
        volume = SeekBar(this).apply {
            max = media.volume().second
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) { if (fromUser) { media.setVolume(p); refresh() } }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        }
        right.addView(volume, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 56.dp(this)))
        val volRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        right.addView(volRow)
        val down = volRow.addButton(getString(R.string.music_vol_down), outline = true) { media.adjust(AudioManager.ADJUST_LOWER); refresh() }
        val up = volRow.addButton(getString(R.string.music_vol_up), outline = true) { media.adjust(AudioManager.ADJUST_RAISE); refresh() }
        listOf(down, up).forEach { it.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(4.dp(this@MediaActivity), 0, 4.dp(this@MediaActivity), 0) } }

        right.addButton(getString(R.string.music_open_player)) {
            try {
                startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.music_no_player, Toast.LENGTH_SHORT).show()
            }
        }
        right.addButton(getString(R.string.media_bt_settings), outline = true) {
            try { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } catch (e: ActivityNotFoundException) { }
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    private fun refresh() {
        access.visibility = if (media.hasSessionAccess()) View.GONE else View.VISIBLE
        val np = media.nowPlaying()
        title.text = np?.title ?: getString(R.string.media_nothing)
        artist.text = listOfNotNull(np?.artist, np?.album).joinToString(" · ")
        if (np?.art != null) { art.clearColorFilter(); art.setImageBitmap(np.art) }
        else { art.setImageResource(R.drawable.ic_music); art.setColorFilter(getColor(R.color.mz_red_bright)) }
        playBtn.setImageResource(if (np?.playing == true) R.drawable.ic_pause else R.drawable.ic_play)
        val (v, max) = media.volume()
        volume.max = max
        volume.progress = v
        volumeText.text = getString(R.string.music_volume, v, max)
    }
}
