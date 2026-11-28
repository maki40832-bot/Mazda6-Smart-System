package com.naseem.mazda6smart.vehicle

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.naseem.mazda6smart.util.Prefs

/** Reconnects to the last OBD adapter when the head unit boots (if the user enabled auto-connect). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val address = Prefs.adapterAddress(context) ?: return
        if (Prefs.autoConnect(context)) {
            runCatching { VehicleService.connect(context, address) }
        }
    }
}
