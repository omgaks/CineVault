package com.sole.cinevault.glasses

import android.hardware.display.DisplayManager
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

internal enum class DisplayChoice(val label: String) {
    GLASSES("Glasses"), TV("TV"), MONITOR("Monitor")
}

internal fun knownGlasses(name: String?) = name?.trim()?.uppercase() in
    setOf("XRGF39", "RAYNEO AIR 4 PRO", "RAYNEO AIR 4 PRO XRGF39")

// The public product descriptor identifies a model, not a physical unit. Android display IDs are reusable.
internal fun productKey(vendor: String?, product: String?): String? {
    if (vendor == null || !vendor.matches(Regex("[A-Z]{3}")) || vendor == "UNK") return null
    if (product.isNullOrBlank() || product.all { it == '0' } || product.length > 64) return null
    return "model.$vendor.$product"
}

@Composable
internal fun chooseDisplay(info: ExternalDisplayInfo, session: AppGlassesSession): Boolean {
    val id = info.displayId ?: return false
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("external_models", 0) }
    val model = remember(info) {
        if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(DisplayManager::class.java)?.getDisplay(id)?.deviceProductInfo?.let {
                productKey(it.manufacturerPnpId, it.productId) to it.name
            }
        } else null
    }
    val key = model?.first
    var choice by remember(info, key) {
        val stored = key?.let { prefs.getString(it, null) }
        mutableStateOf(DisplayChoice.entries.find { it.name == stored }
            ?: if (knownGlasses(info.displayName) || knownGlasses(model?.second)) DisplayChoice.GLASSES else null)
    }
    if (choice == null || session.reclassify) {
        AlertDialog(
            onDismissRequest = {
                if (choice == null) choice = DisplayChoice.MONITOR
                session.reclassify = false
            },
            title = { Text("What did you connect?") },
            text = { Text(if (key == null) "Choose for this connection. Only glasses use Cinema Void."
                else "Remember this display model. Only glasses use Cinema Void.") },
            confirmButton = {
                Column {
                    DisplayChoice.entries.forEach { type ->
                        TextButton(modifier = Modifier.heightIn(min = 56.dp), onClick = {
                            choice = type
                            session.reclassify = false
                            if (key != null) prefs.edit().putString(key, type.name).apply()
                        }) { Text(type.label) }
                    }
                }
            }
        )
    }
    return choice == DisplayChoice.GLASSES
}
