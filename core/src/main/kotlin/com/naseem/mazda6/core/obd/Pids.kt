package com.naseem.mazda6.core.obd

/** Standard SAE J1979 Mode 01 PIDs used by the app. Values are decoded exactly per the standard. */
enum class Pid(
    val code: String,
    val unit: String,
    val bytes: Int,
    private val decoder: (IntArray) -> Double,
) {
    ENGINE_LOAD("04", "%", 1, { it[0] * 100.0 / 255 }),
    COOLANT_TEMP("05", "°C", 1, { it[0] - 40.0 }),
    SHORT_FUEL_TRIM_B1("06", "%", 1, { (it[0] - 128) * 100.0 / 128 }),
    LONG_FUEL_TRIM_B1("07", "%", 1, { (it[0] - 128) * 100.0 / 128 }),
    INTAKE_PRESSURE("0B", "kPa", 1, { it[0].toDouble() }),
    RPM("0C", "rpm", 2, { (it[0] * 256 + it[1]) / 4.0 }),
    SPEED("0D", "km/h", 1, { it[0].toDouble() }),
    TIMING_ADVANCE("0E", "°", 1, { it[0] / 2.0 - 64 }),
    INTAKE_AIR_TEMP("0F", "°C", 1, { it[0] - 40.0 }),
    MAF("10", "g/s", 2, { (it[0] * 256 + it[1]) / 100.0 }),
    THROTTLE_POSITION("11", "%", 1, { it[0] * 100.0 / 255 }),
    O2_B1S1("14", "V", 2, { it[0] / 200.0 }),
    O2_B1S2("15", "V", 2, { it[0] / 200.0 }),
    RUN_TIME("1F", "s", 2, { (it[0] * 256 + it[1]).toDouble() }),
    FUEL_LEVEL("2F", "%", 1, { it[0] * 100.0 / 255 }),
    BAROMETRIC("33", "kPa", 1, { it[0].toDouble() }),
    CATALYST_TEMP_B1S1("3C", "°C", 2, { (it[0] * 256 + it[1]) / 10.0 - 40 }),
    MODULE_VOLTAGE("42", "V", 2, { (it[0] * 256 + it[1]) / 1000.0 }),
    AMBIENT_TEMP("46", "°C", 1, { it[0] - 40.0 });

    val request: String get() = "01$code"
    val number: Int get() = code.toInt(16)

    fun decode(data: IntArray): Double? = if (data.size >= bytes) decoder(data) else null

    companion object {
        fun byCode(code: String): Pid? = entries.firstOrNull { it.code.equals(code, ignoreCase = true) }

        /** PIDs polled every cycle (fast) vs. occasionally (slow). */
        val FAST = listOf(RPM, SPEED, ENGINE_LOAD, THROTTLE_POSITION, MAF)
        val SLOW = entries.filterNot { it in FAST }
    }
}
