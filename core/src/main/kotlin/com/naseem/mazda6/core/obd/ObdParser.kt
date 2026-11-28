package com.naseem.mazda6.core.obd

/** Parsers for raw ELM327 text responses (headers off, spaces on or off). */
object ObdParser {

    private val ERRORS = listOf(
        "NO DATA", "UNABLE TO CONNECT", "CAN ERROR", "BUS ERROR", "BUS INIT", "STOPPED", "ERROR", "?", "BUFFER FULL",
    )

    fun isError(resp: String): Boolean {
        val u = resp.uppercase()
        return u.isBlank() || ERRORS.any { u.contains(it) }
    }

    private fun lines(resp: String): List<String> =
        resp.uppercase().replace("SEARCHING...", "").split('\r', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    private fun hexOnly(s: String) = s.replace(Regex("[^0-9A-F]"), "")

    private val FRAME = Regex("^[0-9A-F]:")

    /** Joins ISO-TP multi-frame lines ("0:…", "1:…") or returns plain lines joined. */
    private fun payload(resp: String): String {
        val ls = lines(resp)
        return if (ls.any { FRAME.containsMatchIn(it) }) {
            ls.filter { FRAME.containsMatchIn(it) }.joinToString("") { hexOnly(it.substringAfter(':')) }
        } else ls.joinToString("") { hexOnly(it) }
    }

    private fun toBytes(hex: String): IntArray = IntArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16) }

    /** Data bytes following "41 <pid>" for a Mode 01 request. */
    fun mode01Bytes(resp: String, pidCode: String): IntArray? {
        if (isError(resp)) return null
        val all = payload(resp)
        val marker = "41" + pidCode.uppercase()
        var i = all.indexOf(marker)
        // make sure the marker is byte-aligned
        while (i >= 0 && i % 2 != 0) i = all.indexOf(marker, i + 1)
        if (i < 0) return null
        val bytes = toBytes(all.substring(i + marker.length))
        return bytes.takeIf { it.isNotEmpty() }
    }

    fun decode(pid: Pid, resp: String): Double? = mode01Bytes(resp, pid.code)?.let { pid.decode(it) }

    /** Decodes a "supported PIDs" bitmap response (0100, 0120, 0140…) into PID numbers. */
    fun supportedPids(resp: String, base: Int): Set<Int> {
        val b = mode01Bytes(resp, "%02X".format(java.util.Locale.ROOT, base)) ?: return emptySet()
        if (b.size < 4) return emptySet()
        val out = mutableSetOf<Int>()
        for (n in 1..32) {
            val byte = b[(n - 1) / 8]
            if (byte and (0x80 shr ((n - 1) % 8)) != 0) out += base + n
        }
        return out
    }

    data class MonitorStatus(val milOn: Boolean, val dtcCount: Int)

    /** PID 01 — MIL (check engine lamp) and number of confirmed DTCs. */
    fun monitorStatus(resp: String): MonitorStatus? =
        mode01Bytes(resp, "01")?.let { MonitorStatus(it[0] and 0x80 != 0, it[0] and 0x7F) }

    /** Mode 03 / 07 / 0A response → list like "P0133". [responseMode] is "43", "47" or "4A". */
    fun dtcs(resp: String, responseMode: String = "43"): List<String> {
        if (isError(resp)) return emptyList()
        val ls = lines(resp)
        val datas = mutableListOf<String>()
        if (ls.any { FRAME.containsMatchIn(it) }) {
            val joined = payload(resp)
            val i = joined.indexOf(responseMode)
            if (i >= 0) datas += joined.substring(i + 2).let { if (it.length >= 2) it.substring(2) else "" } // skip count
        } else {
            for (line in ls) {
                val hex = hexOnly(line)
                if (!hex.startsWith(responseMode)) continue
                var d = hex.substring(2)
                if ((d.length / 2) % 2 == 1) d = d.substring(2) // CAN single frame carries a count byte
                datas += d
            }
        }
        val result = linkedSetOf<String>()
        for (d in datas) {
            var i = 0
            while (i + 4 <= d.length) {
                val a = d.substring(i, i + 2).toInt(16)
                val b = d.substring(i + 2, i + 4)
                i += 4
                if (a == 0 && b == "00") continue
                result += "${"PCBU"[(a shr 6) and 3]}${(a shr 4) and 3}${(a and 0xF).toString(16).uppercase()}$b"
            }
        }
        return result.toList()
    }

    /** Mode 09 PID 02 → 17-character VIN, or null. Supports CAN multi-frame and legacy line formats. */
    fun vin(resp: String): String? {
        if (isError(resp)) return null
        val ls = lines(resp)
        val bytes: String = if (ls.any { FRAME.containsMatchIn(it) }) {
            val joined = payload(resp)
            val i = joined.indexOf("4902")
            if (i < 0) return null
            joined.substring(i + 6) // skip 49 02 + item count
        } else {
            ls.map { hexOnly(it) }.filter { it.startsWith("4902") && it.length > 6 }.joinToString("") { it.substring(6) }
        }
        val text = toBytes(bytes).map { it.toChar() }.filter { it in 'A'..'Z' || it in '0'..'9' }.joinToString("")
        return if (text.length >= 17) text.takeLast(17) else null
    }

    /** "12.6V" → 12.6 */
    fun adapterVoltage(resp: String): Double? =
        Regex("(\\d{1,2}(?:\\.\\d{1,2})?)\\s*V", RegexOption.IGNORE_CASE).find(resp)?.groupValues?.get(1)?.toDoubleOrNull()
}
