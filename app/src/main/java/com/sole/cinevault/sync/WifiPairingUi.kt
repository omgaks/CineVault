package com.sole.cinevault.sync

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.network.CineVaultQrScanner
import com.sole.cinevault.network.encodeQr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Wi-Fi pairing: show or scan a QR code once, then paired devices sync directly on the same Wi-Fi. */
@Composable
fun rememberWifiSync(): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var show by remember { mutableStateOf(false) }
    var devices by remember { mutableStateOf(PairedDevices.list(context)) }
    var invite by remember { mutableStateOf<PairInvite?>(null) }
    var busy by remember { mutableStateOf(false) }
    var seenVersion by remember { mutableIntStateOf(WifiSync.pairedVersion) }

    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_LONG).show()

    LaunchedEffect(show) {
        while (show) {
            if (WifiSync.pairedVersion != seenVersion) {
                seenVersion = WifiSync.pairedVersion
                devices = PairedDevices.list(context)
                if (invite != null) { invite = null; toast("Device paired.") }
            }
            delay(1_000)
        }
    }

    if (show) {
        AlertDialog(
            onDismissRequest = { show = false; WifiSync.endPairing(); invite = null },
            title = { Text("Wi-Fi pairing") },
            text = {
                Column {
                    Text(
                        "Pair two of your own devices once with a QR code. After that they sync directly, encrypted, whenever both are on the same Wi-Fi with CineVault open. No server involved.",
                        fontSize = 13.sp
                    )
                    Text("Paired devices", fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
                    if (devices.isEmpty()) Text("None yet", fontSize = 13.sp)
                    devices.forEach { d ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(d.name, Modifier.weight(1f), fontSize = 15.sp)
                            TextButton(onClick = { PairedDevices.remove(context, d.id); devices = PairedDevices.list(context) }) { Text("Remove") }
                        }
                    }
                    TextButton(onClick = {
                        val i = WifiSync.beginPairing(context)
                        if (i == null) toast("Connect to Wi-Fi first.") else invite = i
                    }) { Text("Show pairing code") }
                    TextButton(onClick = {
                        CineVaultQrScanner(context).scan(
                            onResult = { text ->
                                val parsed = PairInviteCodec.decode(text)
                                if (parsed == null) toast("That is not a CineVault pairing code.")
                                else {
                                    busy = true
                                    scope.launch {
                                        val message = WifiSync.pairWith(context, parsed)
                                        busy = false
                                        devices = PairedDevices.list(context)
                                        toast(message)
                                    }
                                }
                            },
                            onError = { toast(it) }
                        )
                    }) { Text("Scan pairing code") }
                    if (devices.isNotEmpty()) {
                        TextButton(enabled = !busy, onClick = {
                            busy = true
                            scope.launch { val m = WifiSync.syncAll(context); busy = false; toast(m) }
                        }) { Text(if (busy) "Working..." else "Sync now") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { show = false; WifiSync.endPairing(); invite = null }) { Text("Done") } }
        )
    }

    invite?.let { inv ->
        val bitmap = remember(inv) { encodeQr(PairInviteCodec.encode(inv), 720) }
        var left by remember { mutableLongStateOf((WifiSync.pairingExpiresAt - System.currentTimeMillis()) / 1000) }
        LaunchedEffect(inv) {
            while (left > 0) { delay(1_000); left = (WifiSync.pairingExpiresAt - System.currentTimeMillis()) / 1000 }
            invite = null
            WifiSync.endPairing()
        }
        AlertDialog(
            onDismissRequest = { invite = null; WifiSync.endPairing() },
            title = { Text("Scan on the other device") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Image(bitmap = bitmap.asImageBitmap(), contentDescription = "Pairing QR code", modifier = Modifier.size(240.dp).background(Color.White))
                    Text("Open Wi-Fi pairing on the other device and choose Scan. Expires in ${left / 60}:${(left % 60).toString().padStart(2, '0')}.", fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton(onClick = { invite = null; WifiSync.endPairing() }) { Text("Cancel") } }
        )
    }
    return { show = true; devices = PairedDevices.list(context) }
}
