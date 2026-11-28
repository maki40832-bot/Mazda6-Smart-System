package com.naseem.mazda6.core.safety

/**
 * A pluggable source for climate / comfort functions (e.g. a documented CAN-bus decoder protocol).
 * The project ships WITHOUT any backend that can write: control stays disabled until a backend
 * with published documentation is added, verified on this exact vehicle and passes its self-test.
 */
interface ComfortBackend {
    val id: String
    /** Reference to the published protocol documentation. null = undocumented → control is never enabled. */
    val documentation: String?
    fun supportedFunctions(): Set<ComfortFunction>
    /** True only if the backend's documentation explicitly covers this vehicle (VIN / model / year). */
    fun isVehicleCompatible(vin: String?): Boolean
    /** Read-only self-test: must only READ the current state and verify it is plausible. */
    fun selfTest(): Boolean
    fun readState(): Map<ComfortFunction, Int>
    fun apply(function: ComfortFunction, value: Int)
}

enum class ComfortGate { NO_BACKEND, UNDOCUMENTED, VEHICLE_NOT_VERIFIED, SELF_TEST_REQUIRED, USER_DISABLED, READY }

sealed class ComfortResult {
    object Ok : ComfortResult()
    data class Rejected(val reason: String) : ComfortResult()
}

/**
 * Every comfort write passes through here. Control is allowed only when ALL of these hold:
 * documented backend · vehicle verified · self-test passed this session · user opted in · function & value whitelisted.
 */
class SafeComfortController(
    private val backend: ComfortBackend?,
    private val vin: () -> String?,
    private val userEnabled: () -> Boolean,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private var selfTestPassed = false
    private var lastWriteMs = 0L

    fun gate(): ComfortGate = when {
        backend == null -> ComfortGate.NO_BACKEND
        backend.documentation.isNullOrBlank() -> ComfortGate.UNDOCUMENTED
        !backend.isVehicleCompatible(vin()) -> ComfortGate.VEHICLE_NOT_VERIFIED
        !selfTestPassed -> ComfortGate.SELF_TEST_REQUIRED
        !userEnabled() -> ComfortGate.USER_DISABLED
        else -> ComfortGate.READY
    }

    fun runSelfTest(): Boolean {
        val b = backend ?: return false
        if (b.documentation.isNullOrBlank() || !b.isVehicleCompatible(vin())) return false
        selfTestPassed = try { b.selfTest() } catch (e: Exception) { false }
        return selfTestPassed
    }

    fun readState(): Map<ComfortFunction, Int> = try { backend?.readState().orEmpty() } catch (e: Exception) { emptyMap() }

    fun set(function: ComfortFunction, value: Int): ComfortResult {
        val g = gate()
        if (g != ComfortGate.READY) return ComfortResult.Rejected(g.name)
        val b = backend!!
        if (function !in b.supportedFunctions()) return ComfortResult.Rejected("UNSUPPORTED_FUNCTION")
        if (value !in function.min..function.max) return ComfortResult.Rejected("OUT_OF_RANGE")
        val now = clockMs()
        if (now - lastWriteMs < 500) return ComfortResult.Rejected("RATE_LIMIT")
        lastWriteMs = now
        return try {
            b.apply(function, value)
            ComfortResult.Ok
        } catch (e: Exception) {
            ComfortResult.Rejected(e.message ?: "ERROR")
        }
    }
}
