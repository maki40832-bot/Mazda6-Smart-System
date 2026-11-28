package com.naseem.mazda6.core.fuel

data class Refuel(
    val timeMs: Long,
    val odometerKm: Int,
    val liters: Double,
    /** Total paid (OMR); optional. */
    val cost: Double?,
    /** Tank filled to the top — needed for the full-to-full consumption method. */
    val fullTank: Boolean,
)

data class FuelStats(
    /** Average L/100km using the full-to-full method (null until two full fills exist). */
    val avgLitersPer100: Double?,
    val lastLitersPer100: Double?,
    val totalLiters: Double,
    val totalCost: Double,
    val costPerKm: Double?,
    val pricePerLiter: Double?,
)

object FuelCalculator {

    fun stats(refuels: List<Refuel>): FuelStats {
        val list = refuels.sortedBy { it.odometerKm }
        val totalL = list.sumOf { it.liters }
        val totalCost = list.mapNotNull { it.cost }.sum()
        // full-to-full: fuel added after a full fill up to (and including) the next full fill
        var kmSum = 0.0; var lSum = 0.0; var last: Double? = null
        var prevFull: Refuel? = null; var pending = 0.0
        for (r in list) {
            if (prevFull != null) pending += r.liters
            if (r.fullTank) {
                if (prevFull != null) {
                    val km = (r.odometerKm - prevFull.odometerKm).toDouble()
                    if (km > 0) { kmSum += km; lSum += pending; last = pending * 100 / km }
                }
                prevFull = r; pending = 0.0
            }
        }
        val span = if (list.size >= 2) (list.last().odometerKm - list.first().odometerKm).toDouble() else 0.0
        val costed = list.filter { it.cost != null && it.liters > 0 }
        return FuelStats(
            avgLitersPer100 = if (kmSum > 0) lSum * 100 / kmSum else null,
            lastLitersPer100 = last,
            totalLiters = totalL,
            totalCost = totalCost,
            costPerKm = if (span > 0 && totalCost > 0) (totalCost - (list.last().cost ?: 0.0)) / span else null,
            pricePerLiter = if (costed.isNotEmpty()) costed.sumOf { it.cost!! } / costed.sumOf { it.liters } else null,
        )
    }

    /** Instant fuel flow from MAF (gasoline, stoichiometric). */
    fun litersPerHour(mafGs: Double): Double = mafGs / 14.7 / 740.0 * 3600.0

    /** Instant L/100km; null when nearly stopped (show L/h instead). */
    fun litersPer100(mafGs: Double, speedKmh: Double): Double? =
        if (speedKmh < 5) null else litersPerHour(mafGs) / speedKmh * 100.0
}
