package com.naseem.mazda6smart.comfort

import android.content.Context
import com.naseem.mazda6.core.safety.ComfortBackend
import com.naseem.mazda6.core.safety.SafeComfortController
import com.naseem.mazda6smart.util.Prefs

/**
 * Registry of comfort (climate) backends.
 *
 * The 2009 Mazda 6 climate panel is not reachable through standard OBD-II, and the head unit's
 * CAN-bus decoder (MCU TS7.4.6) has no published protocol. Therefore NO backend is registered:
 * the Comfort screen shows read-only temperatures and control stays disabled.
 *
 * To add one later: implement [ComfortBackend] with a link to its published documentation,
 * verify compatibility for this VIN, and register it here. [SafeComfortController] still enforces
 * self-test, opt-in, whitelist and rate limits.
 */
object ComfortBackends {
    fun available(@Suppress("UNUSED_PARAMETER") ctx: Context): ComfortBackend? = null

    fun controller(ctx: Context): SafeComfortController {
        val app = ctx.applicationContext
        return SafeComfortController(available(app), { Prefs.vin(app) }, { Prefs.comfortOptIn(app) })
    }
}
