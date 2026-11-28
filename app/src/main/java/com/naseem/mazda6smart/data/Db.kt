package com.naseem.mazda6smart.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.naseem.mazda6.core.maintenance.MaintenanceType
import com.naseem.mazda6.core.maintenance.ServiceRecord
import com.naseem.mazda6.core.trip.TripSummary

data class TripRow(
    val id: Long,
    val summary: TripSummary,
    /** "obd" = recorded automatically from real OBD data, "manual" = entered by the user. */
    val source: String,
    val note: String,
)

data class ServiceRow(val id: Long, val record: ServiceRecord)

data class DtcRow(val time: Long, val code: String, val kind: String)

data class BatteryPoint(val time: Long, val voltage: Double, val running: Boolean)

/** Plain SQLite (no annotation processing) — light on a 4 GB / Android 8.1 head unit. */
class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "mazda6.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE trips(id INTEGER PRIMARY KEY AUTOINCREMENT, start INTEGER, end_ INTEGER, km REAL, max_speed REAL, idle_ms INTEGER, fuel_l REAL, source TEXT, note TEXT)")
        db.execSQL("CREATE TABLE service(id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT, odo INTEGER, date INTEGER, cost REAL, note TEXT)")
        db.execSQL("CREATE TABLE dtc_log(id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER, code TEXT, kind TEXT)")
        db.execSQL("CREATE TABLE battery_log(time INTEGER, voltage REAL, running INTEGER)")
        db.execSQL("CREATE INDEX idx_trips_start ON trips(start)")
        db.execSQL("CREATE INDEX idx_battery_time ON battery_log(time)")
        createV2(db)
    }

    private fun createV2(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS refuel(id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER, odo INTEGER, liters REAL, cost REAL, full INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createV2(db)
    }

    // ---- fuel log ----
    fun addRefuel(r: com.naseem.mazda6.core.fuel.Refuel): Long = writableDatabase.insert("refuel", null, ContentValues().apply {
        put("time", r.timeMs); put("odo", r.odometerKm); put("liters", r.liters)
        if (r.cost != null) put("cost", r.cost) else putNull("cost"); put("full", if (r.fullTank) 1 else 0)
    })

    fun refuels(): List<Pair<Long, com.naseem.mazda6.core.fuel.Refuel>> {
        val out = ArrayList<Pair<Long, com.naseem.mazda6.core.fuel.Refuel>>()
        readableDatabase.rawQuery("SELECT id,time,odo,liters,cost,full FROM refuel ORDER BY odo DESC", null).use { c ->
            while (c.moveToNext()) out += c.getLong(0) to com.naseem.mazda6.core.fuel.Refuel(
                c.getLong(1), c.getInt(2), c.getDouble(3), if (c.isNull(4)) null else c.getDouble(4), c.getInt(5) == 1)
        }
        return out
    }

    fun deleteRefuel(id: Long) = writableDatabase.delete("refuel", "id=?", arrayOf(id.toString()))

    /** Distance and driving time since [sinceMs] (all sources). */
    fun drivenSince(sinceMs: Long): Pair<Double, Long> =
        readableDatabase.rawQuery("SELECT COALESCE(SUM(km),0), COALESCE(SUM(end_-start),0) FROM trips WHERE start>=?", arrayOf(sinceMs.toString())).use { c ->
            c.moveToFirst(); c.getDouble(0) to c.getLong(1)
        }

    // ---- trips ----
    fun addTrip(t: TripSummary, source: String, note: String = ""): Long = writableDatabase.insert("trips", null, ContentValues().apply {
        put("start", t.startMs); put("end_", t.endMs); put("km", t.distanceKm); put("max_speed", t.maxSpeedKmh)
        put("idle_ms", t.idleMs); if (t.fuelLiters != null) put("fuel_l", t.fuelLiters) else putNull("fuel_l")
        put("source", source); put("note", note)
    })

    fun trips(limit: Int = 200): List<TripRow> {
        val out = ArrayList<TripRow>()
        readableDatabase.rawQuery("SELECT id,start,end_,km,max_speed,idle_ms,fuel_l,source,note FROM trips ORDER BY start DESC LIMIT $limit", null).use { c ->
            while (c.moveToNext()) {
                out += TripRow(
                    c.getLong(0),
                    TripSummary(c.getLong(1), c.getLong(2), c.getDouble(3), c.getDouble(4), c.getLong(5), if (c.isNull(6)) null else c.getDouble(6)),
                    c.getString(7) ?: "obd", c.getString(8) ?: "",
                )
            }
        }
        return out
    }

    fun deleteTrip(id: Long) = writableDatabase.delete("trips", "id=?", arrayOf(id.toString()))

    fun kmSince(timeMs: Long): Double =
        readableDatabase.rawQuery("SELECT COALESCE(SUM(km),0) FROM trips WHERE start>=? AND source IN ('obd','gps')", arrayOf(timeMs.toString())).use { c ->
            if (c.moveToFirst()) c.getDouble(0) else 0.0
        }

    data class TripTotals(val count: Int, val km: Double, val durationMs: Long, val fuel: Double)

    fun totals(): TripTotals =
        readableDatabase.rawQuery("SELECT COUNT(*), COALESCE(SUM(km),0), COALESCE(SUM(end_-start),0), COALESCE(SUM(fuel_l),0) FROM trips", null).use { c ->
            c.moveToFirst(); TripTotals(c.getInt(0), c.getDouble(1), c.getLong(2), c.getDouble(3))
        }

    // ---- service / maintenance ----
    fun addService(r: ServiceRecord): Long = writableDatabase.insert("service", null, ContentValues().apply {
        put("type", r.type.name); put("odo", r.odometerKm); put("date", r.dateMs)
        if (r.cost != null) put("cost", r.cost) else putNull("cost"); put("note", r.note)
    })

    fun services(): List<ServiceRow> {
        val out = ArrayList<ServiceRow>()
        readableDatabase.rawQuery("SELECT id,type,odo,date,cost,note FROM service ORDER BY date DESC", null).use { c ->
            while (c.moveToNext()) {
                val type = runCatching { MaintenanceType.valueOf(c.getString(1)) }.getOrNull()
                if (type != null) out += ServiceRow(c.getLong(0), ServiceRecord(type, c.getInt(2), c.getLong(3), if (c.isNull(4)) null else c.getDouble(4), c.getString(5) ?: ""))
            }
        }
        return out
    }

    fun deleteService(id: Long) = writableDatabase.delete("service", "id=?", arrayOf(id.toString()))

    // ---- fault codes history ----
    fun logDtcs(codes: List<String>, kind: String) {
        if (codes.isEmpty()) return
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            for (code in codes) {
                // one entry per code per day
                val exists = db.rawQuery("SELECT 1 FROM dtc_log WHERE code=? AND kind=? AND time>?",
                    arrayOf(code, kind, (now - 86_400_000L).toString())).use { it.moveToFirst() }
                if (!exists) db.insert("dtc_log", null, ContentValues().apply { put("time", now); put("code", code); put("kind", kind) })
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun dtcHistory(limit: Int = 100): List<DtcRow> {
        val out = ArrayList<DtcRow>()
        readableDatabase.rawQuery("SELECT time,code,kind FROM dtc_log ORDER BY time DESC LIMIT $limit", null).use { c ->
            while (c.moveToNext()) out += DtcRow(c.getLong(0), c.getString(1), c.getString(2))
        }
        return out
    }

    // ---- battery history (ring buffer of ~3000 points) ----
    fun logBattery(voltage: Double, running: Boolean) {
        val db = writableDatabase
        db.insert("battery_log", null, ContentValues().apply {
            put("time", System.currentTimeMillis()); put("voltage", voltage); put("running", if (running) 1 else 0)
        })
        db.execSQL("DELETE FROM battery_log WHERE time < (SELECT time FROM battery_log ORDER BY time DESC LIMIT 1 OFFSET 3000)")
    }

    fun batteryHistory(sinceMs: Long): List<BatteryPoint> {
        val out = ArrayList<BatteryPoint>()
        readableDatabase.rawQuery("SELECT time,voltage,running FROM battery_log WHERE time>=? ORDER BY time", arrayOf(sinceMs.toString())).use { c ->
            while (c.moveToNext()) out += BatteryPoint(c.getLong(0), c.getDouble(1), c.getInt(2) == 1)
        }
        return out
    }

    companion object {
        @Volatile private var instance: Db? = null
        fun get(ctx: Context): Db = instance ?: synchronized(this) {
            instance ?: Db(ctx.applicationContext).also { instance = it }
        }
    }
}
