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
import android.os.Build
import android.os.IBinder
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
import com.naseem.mazda6.core.trip.TripRecorder
import com.naseem.mazda6.core.trip.TripSample
import com.naseem.mazda6smart.App
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.data.Db
import com.naseem.mazda6smart.ui.AlertText
import com.naseem.mazda6smart.ui.MainActivity
import com.naseem.mazda6smart.util.Prefs

/**
 * Foreground service that owns the OBD connection, polls REAL data, records trips,
 * logs battery voltage and raises alerts. Read-only: it never sends anything outside CommandPolicy.
 */
class VehicleService : Service() {

    @Volatile private var running = false
    private var worker: Thread? = null
    @Volatile private var session: ElmSession? = null
    private val alerts = AlertEngine()
    private val trips = TripRecorder()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> { stopAll(); return START_NOT_STICKY }
            ACTION_READ_DTCS -> { requestDtcRead = true; return START_STICKY }
        }
        startInForeground(getString(R.string.obd_connecting))
        val address = intent?.getStringExtra(EXTRA_ADDRESS) ?: Prefs.adapterAddress(this)
        if (address == null) { stopAll(); return START_NOT_STICKY }
        Prefs.setAdapterAddress(this, address)
        if (!running) {
            running = true
            worker = Thread({ runLoop(address) }, "vehicle-obd").apply { isDaemon = true; start() }
        }
        return START_STICKY
    }

    private fun startInForeground(text: String) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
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

    @SuppressLint("MissingPermission")
    private fun runLoop(address: String) {
        var backoffMs = 3_000L
        var firstAttempt = true
        while (running) {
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
                updateNotification(getString(R.string.obd_connected))
                backoffMs = 3_000L
                firstAttempt = false
                pollLoop(s)
            } catch (e: Exception) {
                VehicleHub.update { it.copy(error = e.message ?: e.javaClass.simpleName) }
            } finally {
                session?.close(); session = null
                saveTrip(trips.finish())
                VehicleHub.update { it.copy(live = emptyMap(), adapterVoltage = null, battery = null, currentTrip = null) }
            }
            if (!running) break
            // Auto-reconnect (adapter unplugged / ignition cycled)
            firstAttempt = false
            VehicleHub.update { it.copy(connection = Connection.RECONNECTING) }
            updateNotification(getString(R.string.obd_reconnecting))
            sleep(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(60_000L)
        }
        VehicleHub.update { VehicleState(vin = Prefs.vin(this)) }
    }

    @Volatile private var requestDtcRead = true

    private fun pollLoop(s: ElmSession) {
        var cycle = 0L
        var slow = mapOf<Pid, Double>()
        var lastBatteryLog = 0L
        val fast = Pid.FAST.filter { s.isSupported(it) }
        val slowList = Pid.SLOW.filter { s.isSupported(it) }
        while (running) {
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

            saveTrip(trips.feed(TripSample(now, values[Pid.SPEED], rpm, values[Pid.MAF])))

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
                    currentTrip = trips.current(now), alerts = alerts.activeAlerts, lastUpdate = now,
                )
            }
            cycle++
            sleep(if (rpm != null && rpm > 0) 250 else 1_500) // slower polling with engine off
        }
    }

    private fun saveTrip(t: com.naseem.mazda6.core.trip.TripSummary?) {
        if (t != null && t.distanceKm >= 0.1) Db.get(this).addTrip(t, "obd")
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

    private fun stopAll() {
        running = false
        session?.close()
        worker?.interrupt()
        VehicleHub.update { it.copy(connection = Connection.DISCONNECTED) }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        session?.close()
        worker?.interrupt()
        super.onDestroy()
    }

    companion object {
        const val ACTION_DISCONNECT = "com.naseem.mazda6smart.DISCONNECT"
        const val ACTION_READ_DTCS = "com.naseem.mazda6smart.READ_DTCS"
        const val EXTRA_ADDRESS = "address"
        private const val NOTIF_SERVICE = 7

        fun connect(ctx: Context, address: String?) {
            val i = Intent(ctx, VehicleService::class.java)
            if (address != null) i.putExtra(EXTRA_ADDRESS, address)
            ContextCompat.startForegroundService(ctx, i)
        }

        fun disconnect(ctx: Context) {
            if (VehicleHub.state.connection == Connection.DISCONNECTED) return
            ctx.startService(Intent(ctx, VehicleService::class.java).setAction(ACTION_DISCONNECT))
        }

        fun readDtcs(ctx: Context) {
            if (VehicleHub.state.connection != Connection.CONNECTED) return
            ctx.startService(Intent(ctx, VehicleService::class.java).setAction(ACTION_READ_DTCS))
        }
    }
}
