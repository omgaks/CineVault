package com.sole.cinevault

import android.app.ActivityManager
import android.content.Context
import com.google.android.gms.common.GoogleApiAvailability

internal object DeviceCapabilities {
    val speechAvailable by lazy { speechRuntimeReady { System.loadLibrary("sherpa-onnx-jni") } }

    fun googleServices(context: Context) = googleServicesReady {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context.applicationContext)
    }

    fun budget(context: Context): DeviceBudget {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return DeviceBudget(true)
        val memory = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(memory)
        return DeviceBudget.resolve(manager.isLowRamDevice, memory.totalMem, manager.memoryClass)
    }
}
