package com.naseem.mazda6.core.dtc

/** Generic SAE J2012 code descriptions (English / Arabic). Manufacturer-specific codes fall back to their subsystem. */
object DtcDictionary {

    data class Description(val en: String, val ar: String)

    private val CODES: Map<String, Description> = mapOf(
        "P0010" to Description("Camshaft position actuator circuit (Bank 1)", "دائرة مشغّل توقيت عمود الكامات (البنك 1)"),
        "P0011" to Description("Camshaft timing over-advanced / performance (Bank 1)", "توقيت عمود الكامات متقدم أكثر من اللازم (البنك 1)"),
        "P0012" to Description("Camshaft timing over-retarded (Bank 1)", "توقيت عمود الكامات متأخر أكثر من اللازم (البنك 1)"),
        "P0101" to Description("Mass air flow (MAF) circuit range/performance", "حساس كمية الهواء MAF خارج النطاق/الأداء"),
        "P0102" to Description("Mass air flow (MAF) circuit low input", "إشارة منخفضة من حساس كمية الهواء MAF"),
        "P0103" to Description("Mass air flow (MAF) circuit high input", "إشارة مرتفعة من حساس كمية الهواء MAF"),
        "P0106" to Description("MAP / barometric pressure circuit range/performance", "حساس ضغط المشعب/الضغط الجوي خارج النطاق"),
        "P0111" to Description("Intake air temperature sensor range/performance", "حساس حرارة الهواء الداخل خارج النطاق"),
        "P0113" to Description("Intake air temperature sensor high input", "إشارة مرتفعة من حساس حرارة الهواء الداخل"),
        "P0117" to Description("Engine coolant temperature sensor low input", "إشارة منخفضة من حساس حرارة سائل التبريد"),
        "P0118" to Description("Engine coolant temperature sensor high input", "إشارة مرتفعة من حساس حرارة سائل التبريد"),
        "P0121" to Description("Throttle position sensor A range/performance", "حساس وضع الخانق A خارج النطاق/الأداء"),
        "P0125" to Description("Insufficient coolant temperature for closed-loop fuel control", "حرارة المحرك غير كافية للتحكم المغلق بالوقود"),
        "P0128" to Description("Coolant thermostat — coolant below regulating temperature", "الثرموستات: حرارة سائل التبريد أقل من المطلوب"),
        "P0130" to Description("O2 sensor circuit (Bank 1 Sensor 1)", "دائرة حساس الأكسجين (البنك 1 الحساس 1)"),
        "P0131" to Description("O2 sensor low voltage (Bank 1 Sensor 1)", "جهد منخفض لحساس الأكسجين (البنك 1 الحساس 1)"),
        "P0133" to Description("O2 sensor slow response (Bank 1 Sensor 1)", "استجابة بطيئة لحساس الأكسجين (البنك 1 الحساس 1)"),
        "P0134" to Description("O2 sensor no activity (Bank 1 Sensor 1)", "لا نشاط لحساس الأكسجين (البنك 1 الحساس 1)"),
        "P0135" to Description("O2 sensor heater circuit (Bank 1 Sensor 1)", "دائرة سخان حساس الأكسجين (البنك 1 الحساس 1)"),
        "P0138" to Description("O2 sensor high voltage (Bank 1 Sensor 2)", "جهد مرتفع لحساس الأكسجين (البنك 1 الحساس 2)"),
        "P0141" to Description("O2 sensor heater circuit (Bank 1 Sensor 2)", "دائرة سخان حساس الأكسجين (البنك 1 الحساس 2)"),
        "P0171" to Description("System too lean (Bank 1)", "خليط فقير (هواء زائد) — البنك 1"),
        "P0172" to Description("System too rich (Bank 1)", "خليط غني (وقود زائد) — البنك 1"),
        "P0300" to Description("Random / multiple cylinder misfire detected", "تقطيع عشوائي في عدة أسطوانات"),
        "P0301" to Description("Cylinder 1 misfire detected", "تقطيع في الأسطوانة 1"),
        "P0302" to Description("Cylinder 2 misfire detected", "تقطيع في الأسطوانة 2"),
        "P0303" to Description("Cylinder 3 misfire detected", "تقطيع في الأسطوانة 3"),
        "P0304" to Description("Cylinder 4 misfire detected", "تقطيع في الأسطوانة 4"),
        "P0325" to Description("Knock sensor 1 circuit (Bank 1)", "دائرة حساس الطرق 1 (البنك 1)"),
        "P0335" to Description("Crankshaft position sensor A circuit", "دائرة حساس وضع عمود المرفق A"),
        "P0340" to Description("Camshaft position sensor A circuit (Bank 1)", "دائرة حساس وضع عمود الكامات A (البنك 1)"),
        "P0401" to Description("EGR flow insufficient", "تدفق غير كافٍ في نظام إعادة تدوير العادم EGR"),
        "P0420" to Description("Catalyst efficiency below threshold (Bank 1)", "كفاءة المحول الحفاز أقل من الحد (البنك 1)"),
        "P0440" to Description("EVAP system malfunction", "خلل في نظام أبخرة الوقود EVAP"),
        "P0441" to Description("EVAP incorrect purge flow", "تدفق تنظيف غير صحيح في نظام EVAP"),
        "P0442" to Description("EVAP small leak detected", "تسريب صغير في نظام EVAP"),
        "P0455" to Description("EVAP large leak detected (check fuel cap)", "تسريب كبير في نظام EVAP (افحص غطاء الوقود)"),
        "P0456" to Description("EVAP very small leak detected", "تسريب صغير جداً في نظام EVAP"),
        "P0500" to Description("Vehicle speed sensor A", "حساس سرعة المركبة A"),
        "P0505" to Description("Idle air control system", "نظام التحكم بهواء التباطؤ"),
        "P0506" to Description("Idle RPM lower than expected", "دورات التباطؤ أقل من المتوقع"),
        "P0507" to Description("Idle RPM higher than expected", "دورات التباطؤ أعلى من المتوقع"),
        "P0562" to Description("System voltage low", "جهد النظام منخفض"),
        "P0563" to Description("System voltage high", "جهد النظام مرتفع"),
        "P0600" to Description("Serial communication link", "خلل في وصلة الاتصال التسلسلي"),
        "P0700" to Description("Transmission control system (MIL request)", "نظام التحكم بناقل الحركة يطلب إضاءة لمبة المحرك"),
        "P0715" to Description("Input / turbine speed sensor A circuit", "دائرة حساس سرعة الدخل/التوربين A"),
        "P0740" to Description("Torque converter clutch circuit", "دائرة قابض محول العزم"),
        "P0750" to Description("Shift solenoid A", "ملف تبديل السرعات A"),
        "P2096" to Description("Post-catalyst fuel trim too lean (Bank 1)", "تصحيح الوقود بعد المحول فقير (البنك 1)"),
        "P2097" to Description("Post-catalyst fuel trim too rich (Bank 1)", "تصحيح الوقود بعد المحول غني (البنك 1)"),
        "P2195" to Description("O2 sensor signal stuck lean (Bank 1 Sensor 1)", "إشارة حساس الأكسجين عالقة على فقير (البنك 1 الحساس 1)"),
        "P2196" to Description("O2 sensor signal stuck rich (Bank 1 Sensor 1)", "إشارة حساس الأكسجين عالقة على غني (البنك 1 الحساس 1)"),
        "U0100" to Description("Lost communication with ECM/PCM", "فقدان الاتصال مع كمبيوتر المحرك ECM/PCM"),
        "U0121" to Description("Lost communication with ABS module", "فقدان الاتصال مع وحدة ABS"),
        "U0155" to Description("Lost communication with instrument cluster", "فقدان الاتصال مع لوحة العدادات"),
    )

    private fun subsystem(code: String): Description {
        if (code.length != 5) return Description("Unknown code", "كود غير معروف")
        val system = when (code[0]) {
            'P' -> Description("Powertrain", "نظام الدفع")
            'C' -> Description("Chassis", "الشاسيه")
            'B' -> Description("Body", "الهيكل")
            else -> Description("Network", "شبكة الاتصال")
        }
        val origin = if (code[1] == '0' || code[1] == '2') Description("generic", "عام") else Description("manufacturer-specific", "خاص بالشركة المصنعة")
        val area = if (code[0] != 'P') null else when (code[2]) {
            '1', '2' -> Description("fuel & air metering", "قياس الوقود والهواء")
            '3' -> Description("ignition / misfire", "الإشعال / التقطيع")
            '4' -> Description("auxiliary emission controls", "أنظمة الانبعاثات المساعدة")
            '5' -> Description("speed & idle control", "التحكم بالسرعة والتباطؤ")
            '6' -> Description("computer & output circuits", "الكمبيوتر ودوائر الخرج")
            '7', '8', '9' -> Description("transmission", "ناقل الحركة")
            else -> null
        }
        return Description(
            listOfNotNull(system.en, area?.en).joinToString(" — ") + " (${origin.en})",
            listOfNotNull(system.ar, area?.ar).joinToString(" — ") + " (${origin.ar})",
        )
    }

    fun describe(code: String): Description = CODES[code.uppercase()] ?: subsystem(code.uppercase())

    fun isKnown(code: String) = CODES.containsKey(code.uppercase())
}
