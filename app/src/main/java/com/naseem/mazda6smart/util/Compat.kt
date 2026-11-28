package com.naseem.mazda6smart.util

import android.app.ActivityManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs

/** Real compatibility check of the device the app is running on (shown in Settings, also used by device tests). */
object Compat {
    data class Report(
        val androidVersion: String,
        val sdk: Int,
        val abi: String,
        val totalRamMb: Long,
        val heapLimitMb: Int,
        val totalStorageGb: Double,
        val freeStorageGb: Double,
        val bluetooth: Boolean,
        val model: String,
    ) {
        val sdkOk get() = sdk >= 27
        val ramOk get() = totalRamMb >= 1500
        val storageOk get() = freeStorageGb >= 0.2
    }

    fun report(ctx: Context): Report {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val stat = StatFs(Environment.getDataDirectory().path)
        val gb = 1024.0 * 1024 * 1024
        val bt = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter != null
        return Report(
            androidVersion = Build.VERSION.RELEASE ?: "?",
            sdk = Build.VERSION.SDK_INT,
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "?",
            totalRamMb = mem.totalMem / (1024 * 1024),
            heapLimitMb = am.memoryClass,
            totalStorageGb = stat.totalBytes / gb,
            freeStorageGb = stat.availableBytes / gb,
            bluetooth = bt,
            model = "${Build.MANUFACTURER} ${Build.MODEL}",
        )
    }
}
