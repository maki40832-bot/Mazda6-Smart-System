package com.naseem.mazda6smart

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.naseem.mazda6smart.util.Prefs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        applyLanguage(Prefs.language(this))
        createChannels()
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SERVICE, getString(R.string.channel_service), NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, getString(R.string.channel_alerts), NotificationManager.IMPORTANCE_HIGH)
        )
    }

    companion object {
        const val CHANNEL_SERVICE = "vehicle_service"
        const val CHANNEL_ALERTS = "vehicle_alerts"

        /** Switches the UI language (ar / en). Arabic uses Western digits (0-9) like the car's own launcher. */
        fun applyLanguage(lang: String) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(if (lang == "ar") "ar-u-nu-latn" else lang))
        }
    }
}
