package com.naseem.mazda6.core.safety

/**
 * Systems this project must NEVER control — enforced in code, not just documented.
 * Any command or comfort request that maps to one of these is rejected.
 */
enum class ForbiddenSystem {
    BRAKES, VEHICLE_SPEED, THROTTLE, DOOR_LOCKS, STEERING, AIRBAGS, IMMOBILIZER, ECU_PROGRAMMING, FIRMWARE
}

/** The only functions a comfort backend may ever expose. Nothing safety-related exists here by design. */
enum class ComfortFunction(val min: Int, val max: Int) {
    AC_POWER(0, 1),
    FAN_SPEED(0, 7),
    TEMPERATURE_SETPOINT(16, 30),
    RECIRCULATION(0, 1),
    REAR_DEFROST(0, 1),
}

class SafetyViolation(message: String) : SecurityException(message)

/**
 * Whitelist of ELM327 / OBD-II requests. Everything is READ-ONLY:
 *  - AT commands that only configure the adapter's serial link or read its own voltage/version.
 *  - OBD Mode 01 (live data), 03 (stored DTC), 07 (pending DTC), 0A (permanent DTC), 09 (vehicle info / VIN).
 *
 * Blocked on purpose: Mode 04 (clear DTC), 08 (on-board control), all UDS services (10, 11, 14, 27, 2E, 2F, 31, 34–37, 3B…),
 * ATSH/ATCRA/ATMA and every other command that could address modules directly or flood the bus.
 */
object CommandPolicy {
    private val ALLOWED = listOf(
        Regex("^ATZ$"), Regex("^ATE[01]$"), Regex("^ATL[01]$"), Regex("^ATS[01]$"), Regex("^ATH[01]$"),
        Regex("^ATSP0$"), Regex("^ATRV$"), Regex("^ATDPN?$"), Regex("^ATI$"), Regex("^AT@1$"),
        Regex("^ATAT[0-2]$"), Regex("^ATST[0-9A-F]{2}$"),
        Regex("^01[0-9A-F]{2}$"),
        Regex("^0[37A]$"),
        Regex("^09[0-9A-F]{2}$"),
    )

    fun normalize(cmd: String): String = cmd.replace(" ", "").trim().uppercase()

    fun isAllowed(cmd: String): Boolean {
        val c = normalize(cmd)
        return ALLOWED.any { it.matches(c) }
    }

    /** Throws [SafetyViolation] for anything not on the read-only whitelist. */
    fun requireAllowed(cmd: String) {
        if (!isAllowed(cmd)) throw SafetyViolation("Blocked by read-only policy: ${normalize(cmd)}")
    }
}
