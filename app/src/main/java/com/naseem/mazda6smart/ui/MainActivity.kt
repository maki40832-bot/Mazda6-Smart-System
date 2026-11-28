package com.naseem.mazda6smart.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.naseem.mazda6.core.fuel.FuelCalculator
import com.naseem.mazda6.core.maintenance.DueLevel
import com.naseem.mazda6.core.maintenance.MaintenancePlanner
import com.naseem.mazda6.core.obd.Pid
import com.naseem.mazda6smart.App
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.data.Db
import com.naseem.mazda6smart.info.Note
import com.naseem.mazda6smart.info.NotesHub
import com.naseem.mazda6smart.info.Prayers
import com.naseem.mazda6smart.info.WeatherRepo
import com.naseem.mazda6smart.media.MediaHelper
import com.naseem.mazda6smart.radio.Favorites
import com.naseem.mazda6smart.radio.RadioHub
import com.naseem.mazda6smart.radio.RadioService
import com.naseem.mazda6smart.radio.RadioStatus
import com.naseem.mazda6smart.radio.Station
import com.naseem.mazda6smart.util.Photos
import com.naseem.mazda6smart.util.Prefs
import com.naseem.mazda6smart.util.Prefs3
import com.naseem.mazda6smart.vehicle.Connection
import com.naseem.mazda6smart.vehicle.VehicleHub
import com.naseem.mazda6smart.vehicle.VehicleService
import com.naseem.mazda6smart.vehicle.VehicleState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Home screen: clock, trip summary, speedometer over the red Mazda 6, prayer times, media bar and dock. */
class MainActivity : BaseActivity(), NotesHub.Listener, RadioHub.Listener {
    override val usesBackdrop = false

    override val observesVehicle = true

    private lateinit var speedView: SpeedArcView
    private lateinit var obdChip: TextView
    private lateinit var weather: TextView
    private lateinit var date: TextView
    private lateinit var tripTitle: TextView
    private lateinit var tripKm: TextView
    private lateinit var tripTime: TextView
    private lateinit var extraLabel: TextView
    private lateinit var extraValue: TextView
    private lateinit var ticker: TextView
    private lateinit var mediaTitle: TextView
    private lateinit var mediaSub: TextView
    private lateinit var mediaProgress: ProgressBar
    private lateinit var playBtn: ImageView
    private lateinit var mediaIcon: ImageView
    private lateinit var srcLibrary: TextView
    private lateinit var srcRadio: TextView
    private lateinit var media: MediaHelper

    private val handler = Handler(Looper.getMainLooper())
    private var latestNote: Note? = null
    private var maintenanceDue = 0
    private var tickCount = 0L
    private val tick = object : Runnable {
        override fun run() {
            tickCount++
            if (tickCount % 20 == 1L) { updatePrayers(); updateDate() }
            refreshMedia()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        media = MediaHelper(this)

        findViewById<ClockTextView>(R.id.clock).big = true
        speedView = findViewById(R.id.speed_view)
        speedView.unitText = getString(R.string.unit_kmh)
        obdChip = findViewById(R.id.txt_obd_status)
        weather = findViewById(R.id.txt_weather)
        date = findViewById(R.id.txt_date)
        tripTitle = findViewById(R.id.txt_trip_title)
        tripKm = findViewById(R.id.txt_trip_km)
        tripTime = findViewById(R.id.txt_trip_time)
        extraLabel = findViewById(R.id.txt_extra_label)
        extraValue = findViewById(R.id.txt_extra_value)
        ticker = findViewById(R.id.txt_ticker)
        mediaTitle = findViewById(R.id.media_title)
        mediaSub = findViewById(R.id.media_sub)
        mediaProgress = findViewById(R.id.media_progress)
        playBtn = findViewById(R.id.media_play)
        mediaIcon = findViewById(R.id.media_icon)
        srcLibrary = findViewById(R.id.src_library)
        srcRadio = findViewById(R.id.src_radio)

        // top bar
        click(R.id.top_settings) { open(SettingsActivity::class.java) }
        click(R.id.top_wifi) { system(Settings.ACTION_WIFI_SETTINGS) }
        click(R.id.top_bt) { system(Settings.ACTION_BLUETOOTH_SETTINGS) }
        click(R.id.top_gps) { open(HudActivity::class.java) }
        click(R.id.top_map) { Launch.maps(this) }
        click(R.id.btn_lang) {
            val next = if (Prefs.language(this) == "ar") "en" else "ar"
            Prefs.setLanguage(this, next); App.applyLanguage(next)
        }
        obdChip.setOnClickListener { onObdChip() }
        click(R.id.card_trip) { open(TripsActivity::class.java) }
        click(R.id.card_prayer) { open(PrayerActivity::class.java) }
        ticker.setOnClickListener { open(if (VehicleHub.state.alerts.isNotEmpty()) DiagnosticsActivity::class.java else NotesActivity::class.java) }

        // media bar
        srcLibrary.setOnClickListener { Prefs3.setMediaSource(this, "library"); refreshMedia() }
        srcRadio.setOnClickListener { Prefs3.setMediaSource(this, "radio"); refreshMedia() }
        click(R.id.media_prev) { if (isRadio()) RadioService.prev(this) else media.previous() }
        click(R.id.media_next) { if (isRadio()) RadioService.next(this) else media.next() }
        playBtn.setOnClickListener {
            if (isRadio()) {
                if (RadioHub.station == null && Favorites.last(this) == null) open(RadioActivity::class.java) else RadioService.toggle(this)
            } else media.playPause()
            handler.postDelayed({ refreshMedia() }, 400)
        }
        click(R.id.media_info) { open(if (isRadio()) RadioActivity::class.java else MediaActivity::class.java) }
        mediaIcon.setOnClickListener { open(if (isRadio()) RadioActivity::class.java else MediaActivity::class.java) }

        // dock
        click(R.id.dock_maps) { Launch.maps(this) }
        click(R.id.dock_phone) { Launch.phone(this) }
        click(R.id.dock_apps) { open(AppsActivity::class.java) }
        click(R.id.dock_car) { open(CarMenuActivity::class.java) }
        click(R.id.dock_music) { open(MediaActivity::class.java) }
        click(R.id.dock_radio) { open(RadioActivity::class.java) }

        askLocationThenStart()
    }

    private fun click(id: Int, action: () -> Unit) = findViewById<View>(id).setOnClickListener { action() }
    private fun open(cls: Class<*>) = startActivity(Intent(this, cls))
    private fun system(action: String) = try { startActivity(Intent(action)) } catch (e: ActivityNotFoundException) { }
    private fun isRadio() = Prefs3.mediaSource(this) == "radio"

    private fun askLocationThenStart() {
        val need = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
        if (need) ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 51)
        else VehicleService.start(this)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 51) VehicleService.start(this)
    }

    private fun onObdChip() {
        val s = VehicleHub.state
        when {
            s.connection == Connection.CONNECTED -> open(DiagnosticsActivity::class.java)
            Prefs.adapterAddress(this) == null -> open(SettingsActivity::class.java)
            s.connection == Connection.DISCONNECTED -> VehicleService.connect(this, null)
            else -> open(SettingsActivity::class.java)
        }
    }

    override fun onStart() {
        super.onStart()
        NotesHub.observe(this, this)
        RadioHub.observe(this)
        handler.post(tick)
    }

    override fun onStop() {
        NotesHub.remove(this)
        RadioHub.remove(this)
        handler.removeCallbacks(tick)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        findViewById<ImageView>(R.id.img_bg).setImageBitmap(Photos.load(this, Prefs3.background(this), Photos.USER_BG, 1280))
        val hero = Photos.load(this, Prefs3.heroPhoto(this), Photos.USER_HERO, 900)
        findViewById<ImageView>(R.id.img_hero).apply {
            if (hero != null) setImageBitmap(hero) else setImageResource(R.drawable.car_mazda6)
        }
        val db = Db.get(this)
        maintenanceDue = MaintenancePlanner.plan(db.services().map { it.record }, MaintenanceScreen.currentOdometer(this),
            System.currentTimeMillis(), MaintenanceScreen.intervals(this)).count { it.level == DueLevel.OVERDUE || it.level == DueLevel.DUE_SOON }
        WeatherRepo.refresh(this) { updateWeather() }
        updatePrayers(); updateDate()
        onVehicle(VehicleHub.state)
    }

    private fun updateDate() {
        val loc = if (isArabic) Locale.forLanguageTag("ar-u-nu-latn") else Locale.ENGLISH
        date.text = SimpleDateFormat("EEEE، d MMMM yyyy".let { if (isArabic) it else "EEEE, d MMMM yyyy" }, loc).format(Date())
    }

    private fun updateWeather() {
        val w = WeatherRepo.current
        val ambient = VehicleHub.state[Pid.AMBIENT_TEMP]
        weather.text = when {
            w != null -> "${WeatherRepo.symbol(w)}  ${Prefs.formatTemp(this, w.tempC).replace(" °C", "°").replace(" °F", "°F")}"
            ambient != null -> "🌡  " + Prefs.formatTemp(this, ambient)
            else -> getString(R.string.no_value)
        }
    }

    private fun updatePrayers() {
        val now = Calendar.getInstance()
        val today = Prayers.forDay(this, now)
        val next = Prayers.next(this, now)
        findViewById<TextView>(R.id.txt_prayer_place).setText(if (Prefs3.hasFix(this)) R.string.prayer_here else R.string.prayer_muscat)
        findViewById<TextView>(R.id.txt_prayer_next).text = Prayers.name(this, next.prayer)
        findViewById<TextView>(R.id.txt_prayer_time).text = Prayers.clock(next.atMinutes)
        findViewById<TextView>(R.id.txt_prayer_left).text = fmt(R.string.prayer_left, next.minutesLeft / 60, next.minutesLeft % 60)
        val rows = listOf(R.id.prow_0, R.id.prow_1, R.id.prow_2, R.id.prow_3, R.id.prow_4)
        val names = listOf(R.id.pname_0, R.id.pname_1, R.id.pname_2, R.id.pname_3, R.id.pname_4)
        val times = listOf(R.id.ptime_0, R.id.ptime_1, R.id.ptime_2, R.id.ptime_3, R.id.ptime_4)
        Prayers.FIVE.forEachIndexed { i, p ->
            findViewById<TextView>(names[i]).text = Prayers.name(this, p)
            findViewById<TextView>(times[i]).text = Prayers.clock(today[p])
            findViewById<View>(rows[i]).setBackgroundResource(if (p == next.prayer) R.drawable.bg_highlight_row else 0)
        }
    }

    override fun onVehicle(state: VehicleState) {
        speedView.sourceText = state.speedSource ?: getString(R.string.no_speed_source)
        speedView.setValues(state.speed, state[Pid.RPM])

        obdChip.text = getString(when (state.connection) {
            Connection.CONNECTED -> R.string.obd_short_on
            Connection.CONNECTING, Connection.RECONNECTING -> R.string.obd_short_wait
            Connection.DISCONNECTED -> R.string.obd_short_off
        })
        obdChip.setTextColor(getColor(if (state.connection == Connection.CONNECTED) R.color.mz_ok else R.color.mz_text_dim))
        findViewById<ImageView>(R.id.top_gps).setColorFilter(getColor(if (state.gpsFix) R.color.mz_ok else R.color.mz_text))

        val trip = state.activeTrip
        if (trip != null) {
            tripTitle.setText(R.string.trip_current_short)
            tripKm.text = getString(R.string.km_value, Prefs.fmt(trip.distanceKm))
            tripTime.text = fmt(R.string.min_value, trip.durationMs / 60_000)
        } else {
            val start = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }
            val (km, ms) = Db.get(this).drivenSince(start.timeInMillis)
            tripTitle.setText(R.string.trip_today)
            tripKm.text = getString(R.string.km_value, Prefs.fmt(km))
            tripTime.text = fmt(R.string.min_value, ms / 60_000)
        }
        val coolant = state[Pid.COOLANT_TEMP]
        val maf = state[Pid.MAF]
        when {
            maf != null && (state.speed ?: 0.0) >= 5 -> {
                extraLabel.setText(R.string.economy_now)
                extraValue.text = FuelCalculator.litersPer100(maf, state.speed!!)?.let { getString(R.string.l100_value, Prefs.fmt(it)) } ?: getString(R.string.no_value)
            }
            coolant != null -> { extraLabel.setText(R.string.pid_coolant); extraValue.text = Prefs.formatTemp(this, coolant) }
            else -> {
                extraLabel.setText(R.string.gps_label)
                extraValue.text = if (state.gpsFix) fmt(R.string.gps_sats, state.gpsSatellites ?: 0) else getString(R.string.gps_searching)
            }
        }
        updateTicker(state)
        if (WeatherRepo.current == null) updateWeather()
    }

    private fun updateTicker(state: VehicleState) {
        val parts = state.alerts.map { "⚠ " + AlertText.title(this, it.type) + (if (it.detail.isNotEmpty()) " (${it.detail})" else "") }.toMutableList()
        if (maintenanceDue > 0) parts += "🔧 " + fmt(R.string.alert_maintenance_count, maintenanceDue)
        latestNote?.takeIf { System.currentTimeMillis() - it.time < 30 * 60_000 }?.let {
            parts += "🔔 ${it.app}: " + listOf(it.title, it.text).filter { s -> s.isNotBlank() }.joinToString(" — ")
        }
        ticker.visibility = if (parts.isEmpty()) View.GONE else View.VISIBLE
        ticker.text = parts.joinToString("     •     ")
    }

    override fun onNotes(notes: List<Note>) {
        latestNote = notes.firstOrNull()
        updateTicker(VehicleHub.state)
    }

    override fun onRadio(station: Station?, status: com.naseem.mazda6smart.radio.RadioStatus) { refreshMedia() }

    private fun refreshMedia() {
        val radio = isRadio()
        srcRadio.setBackgroundResource(if (radio) R.drawable.bg_toggle_on else 0)
        srcLibrary.setBackgroundResource(if (!radio) R.drawable.bg_toggle_on else 0)
        if (radio) {
            val st = RadioHub.station ?: Favorites.last(this)
            mediaTitle.text = st?.name ?: getString(R.string.radio_choose)
            mediaSub.text = when (RadioHub.status) {
                RadioStatus.BUFFERING -> getString(R.string.radio_buffering)
                RadioStatus.ERROR -> getString(R.string.radio_error)
                else -> getString(R.string.radio_internet) + (st?.country?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
            }
            mediaProgress.visibility = if (RadioHub.status == RadioStatus.BUFFERING) View.VISIBLE else View.INVISIBLE
            playBtn.setImageResource(if (RadioHub.status == RadioStatus.PLAYING || RadioHub.status == RadioStatus.BUFFERING) R.drawable.ic_pause else R.drawable.ic_play)
            mediaIcon.setImageResource(R.drawable.ic_radio)
        } else {
            val np = media.nowPlaying()
            mediaTitle.text = np?.title ?: getString(R.string.media_nothing)
            mediaSub.text = listOfNotNull(np?.artist, np?.appPackage?.let { Launch.appName(this, it) }).joinToString(" · ")
                .ifEmpty { if (media.hasSessionAccess()) "" else getString(R.string.media_allow_access) }
            mediaProgress.visibility = View.INVISIBLE
            playBtn.setImageResource(if (np?.playing == true) R.drawable.ic_pause else R.drawable.ic_play)
            mediaIcon.setImageResource(R.drawable.ic_library)
        }
    }

    @Suppress("unused")
    private fun adjustVolume(up: Boolean) = (getSystemService(AUDIO_SERVICE) as AudioManager)
        .adjustStreamVolume(AudioManager.STREAM_MUSIC, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
}

/** Opens other apps (maps, phone, app info). */
object Launch {
    fun maps(a: android.app.Activity) {
        val google = a.packageManager.getLaunchIntentForPackage("com.google.android.apps.maps")
        val i = google ?: Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))
        try { a.startActivity(i) } catch (e: ActivityNotFoundException) { Toast.makeText(a, R.string.no_app, Toast.LENGTH_SHORT).show() }
    }

    fun phone(a: android.app.Activity) {
        try { a.startActivity(Intent(Intent.ACTION_DIAL)) } catch (e: ActivityNotFoundException) {
            try { a.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } catch (e2: ActivityNotFoundException) {
                Toast.makeText(a, R.string.no_app, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun appName(ctx: android.content.Context, pkg: String): String = try {
        ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) { pkg }

    @Suppress("unused") val sdk = Build.VERSION.SDK_INT
}
