package com.naseem.mazda6smart

import android.app.Activity
import android.os.ParcelFileDescriptor
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.naseem.mazda6smart.ui.BatteryActivity
import com.naseem.mazda6smart.ui.CarMenuActivity
import com.naseem.mazda6smart.ui.DiagnosticsActivity
import com.naseem.mazda6smart.ui.EncyclopediaActivity
import com.naseem.mazda6smart.ui.EngineActivity
import com.naseem.mazda6smart.ui.FuelActivity
import com.naseem.mazda6smart.ui.HudActivity
import com.naseem.mazda6smart.ui.MainActivity
import com.naseem.mazda6smart.ui.MaintenanceActivity
import com.naseem.mazda6smart.ui.NotesActivity
import com.naseem.mazda6smart.ui.PerformanceActivity
import com.naseem.mazda6smart.ui.PrayerActivity
import com.naseem.mazda6smart.ui.RadioActivity
import com.naseem.mazda6smart.ui.SettingsActivity
import com.naseem.mazda6smart.ui.TripsActivity
import com.naseem.mazda6smart.util.Prefs
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Captures real screenshots of the main screens (Arabic) for design review. Saved to /data/local/tmp/shots. */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)

    private val inst get() = InstrumentationRegistry.getInstrumentation()

    private fun shell(cmd: String) {
        val pfd: ParcelFileDescriptor = inst.uiAutomation.executeShellCommand(cmd)
        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
    }

    private fun shot(name: String, cls: Class<out Activity>, waitMs: Long = 3000) {
        ActivityScenario.launch(cls).use {
            Thread.sleep(waitMs)
            shell("screencap -p /data/local/tmp/shots/$name.png")
        }
    }

    @Test fun captureArabic() {
        val ctx = inst.targetContext
        Prefs.setAutoConnect(ctx, false)
        shell("mkdir -p /data/local/tmp/shots")
        for (lang in listOf("ar", "en")) {
            Prefs.setLanguage(ctx, lang)
            inst.runOnMainSync { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang)) }
            shot("${lang}_01_home", MainActivity::class.java, 5000)
            if (lang == "en") continue
            shot("${lang}_02_car_menu", CarMenuActivity::class.java)
            shot("${lang}_03_engine", EngineActivity::class.java)
            shot("${lang}_04_diagnostics", DiagnosticsActivity::class.java)
            shot("${lang}_05_battery", BatteryActivity::class.java)
            shot("${lang}_06_trips", TripsActivity::class.java)
            shot("${lang}_07_fuel", FuelActivity::class.java)
            shot("${lang}_08_hud", HudActivity::class.java)
            shot("${lang}_09_performance", PerformanceActivity::class.java)
            shot("${lang}_10_radio", RadioActivity::class.java, 6000)
            shot("${lang}_11_notes", NotesActivity::class.java)
            shot("${lang}_12_prayer", PrayerActivity::class.java)
            shot("${lang}_13_maintenance", MaintenanceActivity::class.java)
            shot("${lang}_14_encyclopedia", EncyclopediaActivity::class.java)
            shot("${lang}_15_settings", SettingsActivity::class.java)
        }
    }
}
