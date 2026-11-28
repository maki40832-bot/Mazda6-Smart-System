package com.naseem.mazda6.core.maintenance

import java.util.concurrent.TimeUnit

/**
 * Service items with default intervals for a 2009 Mazda 6 2.5L under hot-climate / "severe" use.
 * Defaults are conservative starting points — the user can edit them; always confirm with the owner's manual.
 */
enum class MaintenanceType(val defaultKm: Int, val defaultMonths: Int) {
    ENGINE_OIL(5_000, 6),
    OIL_FILTER(5_000, 6),
    AIR_FILTER(20_000, 24),
    CABIN_FILTER(20_000, 12),
    SPARK_PLUGS(100_000, 96),
    COOLANT(100_000, 60),
    BRAKE_INSPECTION(10_000, 6),
    TIRE_ROTATION(10_000, 6),
    TRANSMISSION_FLUID(60_000, 48),
    BATTERY_CHECK(10_000, 6),
}

data class ServiceRecord(
    val type: MaintenanceType,
    val odometerKm: Int,
    val dateMs: Long,
    val cost: Double? = null,
    val note: String = "",
)

enum class DueLevel { OK, DUE_SOON, OVERDUE, NEVER_RECORDED }

data class DueStatus(
    val type: MaintenanceType,
    val level: DueLevel,
    val remainingKm: Int?,
    val remainingDays: Int?,
)

object MaintenancePlanner {
    const val SOON_KM = 500
    const val SOON_DAYS = 14

    fun status(
        type: MaintenanceType,
        last: ServiceRecord?,
        currentOdometerKm: Int?,
        nowMs: Long,
        intervalKm: Int = type.defaultKm,
        intervalMonths: Int = type.defaultMonths,
    ): DueStatus {
        if (last == null) return DueStatus(type, DueLevel.NEVER_RECORDED, null, null)
        val remKm = currentOdometerKm?.let { last.odometerKm + intervalKm - it }
        val dueMs = last.dateMs + TimeUnit.DAYS.toMillis(intervalMonths * 30L)
        val remDays = TimeUnit.MILLISECONDS.toDays(dueMs - nowMs).toInt()
        val level = when {
            (remKm != null && remKm <= 0) || remDays <= 0 -> DueLevel.OVERDUE
            (remKm != null && remKm <= SOON_KM) || remDays <= SOON_DAYS -> DueLevel.DUE_SOON
            else -> DueLevel.OK
        }
        return DueStatus(type, level, remKm, remDays)
    }

    fun plan(records: List<ServiceRecord>, odometerKm: Int?, nowMs: Long, intervals: Map<MaintenanceType, Pair<Int, Int>> = emptyMap()) =
        MaintenanceType.entries.map { t ->
            val last = records.filter { it.type == t }.maxByOrNull { it.dateMs }
            val (km, months) = intervals[t] ?: (t.defaultKm to t.defaultMonths)
            status(t, last, odometerKm, nowMs, km, months)
        }.sortedBy {
            when (it.level) {
                DueLevel.OVERDUE -> 0
                DueLevel.DUE_SOON -> 1
                DueLevel.NEVER_RECORDED -> 2
                DueLevel.OK -> 3
            }
        }
}
