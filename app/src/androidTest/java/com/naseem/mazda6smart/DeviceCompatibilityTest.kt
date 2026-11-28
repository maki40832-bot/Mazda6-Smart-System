package com.naseem.mazda6smart

import android.app.Activity
import android.os.Debug
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.naseem.mazda6.core.maintenance.MaintenanceType
import com.naseem.mazda6.core.maintenance.ServiceRecord
import com.naseem.mazda6.core.trip.TripSummary
import com.naseem.mazda6smart.data.Db
import com.naseem.mazda6smart.encyclopedia.Encyclopedia
import com.naseem.mazda6smart.ui.BatteryActivity
import com.naseem.mazda6smart.ui.ComfortActivity
import com.naseem.mazda6smart.ui.DiagnosticsActivity
import com.naseem.mazda6smart.ui.EncyclopediaActivity
import com.naseem.mazda6smart.ui.EngineActivity
import com.naseem.mazda6smart.ui.MainActivity
import com.naseem.mazda6smart.ui.MaintenanceActivity
import com.naseem.mazda6smart.ui.MediaActivity
import com.naseem.mazda6smart.ui.SettingsActivity
import com.naseem.mazda6smart.ui.TripsActivity
import com.naseem.mazda6smart.ui.CarMenuActivity
import com.naseem.mazda6smart.ui.AppsActivity
import com.naseem.mazda6smart.ui.RadioActivity
import com.naseem.mazda6smart.ui.NotesActivity
import com.naseem.mazda6smart.ui.PrayerActivity
import com.naseem.mazda6smart.ui.HudActivity
import com.naseem.mazda6smart.ui.PerformanceActivity
import com.naseem.mazda6smart.ui.FuelActivity
import androidx.test.rule.GrantPermissionRule
import org.junit.Rule
import com.naseem.mazda6smart.util.Compat
import com.naseem.mazda6smart.util.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs on an Android 8.1 (API 27) emulator configured like the head unit (4 GB RAM, 16 GB storage, landscape).
 * Opens every screen in Arabic and English and checks memory use stays small.
 */
@RunWith(AndroidJUnit4::class)
class DeviceCompatibilityTest {

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val screens: List<Class<out Activity>> = listOf(
        MainActivity::class.java, EngineActivity::class.java, DiagnosticsActivity::class.java, BatteryActivity::class.java,
        TripsActivity::class.java, ComfortActivity::class.java, MediaActivity::class.java, MaintenanceActivity::class.java,
        EncyclopediaActivity::class.java, SettingsActivity::class.java, CarMenuActivity::class.java, AppsActivity::class.java,
        RadioActivity::class.java, NotesActivity::class.java, PrayerActivity::class.java, HudActivity::class.java,
        PerformanceActivity::class.java, FuelActivity::class.java,
    )

    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun setLanguage(lang: String) {
        Prefs.setLanguage(ctx, lang)
        Prefs.setAutoConnect(ctx, false)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
        }
    }

    private fun openAllScreens() {
        for (cls in screens) {
            ActivityScenario.launch(cls).use { sc ->
                sc.onActivity { a -> assertFalse("${cls.simpleName} finished early", a.isFinishing) }
            }
        }
    }

    @Test fun deviceMeetsTarget() {
        val r = Compat.report(ctx)
        assertTrue("API ${r.sdk}", r.sdk >= 27)
        assertTrue(r.abi.isNotEmpty())
        println("COMPAT: Android ${r.androidVersion} API ${r.sdk} ${r.abi} RAM ${r.totalRamMb}MB heap ${r.heapLimitMb}MB storage ${r.totalStorageGb}GB")
    }

    @Test fun allScreensOpenInArabic() {
        setLanguage("ar")
        openAllScreens()
    }

    @Test fun allScreensOpenInEnglish() {
        setLanguage("en")
        openAllScreens()
    }

    @Test fun memoryStaysLow() {
        setLanguage("ar")
        openAllScreens()
        Runtime.getRuntime().gc()
        val usedMb = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024 * 1024)
        val nativeMb = Debug.getNativeHeapAllocatedSize() / (1024 * 1024)
        println("MEMORY: java heap ${usedMb}MB native ${nativeMb}MB")
        assertTrue("Java heap ${usedMb}MB", usedMb < 96)
    }

    @Test fun prayerTimesAreSane() {
        val t = com.naseem.mazda6smart.info.Prayers.forDay(ctx, java.util.Calendar.getInstance())
        val order = com.naseem.mazda6smart.info.Prayers.FIVE.map { t[it] }
        assertEquals(order.sorted(), order)
    }

    @Test fun bundledPhotosExist() {
        for (p in listOf("photos/hero/mazda6_red_1.webp", "photos/hero/mazda6_red_2.webp", "photos/bg/road_1.webp", "photos/bg/road_2.webp")) {
            assertTrue(p, com.naseem.mazda6smart.util.Photos.load(ctx, "asset:$p", "", 800) != null)
        }
        val models = Encyclopedia.makers(ctx).flatMap { it.models }
        val withPhoto = models.count { com.naseem.mazda6smart.util.Photos.assetExists(ctx, com.naseem.mazda6smart.util.Photos.modelAsset(it.wiki)) }
        println("PHOTOS: $withPhoto / ${models.size} models have a bundled photo")
        assertTrue(withPhoto >= models.size - 3)
    }

    @Test fun encyclopediaLoads() {
        val makers = Encyclopedia.makers(ctx)
        assertTrue(makers.size >= 40)
        assertTrue(makers.any { m -> m.name == "Mazda" && m.models.any { it.name == "Mazda6" } })
    }

    @Test fun databaseRoundTrip() {
        val db = Db.get(ctx)
        val before = db.trips().size
        val id = db.addTrip(TripSummary(1_000L, 601_000L, 10.0, 80.0, 30_000L, 0.8), "obd", "test")
        assertEquals(before + 1, db.trips().size)
        db.deleteTrip(id)
        val sid = db.addService(ServiceRecord(MaintenanceType.ENGINE_OIL, 150_000, System.currentTimeMillis(), 12.5, "test"))
        assertTrue(db.services().any { it.id == sid })
        db.deleteService(sid)
        db.logBattery(12.6, false)
        assertTrue(db.batteryHistory(0).isNotEmpty())
    }
}
