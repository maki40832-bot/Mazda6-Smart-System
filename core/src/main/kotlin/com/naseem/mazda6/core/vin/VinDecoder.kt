package com.naseem.mazda6.core.vin

data class VinInfo(
    val vin: String,
    val wmi: String,
    val manufacturer: String?,
    val country: String?,
    /** Candidate model year (position 10). */
    val modelYear: Int?,
    /** North-American check digit (position 9); null when not applicable. */
    val checkDigitValid: Boolean?,
)

object VinDecoder {

    private val WMI = mapOf(
        "JM1" to ("Mazda" to "Japan"), "JM3" to ("Mazda" to "Japan"), "JMZ" to ("Mazda" to "Japan"),
        "JM7" to ("Mazda" to "Japan"), "1YV" to ("Mazda" to "USA"), "4F2" to ("Mazda" to "USA"), "4F4" to ("Mazda" to "USA"),
        "MM6" to ("Mazda" to "Thailand"), "MM7" to ("Mazda" to "Thailand"),
        "JTD" to ("Toyota" to "Japan"), "JTE" to ("Toyota" to "Japan"), "JTM" to ("Toyota" to "Japan"),
        "JTN" to ("Toyota" to "Japan"), "JT2" to ("Toyota" to "Japan"), "4T1" to ("Toyota" to "USA"), "MR0" to ("Toyota" to "Thailand"),
        "JHM" to ("Honda" to "Japan"), "1HG" to ("Honda" to "USA"), "JN1" to ("Nissan" to "Japan"), "JN8" to ("Nissan" to "Japan"),
        "KMH" to ("Hyundai" to "South Korea"), "KNA" to ("Kia" to "South Korea"), "KND" to ("Kia" to "South Korea"),
        "WBA" to ("BMW" to "Germany"), "WDB" to ("Mercedes-Benz" to "Germany"), "WDD" to ("Mercedes-Benz" to "Germany"),
        "WVW" to ("Volkswagen" to "Germany"), "WAU" to ("Audi" to "Germany"), "WP0" to ("Porsche" to "Germany"),
        "1G1" to ("Chevrolet" to "USA"), "1GC" to ("Chevrolet" to "USA"), "1FA" to ("Ford" to "USA"), "1FT" to ("Ford" to "USA"),
        "1C4" to ("Chrysler / Jeep" to "USA"), "2T1" to ("Toyota" to "Canada"), "SAJ" to ("Jaguar" to "UK"), "SAL" to ("Land Rover" to "UK"),
        "VF1" to ("Renault" to "France"), "VF3" to ("Peugeot" to "France"), "ZFA" to ("Fiat" to "Italy"), "ZFF" to ("Ferrari" to "Italy"),
        "YV1" to ("Volvo" to "Sweden"), "JF1" to ("Subaru" to "Japan"), "JA3" to ("Mitsubishi" to "Japan"), "JA4" to ("Mitsubishi" to "Japan"),
        "JS2" to ("Suzuki" to "Japan"), "JS3" to ("Suzuki" to "Japan"), "MA3" to ("Suzuki" to "India"), "LVS" to ("Ford" to "China"),
    )

    private const val YEAR_CODES = "ABCDEFGHJKLMNPRSTVWXY123456789" // 30-year cycle starting 1980 / 2010

    private val TRANSLIT = mapOf(
        'A' to 1, 'B' to 2, 'C' to 3, 'D' to 4, 'E' to 5, 'F' to 6, 'G' to 7, 'H' to 8,
        'J' to 1, 'K' to 2, 'L' to 3, 'M' to 4, 'N' to 5, 'P' to 7, 'R' to 9,
        'S' to 2, 'T' to 3, 'U' to 4, 'V' to 5, 'W' to 6, 'X' to 7, 'Y' to 8, 'Z' to 9,
    )
    private val WEIGHTS = intArrayOf(8, 7, 6, 5, 4, 3, 2, 10, 0, 9, 8, 7, 6, 5, 4, 3, 2)

    fun isValidFormat(vin: String) = Regex("^[A-HJ-NPR-Z0-9]{17}$").matches(vin.uppercase())

    fun checkDigitValid(vin: String): Boolean {
        val v = vin.uppercase()
        var sum = 0
        for (i in 0 until 17) {
            val c = v[i]
            val value = if (c.isDigit()) c - '0' else TRANSLIT[c] ?: return false
            sum += value * WEIGHTS[i]
        }
        val r = sum % 11
        val expected = if (r == 10) 'X' else ('0' + r)
        return v[8] == expected
    }

    /** Most recent model year ≤ [maxYear] matching the year code. */
    fun modelYear(code: Char, maxYear: Int): Int? {
        val idx = YEAR_CODES.indexOf(code.uppercaseChar())
        if (idx < 0) return null
        var year = 1980 + idx
        while (year + 30 <= maxYear) year += 30
        return year
    }

    fun decode(vin: String, maxYear: Int): VinInfo? {
        val v = vin.uppercase().trim()
        if (!isValidFormat(v)) return null
        val wmi = v.substring(0, 3)
        val maker = WMI[wmi]
        val northAmerica = v[0] in '1'..'5'
        return VinInfo(
            vin = v,
            wmi = wmi,
            manufacturer = maker?.first,
            country = maker?.second,
            modelYear = modelYear(v[9], maxYear),
            checkDigitValid = if (northAmerica) checkDigitValid(v) else null,
        )
    }
}
