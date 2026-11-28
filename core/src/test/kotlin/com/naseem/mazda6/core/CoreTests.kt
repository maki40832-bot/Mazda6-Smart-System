package com.naseem.mazda6.core

import com.naseem.mazda6.core.alerts.AlertEngine
import com.naseem.mazda6.core.alerts.AlertType
import com.naseem.mazda6.core.alerts.VehicleReadings
import com.naseem.mazda6.core.battery.BatteryAnalyzer
import com.naseem.mazda6.core.battery.BatteryState
import com.naseem.mazda6.core.dtc.DtcDictionary
import com.naseem.mazda6.core.maintenance.DueLevel
import com.naseem.mazda6.core.maintenance.MaintenancePlanner
import com.naseem.mazda6.core.maintenance.MaintenanceType
import com.naseem.mazda6.core.maintenance.ServiceRecord
import com.naseem.mazda6.core.obd.ElmSession
import com.naseem.mazda6.core.obd.ElmTransport
import com.naseem.mazda6.core.obd.ObdParser
import com.naseem.mazda6.core.obd.Pid
import com.naseem.mazda6.core.safety.CommandPolicy
import com.naseem.mazda6.core.safety.ComfortBackend
import com.naseem.mazda6.core.safety.ComfortFunction
import com.naseem.mazda6.core.safety.ComfortGate
import com.naseem.mazda6.core.safety.ComfortResult
import com.naseem.mazda6.core.safety.SafeComfortController
import com.naseem.mazda6.core.safety.SafetyViolation
import com.naseem.mazda6.core.trip.TripRecorder
import com.naseem.mazda6.core.trip.TripSample
import com.naseem.mazda6.core.vin.VinDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Replays ELM327 responses captured in the standard format; records every command sent. */
class FakeTransport(private val replies: Map<String, String>) : ElmTransport {
    val sent = mutableListOf<String>()
    override fun exchange(command: String): String { sent += command; return replies[command] ?: "NO DATA" }
    override fun close() {}
}

class SafetyTests {
    @Test fun allowsReadOnly() {
        listOf("010C", "0105", "03", "07", "0A", "0902", "ATRV", "ATZ", "ATSP0", "AT@1", "01 0C").forEach {
            assertTrue(it, CommandPolicy.isAllowed(it))
        }
    }

    @Test fun blocksWritesAndControl() {
        listOf(
            "04",          // clear DTCs
            "08", "0801",  // on-board control
            "2F", "2F0101", "31", "3101FF00", "27", "2E", "10", "1003", "11", "14", "3B", "34", "36",
            "ATSH7E0", "ATCRA7E8", "ATMA", "ATPP0CSV", "ATWM", "ATBD", "AT SH 7E0", "0101 04",
        ).forEach { assertFalse(it, CommandPolicy.isAllowed(it)) }
    }

    @Test(expected = SafetyViolation::class)
    fun sessionRefusesBlockedCommand() {
        ElmSession(FakeTransport(emptyMap())).query("04")
    }

    @Test fun blockedCommandNeverReachesTransport() {
        val t = FakeTransport(emptyMap())
        try { ElmSession(t).query("2F0101") } catch (_e: SafetyViolation) {}
        assertTrue(t.sent.isEmpty())
    }

    @Test fun comfortFunctionsContainNoSafetySystems() {
        val names = ComfortFunction.entries.map { it.name }
        listOf("BRAKE", "VEHICLE_SPEED", "THROTTLE", "LOCK", "DOOR", "STEER", "AIRBAG", "IMMOBIL").forEach { bad ->
            assertTrue(names.none { it.contains(bad) })
        }
    }
}

class ComfortTests {
    private class Backend(
        override val documentation: String?, val compatible: Boolean, val testOk: Boolean,
    ) : ComfortBackend {
        val writes = mutableListOf<Pair<ComfortFunction, Int>>()
        override val id = "test"
        override fun supportedFunctions() = setOf(ComfortFunction.FAN_SPEED)
        override fun isVehicleCompatible(vin: String?) = compatible
        override fun selfTest() = testOk
        override fun readState() = mapOf(ComfortFunction.FAN_SPEED to 2)
        override fun apply(function: ComfortFunction, value: Int) { writes += function to value }
    }

    @Test fun noBackendMeansDisabled() {
        val c = SafeComfortController(null, { null }, { true })
        assertEquals(ComfortGate.NO_BACKEND, c.gate())
        assertTrue(c.set(ComfortFunction.FAN_SPEED, 1) is ComfortResult.Rejected)
    }

    @Test fun undocumentedBackendNeverWrites() {
        val b = Backend(null, true, true)
        val c = SafeComfortController(b, { "JM1GH0000000000000" }, { true })
        c.runSelfTest()
        assertEquals(ComfortGate.UNDOCUMENTED, c.gate())
        c.set(ComfortFunction.FAN_SPEED, 1)
        assertTrue(b.writes.isEmpty())
    }

    @Test fun requiresSelfTestAndOptIn() {
        var optIn = false
        var now = 0L
        val b = Backend("doc v1", true, true)
        val c = SafeComfortController(b, { "VIN" }, { optIn }, { now })
        assertEquals(ComfortGate.SELF_TEST_REQUIRED, c.gate())
        assertTrue(c.runSelfTest())
        assertEquals(ComfortGate.USER_DISABLED, c.gate())
        optIn = true
        now = 10_000
        assertEquals(ComfortResult.Ok, c.set(ComfortFunction.FAN_SPEED, 3))
        now = 10_100
        assertTrue(c.set(ComfortFunction.FAN_SPEED, 4) is ComfortResult.Rejected) // rate limit
        now = 20_000
        assertTrue(c.set(ComfortFunction.FAN_SPEED, 99) is ComfortResult.Rejected) // range
        assertTrue(c.set(ComfortFunction.AC_POWER, 1) is ComfortResult.Rejected) // unsupported
        assertEquals(listOf(ComfortFunction.FAN_SPEED to 3), b.writes)
    }

    @Test fun failedSelfTestBlocks() {
        val c = SafeComfortController(Backend("doc", true, false), { "VIN" }, { true })
        assertFalse(c.runSelfTest())
        assertEquals(ComfortGate.SELF_TEST_REQUIRED, c.gate())
    }
}

class ParserTests {
    @Test fun pids() {
        assertEquals(1726.0, ObdParser.decode(Pid.RPM, "41 0C 1A F8")!!, 0.01)
        assertEquals(60.0, ObdParser.decode(Pid.SPEED, "410D3C")!!, 0.01)
        assertEquals(90.0, ObdParser.decode(Pid.COOLANT_TEMP, "410582")!!, 0.01)
        assertEquals(14.3, ObdParser.decode(Pid.MODULE_VOLTAGE, "4142 37 DC")!!, 0.01)
        assertEquals(5.12, ObdParser.decode(Pid.MAF, "4110 02 00")!!, 0.001)
        assertEquals(-25.0, ObdParser.decode(Pid.SHORT_FUEL_TRIM_B1, "410660")!!, 0.01)
        assertNull(ObdParser.decode(Pid.RPM, "NO DATA"))
        assertNull(ObdParser.decode(Pid.RPM, "UNABLE TO CONNECT"))
        assertNull(ObdParser.decode(Pid.RPM, "SEARCHING...\rUNABLE TO CONNECT"))
    }

    @Test fun supportedBitmap() {
        // BE 3E B8 13: a typical bitmap
        val s = ObdParser.supportedPids("4100BE3EB813", 0)
        assertTrue(1 in s); assertTrue(0x0C in s); assertTrue(0x0D in s); assertTrue(0x20 in s)
        assertFalse(0x02 in s)
    }

    @Test fun monitorStatus() {
        val m = ObdParser.monitorStatus("4101 82 07 E5 00")!!
        assertTrue(m.milOn); assertEquals(2, m.dtcCount)
        assertFalse(ObdParser.monitorStatus("41010007E500")!!.milOn)
    }

    @Test fun dtcs() {
        assertEquals(listOf("P0133", "P0420"), ObdParser.dtcs("43 01 33 04 20 00 00"))
        assertEquals(listOf("P0133", "P0171"), ObdParser.dtcs("43020133 0171"))
        assertEquals(emptyList<String>(), ObdParser.dtcs("4300"))
        assertEquals(listOf("P0133", "P0171", "C0300", "U0100"), ObdParser.dtcs("00A\r0:43040133017\r1:14300C10000\r"))
        assertEquals(listOf("P0301"), ObdParser.dtcs("47010301", "47"))
        assertEquals(emptyList<String>(), ObdParser.dtcs("NO DATA"))
    }

    @Test fun vinCan() {
        // "JM1GH12F591234567" as ISO-TP multi-frame
        val vinHex = "JM1GH12F591234567".map { "%02X".format(it.code) }.joinToString("")
        val payload = "490201$vinHex"
        val f0 = payload.substring(0, 12); val f1 = payload.substring(12, 26); val f2 = payload.substring(26)
        val resp = "014\r0:$f0\r1:$f1\r2:$f2\r"
        assertEquals("JM1GH12F591234567", ObdParser.vin(resp))
    }

    @Test fun voltage() = assertEquals(12.6, ObdParser.adapterVoltage("12.6V")!!, 0.001)
}

class SessionTests {
    @Test fun discoverAndReadOnlySupported() {
        val t = FakeTransport(mapOf(
            "0100" to "4100 08180000", // supports 05, 0C, 0D only (no 0x20 → stop)
            "010C" to "410C0FA0",
            "0105" to "41055A",
            "010D" to "410D00",
        ))
        val s = ElmSession(t)
        s.discoverSupported()
        assertEquals(setOf(0x05, 0x0C, 0x0D), s.supported)
        val values = s.readAll(listOf(Pid.RPM, Pid.COOLANT_TEMP, Pid.SPEED, Pid.MAF))
        assertEquals(1000.0, values[Pid.RPM]!!, 0.1)
        assertEquals(50.0, values[Pid.COOLANT_TEMP]!!, 0.1)
        assertFalse(Pid.MAF in values)
        assertFalse("0110" in t.sent) // unsupported PID never requested
    }
}

class AnalyzerTests {
    @Test fun battery() {
        assertEquals(BatteryState.CHARGING_OK, BatteryAnalyzer.analyze(14.2, 800.0).state)
        assertEquals(BatteryState.UNDERCHARGING, BatteryAnalyzer.analyze(12.8, 800.0).state)
        assertEquals(BatteryState.OVERCHARGING, BatteryAnalyzer.analyze(15.3, 800.0).state)
        assertEquals(BatteryState.FULL, BatteryAnalyzer.analyze(12.7, 0.0).state)
        assertEquals(BatteryState.DISCHARGED, BatteryAnalyzer.analyze(11.6, null).state)
        assertEquals(BatteryState.UNKNOWN, BatteryAnalyzer.analyze(null, null).state)
        assertEquals(50, BatteryAnalyzer.stateOfCharge(12.24))
    }

    @Test fun trip() {
        val r = TripRecorder(endAfterMs = 60_000)
        var t = 0L
        // 10 minutes at 60 km/h, 1 s samples, MAF 5 g/s
        repeat(601) { r.feed(TripSample(t, 60.0, 2000.0, 5.0)); t += 1000 }
        // engine off for 70 s
        var done: com.naseem.mazda6.core.trip.TripSummary? = null
        repeat(71) { r.feed(TripSample(t, 0.0, 0.0, null))?.let { done = it }; t += 1000 }
        assertNotNull(done)
        assertEquals(10.0, done!!.distanceKm, 0.05)
        assertEquals(600_000L, done!!.durationMs)
        assertEquals(60.0, done!!.avgSpeedKmh, 0.5)
        // 5 g/s * 600 s / 14.7 / 740 ≈ 0.276 L
        assertEquals(0.276, done!!.fuelLiters!!, 0.01)
        assertFalse(r.active)
    }

    @Test fun maintenance() {
        val day = 86_400_000L
        val now = 400 * day
        val rec = ServiceRecord(MaintenanceType.ENGINE_OIL, 100_000, now - 30 * day)
        assertEquals(DueLevel.OK, MaintenancePlanner.status(MaintenanceType.ENGINE_OIL, rec, 102_000, now).level)
        assertEquals(DueLevel.DUE_SOON, MaintenancePlanner.status(MaintenanceType.ENGINE_OIL, rec, 104_700, now).level)
        assertEquals(DueLevel.OVERDUE, MaintenancePlanner.status(MaintenanceType.ENGINE_OIL, rec, 105_100, now).level)
        assertEquals(DueLevel.NEVER_RECORDED, MaintenancePlanner.status(MaintenanceType.COOLANT, null, 1, now).level)
        val plan = MaintenancePlanner.plan(listOf(rec), 105_100, now)
        assertEquals(MaintenanceType.ENGINE_OIL, plan.first().type)
    }

    @Test fun alertsDebounce() {
        val e = AlertEngine(confirmSamples = 3)
        val hot = VehicleReadings(rpm = 800.0, coolantC = 112.0, voltage = 14.1)
        assertTrue(e.update(hot).isEmpty())
        assertTrue(e.update(hot).isEmpty())
        assertEquals(AlertType.COOLANT_CRITICAL, e.update(hot).single().type)
        assertTrue(e.update(hot).isEmpty()) // fires once
        e.update(VehicleReadings(rpm = 800.0, coolantC = 90.0, voltage = 14.1))
        assertTrue(e.activeAlerts.isEmpty())
        assertEquals(AlertType.NEW_FAULT_CODE, e.update(VehicleReadings(dtcs = listOf("P0420"))).single().type)
        assertTrue(e.update(VehicleReadings(dtcs = listOf("P0420"))).none { it.type == AlertType.NEW_FAULT_CODE })
    }

    @Test fun dtcDictionary() {
        assertTrue(DtcDictionary.describe("P0420").en.contains("Catalyst"))
        assertTrue(DtcDictionary.describe("P1234").en.contains("manufacturer"))
        assertTrue(DtcDictionary.describe("P0399").en.contains("ignition"))
    }

    @Test fun vin() {
        val v = VinDecoder.decode("1YVHP80C695M12345", 2026)!!
        assertEquals("Mazda", v.manufacturer)
        assertEquals(2009, v.modelYear)
        assertNotNull(v.checkDigitValid)
        assertTrue(VinDecoder.checkDigitValid("1M8GDM9AXKP042788")) // textbook example
        assertNull(VinDecoder.decode("BAD", 2026))
        assertEquals(2009, VinDecoder.decode("JM1GH12F591234567", 2026)!!.modelYear)
    }
}
