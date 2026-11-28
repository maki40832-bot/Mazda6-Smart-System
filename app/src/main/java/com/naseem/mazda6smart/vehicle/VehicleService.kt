package com.naseem.mazda6smart.vehicle

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.naseem.mazda6.core.alerts.Alert
import com.naseem.mazda6.core.alerts.AlertEngine
import com.naseem.mazda6.core.alerts.Severity
import com.naseem.mazda6.core.alerts.VehicleReadings
import com.naseem.mazda6.core.battery.BatteryAnalyzer
import com.naseem.mazda6.core.obd.ElmSession
import com.naseem.mazda6.core.obd.Pid
import com.naseem.mazda6.core.perf.PerformanceTimer
import com.naseem.mazda6.core.trip.TripRecorder
import com.naseem.mazda6.core.trip.TripSample
import com.naseem.mazda6.core.trip.TripSummary
import com.naseem.mazda6smart.App
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.data.Db
import com.naseem.mazda6smart.ui.AlertText
import com.naseem.mazda6smart.ui.MainActivity
import com.naseem.mazda6smart.util.Prefs
import com.naseem.mazda6smart.util.Prefs3

/**
 * Foreground service: head-unit GPS (always) + optional OBD-II connection (read-only).
 * Records trips (OBD when connected, GPS otherwise), logs battery voltage, raises alerts, times 0–100.
 */
class VehicleService : Service(), LocationListener {

    @Volatile private var obdRunning = false
    private var worker: Thread? = null
    @Volatile private var session: ElmSession? = null
    private val alerts = AlertEngine()
    private val obdTrips = TripRecorder()
    private val gpsTrips = TripRecorder(endAfterMs = 5 * 60_000L)
    private val perf = PerformanceTimer()
    private var gpsStarted = false
    private var gnssCallback: Any? = null
    @Volatile private var requestDtcRead = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground(getString(if (obdRunning) R.string.obd_connected else R.string.service_running))
        startGps()
        when (intent?.action) {
            ACTION_DISCONNECT -> { stopObd(); return START_STICKY }
            ACTION_READ_DTCS -> { requestDtcRead = true; return START_STICKY }
            ACTION_RESET_PERF -> { perf.reset(); publishPerf(); return START_STICKY }
            ACTION_CONNECT -> {
                val address = intent.getStringExtra(EXTRA_ADDRESS) ?: Prefs.adapterAddress(this)
                if (address != null) startObd(address)
            }
        }
        return START_STICKY
    }

    private fun startInForeground(text: String) {
        var type = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            if (hasLocation()) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        }
        ServiceCompat.startForeground(this, NOTIF_SERVICE, buildNotification(text), type)
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, App.CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_cars)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openAppIntent())
            .build()

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)?.notify(NOTIF_SERVICE, buildNotification(text))
    }

    // ------------------------------------------------------------------ GPS
    private fun hasLocation() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun startGps() {
        if (gpsStarted || !hasLocation()) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        try {
            if (lm.allProviders.contains(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
                gpsStarted = true
            }
            if (lm.allProviders.contains(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 60_000L, 50f, this, Looper.getMainLooper())
            }
            val cb = object : GnssStatus.Callback() {
                override fun onSatelliteStatusChanged(status: GnssStatus) {
                    var used = 0
                    for (i in 0 until status.satelliteCount) if (status.usedInFix(i)) used++
                    VehicleHub.update { it.copy(gpsSatellites = used) }
                }
            }
            lm.registerGnssStatusCallback(cb)
            gnssCallback = cb
            (lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER))
                ?.let { Prefs3.setLastPosition(this, it.latitude, it.longitude) }
        } catch (e: Exception) { }
    }

    override fun onLocationChanged(loc: Location) {
        Prefs3.setLastPosition(this, loc.latitude, loc.longitude)
        if (loc.provider != LocationManager.GPS_PROVIDER) return
        val now = System.currentTimeMillis()
        val speed = if (loc.hasSpeed()) loc.speed * 3.6 else null
        // GPS trips only while OBD isn't recording (avoids double counting)
        var gpsTrip: TripSummary? = null
        if (!obdRunning || VehicleHub.state.connection != Connection.CONNECTED) {
            val moving = (speed ?: 0.0) >= 3.0
            saveTrip(gpsTrips.feed(TripSample(now, speed, null, null, engineOn = moving)), "gps")
            gpsTrip = gpsTrips.current(now)
        }
        if (VehicleHub.state.live[Pid.SPEED] == null) feedPerf(now, speed)
        VehicleHub.update {
            it.copy(gpsFix = true, gpsSpeed = speed, gpsBearing = if (loc.hasBearing()) loc.bearing else it.gpsBearing,
                gpsAltitude = if (loc.hasAltitude()) loc.altitude else null, gpsAccuracy = loc.accuracy, gpsTrip = gpsTrip)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) { if (provider == LocationManager.GPS_PROVIDER) VehicleHub.update { it.copy(gpsFix = false, gpsSpeed = null) } }

    // ------------------------------------------------------------------ 0-100
    private fun feedPerf(now: Long, speed: Double?) {
        val r = perf.feed(now, speed)
        if (r != null) {
            val best = Prefs3.best0to100(this)
            if (best == 0L || r.zeroTo100Ms < best) Prefs3.setBest0to100(this, r.zeroTo100Ms)
            VehicleHub.update { it.copy(perfLast0to100 = r.zeroTo100Ms, perfLast0to60 = r.zeroTo60Ms) }
        }
        publishPerf()
    }

    private fun publishPerf() = VehicleHub.update { it.copy(perfPhase = perf.phase.name, perfStart = perf.startMs) }

    // ------------------------------------------------------------------ OBD
    private fun startObd(address: String) {
        Prefs.setAdapterAddress(this, address)
        if (obdRunning) return
        obdRunning = true
        worker = Thread({ runLoop(address) }, "vehicle-obd").apply { isDaemon = true; start() }
    }

    @SuppressLint("MissingPermission")
    private fun runLoop(address: String) {
        var backoffMs = 3_000L
        var firstAttempt = true
        while (obdRunning) {
            VehicleHub.update { it.copy(connection = if (firstAttempt) Connection.CONNECTING else Connection.RECONNECTING, error = null) }
            try {
                if (!hasBluetoothPermission()) throw IllegalStateException(getString(R.string.diag_permission))
                val adapter = (getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
                    ?: throw IllegalStateException(getString(R.string.diag_bt_unsupported))
                if (!adapter.isEnabled) throw IllegalStateException(getString(R.string.diag_bt_off))
                adapter.cancelDiscovery()
                val device = adapter.getRemoteDevice(address)
                val transport = BluetoothElmTransport.connect(device)
                val s = ElmSession(transport)
                session = s
                s.initialize()
                val vin = runCatching { s.vin() }.getOrNull()
                if (vin != null) Prefs.setVin(this, vin)
                VehicleHub.update {
                    it.copy(connection = Connection.CONNECTED, deviceName = device.name, supported = s.supported,
                        protocol = s.protocol, adapterVersion = s.adapterVersion, vin = vin ?: Prefs.vin(this), error = null)
                }
                saveTrip(gpsTrips.finish(), "gps") // OBD takes over trip recording
                updateNotification(getString(R.string.obd_connected))
                backoffMs = 3_000L
                firstAttempt = false
                pollLoop(s)
            } catch (e: Exception) {
                VehicleHub.update { it.copy(error = e.message ?: e.javaClass.simpleName) }
            } finally {
                session?.close(); session = null
                saveTrip(obdTrips.finish(), "obd")
                VehicleHub.update { it.copy(live = emptyMap(), adapterVoltage = null, battery = null, currentTrip = null) }
            }
            if (!obdRunning) break
            firstAttempt = false
            VehicleHub.update { it.copy(connection = Connection.RECONNECTING) }
            updateNotification(getString(R.string.obd_reconnecting))
            sleep(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(60_000L)
        }
        VehicleHub.update { it.copy(connection = Connection.DISCONNECTED) }
        updateNotification(getString(R.string.service_running))
    }

    private fun pollLoop(s: ElmSession) {
        var cycle = 0L
        var slow = mapOf<Pid, Double>()
        var lastBatteryLog = 0L
        val fast = Pid.FAST.filter { s.isSupported(it) }
        val slowList = Pid.SLOW.filter { s.isSupported(it) }
        while (obdRunning) {
            val now = System.currentTimeMillis()
            val values = HashMap<Pid, Double>(s.readAll(fast))
            if (cycle % 5 == 0L) slow = s.readAll(slowList)
            values.putAll(slow)
            val adapterV = if (cycle % 3 == 0L) runCatching { s.adapterVoltage() }.getOrNull() else VehicleHub.state.adapterVoltage
            val monitor = if (cycle % 30 == 0L) runCatching { s.monitorStatus() }.getOrNull() else null

            var stored: List<String>? = null
            var pending: List<String>? = null
            var permanent: List<String>? = null
            if (requestDtcRead || cycle % 300 == 0L) {
                requestDtcRead = false
                stored = s.storedDtcs(); pending = s.pendingDtcs()
                permanent = runCatching { s.permanentDtcs() }.getOrDefault(emptyList())
                Db.get(this).logDtcs(stored, "stored"); Db.get(this).logDtcs(pending, "pending")
            }

            val rpm = values[Pid.RPM]
            val voltage = values[Pid.MODULE_VOLTAGE] ?: adapterV
            val battery = BatteryAnalyzer.analyze(voltage, rpm)
            if (voltage != null && now - lastBatteryLog > 30_000) {
                Db.get(this).logBattery(voltage, battery.engineRunning); lastBatteryLog = now
            }

            saveTrip(obdTrips.feed(TripSample(now, values[Pid.SPEED], rpm, values[Pid.MAF])), "obd")
            values[Pid.SPEED]?.let { feedPerf(now, it) }

            val prev = VehicleHub.state
            val newAlerts = alerts.update(VehicleReadings(
                rpm = rpm, coolantC = values[Pid.COOLANT_TEMP], voltage = voltage,
                fuelPercent = values[Pid.FUEL_LEVEL], milOn = monitor?.milOn ?: prev.milOn,
                dtcs = stored ?: prev.storedDtcs.orEmpty(),
            ))
            newAlerts.forEach { notifyAlert(it) }

            VehicleHub.update {
                it.copy(
                    live = values, adapterVoltage = adapterV, battery = battery,
                    milOn = monitor?.milOn ?: it.milOn, dtcCount = monitor?.dtcCount ?: it.dtcCount,
                    storedDtcs = stored ?: it.storedDtcs, pendingDtcs = pending ?: it.pendingDtcs,
                    permanentDtcs = permanent ?: it.permanentDtcs,
                    dtcReadTime = if (stored != null) now else it.dtcReadTime,
                    currentTrip = obdTrips.current(now), alerts = alerts.activeAlerts, lastUpdate = now,
                )
            }
            cycle++
            sleep(if (rpm != null && rpm > 0) 250 else 1_500)
        }
    }

    private fun saveTrip(t: TripSummary?, source: String) {
        if (t != null && t.distanceKm >= 0.1) Db.get(this).addTrip(t, source)
    }

    private fun notifyAlert(a: Alert) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val n = NotificationCompat.Builder(this, App.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_diagnostics)
            .setContentTitle(AlertText.title(this, a.type))
            .setContentText(a.detail)
            .setPriority(if (a.type.severity == Severity.CRITICAL) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        getSystemService(NotificationManager::class.java)?.notify(1000 + a.type.ordinal, n)
    }

    private fun hasBluetoothPermission() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun sleep(ms: Long) {
        try { Thread.sleep(ms) } catch (e: InterruptedException) { }
    }

    private fun stopObd() {
        obdRunning = false
        session?.close()
        worker?.interrupt()
        VehicleHub.update { it.copy(connection = Connection.DISCONNECTED) }
    }

    override fun onDestroy() {
        stopObd()
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        try {
            lm?.removeUpdates(this)
            (gnssCallback as? GnssStatus.Callback)?.let { lm?.unregisterGnssStatusCallback(it) }
        } catch (e: Exception) { }
        saveTrip(gpsTrips.finish(), "gps")
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.naseem.mazda6smart.START"
        const val ACTION_CONNECT = "com.naseem.mazda6smart.CONNECT"
        const val ACTION_DISCONNECT = "com.naseem.mazda6smart.DISCONNECT"
        const val ACTION_READ_DTCS = "com.naseem.mazda6smart.READ_DTCS"
        const val ACTION_RESET_PERF = "com.naseem.mazda6smart.RESET_PERF"
        const val EXTRA_ADDRESS = "address"
        private const val NOTIF_SERVICE = 7

        private fun send(ctx: Context, action: String, address: String? = null) {
            val i = Intent(ctx, VehicleService::class.java).setAction(action)
            if (address != null) i.putExtra(EXTRA_ADDRESS, address)
            try { ContextCompat.startForegroundService(ctx, i) } catch (e: Exception) { }
        }

        /** Starts GPS monitoring (and OBD auto-connect when enabled). Safe to call repeatedly. */
        fun start(ctx: Context) {
            if (Prefs.autoConnect(ctx) && Prefs.adapterAddress(ctx) != null && VehicleHub.state.connection == Connection.DISCONNECTED) {
                send(ctx, ACTION_CONNECT)
            } else send(ctx, ACTION_START)
        }

        fun connect(ctx: Context, address: String?) = send(ctx, ACTION_CONNECT, address)
        fun disconnect(ctx: Context) = send(ctx, ACTION_DISCONNECT)
        fun readDtcs(ctx: Context) = send(ctx, ACTION_READ_DTCS)
        fun resetPerf(ctx: Context) = send(ctx, ACTION_RESET_PERF)
    }
}
