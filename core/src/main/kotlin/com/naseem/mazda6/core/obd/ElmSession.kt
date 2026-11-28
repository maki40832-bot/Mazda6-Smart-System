package com.naseem.mazda6.core.obd

import com.naseem.mazda6.core.safety.CommandPolicy
import java.io.IOException

/** Byte stream to an ELM327-compatible adapter (Bluetooth SPP, Wi-Fi, USB…). */
interface ElmTransport {
    /** Sends one command terminated by CR and returns everything up to the '>' prompt. */
    @Throws(IOException::class)
    fun exchange(command: String): String

    fun close()
}

/**
 * High-level, read-only OBD-II session over an [ElmTransport].
 * Every request goes through [CommandPolicy] first — there is no code path that bypasses it.
 */
class ElmSession(private val transport: ElmTransport) {

    var supported: Set<Int> = emptySet()
        private set
    var protocol: String? = null
        private set
    var adapterVersion: String? = null
        private set

    @Throws(IOException::class)
    fun query(command: String): String {
        CommandPolicy.requireAllowed(command)
        return transport.exchange(CommandPolicy.normalize(command))
    }

    @Throws(IOException::class)
    fun initialize() {
        adapterVersion = query("ATZ").lines().lastOrNull { it.isNotBlank() }?.trim()
        for (c in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATAT1", "ATSP0")) query(c)
        discoverSupported()
        protocol = query("ATDPN").trim().takeIf { it.isNotEmpty() && !ObdParser.isError(it) }
    }

    /** Asks the ECU which PIDs it supports (0100, 0120, 0140, 0160). Only those are polled → no fake values. */
    @Throws(IOException::class)
    fun discoverSupported(): Set<Int> {
        val all = mutableSetOf<Int>()
        var base = 0x00
        while (base <= 0x60) {
            val set = ObdParser.supportedPids(query("01%02X".format(java.util.Locale.ROOT, base)), base)
            all += set
            if ((base + 0x20) !in set) break
            base += 0x20
        }
        supported = all
        return all
    }

    fun isSupported(pid: Pid) = supported.isEmpty() || pid.number in supported

    @Throws(IOException::class)
    fun read(pid: Pid): Double? = if (isSupported(pid)) ObdParser.decode(pid, query(pid.request)) else null

    @Throws(IOException::class)
    fun readAll(pids: Collection<Pid>): Map<Pid, Double> {
        val out = LinkedHashMap<Pid, Double>()
        for (p in pids) read(p)?.let { out[p] = it }
        return out
    }

    @Throws(IOException::class)
    fun monitorStatus(): ObdParser.MonitorStatus? = ObdParser.monitorStatus(query("0101"))

    @Throws(IOException::class) fun storedDtcs() = ObdParser.dtcs(query("03"), "43")
    @Throws(IOException::class) fun pendingDtcs() = ObdParser.dtcs(query("07"), "47")
    @Throws(IOException::class) fun permanentDtcs() = ObdParser.dtcs(query("0A"), "4A")
    @Throws(IOException::class) fun vin(): String? = ObdParser.vin(query("0902"))
    @Throws(IOException::class) fun adapterVoltage(): Double? = ObdParser.adapterVoltage(query("ATRV"))

    fun close() = transport.close()
}
