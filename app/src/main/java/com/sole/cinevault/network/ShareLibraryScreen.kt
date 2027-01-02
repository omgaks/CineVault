package com.sole.cinevault.network

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sole.cinevault.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ShareLibraryScreen(
    onBack: () -> Unit,
    hostDeviceId: String,
    hostDeviceName: String,
    pendingRequest: NearbyPairingRequest? = null,
    onSessionApproved: (NearbyPairingSession) -> Unit = {},
) {
    val context = LocalContext.current
    val runtime = remember(context) { CineVaultNearbyRuntime.get(context) }
    val scope = rememberCoroutineScope()
    val connectState by runtime.connectState.collectAsState()
    val state = connectState.sharing
    val profile = com.sole.cinevault.profiles.ProfileStore.activeProfileId()
    var catalogue by remember(profile) { mutableStateOf<List<CineVaultDirectMedia>>(emptyList()) }
    val folders = remember(catalogue) {
        catalogue.mapNotNull { it.folderId?.takeIf(String::isNotBlank) }.distinct().sorted()
    }
    var movies by remember(profile) { mutableStateOf(emptySet<String>()) }
    var search by remember(profile) { mutableStateOf("") }
    var page by remember(profile) { mutableIntStateOf(0) }
    var mode by remember(profile) { mutableStateOf(SharedLibraryScope.SELECTED_MOVIES) }
    var selectedFolders by remember(profile) { mutableStateOf<Set<String>>(emptySet()) }

    var error by remember { mutableStateOf<String?>(null) }
    var ignoringBattery by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }
    var tipDismissed by remember { mutableStateOf(isSharingBatteryTipDismissed(context)) }

    // Re-check when the user comes back from the system battery screen, so the tip
    // disappears on its own once CineVault is allowed.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) ignoringBattery = isIgnoringBatteryOptimizations(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(profile, state.running) {
        if (!state.running) catalogue = runtime.eligibleNearbyMedia()
    }
    LaunchedEffect(state.running) {
        while (runtime.connectState.value.sharing.running) {
            // Always refresh from the runtime's latest sharing state. Capturing `state`
            // here can publish an older snapshot after APPROVE and visually roll the
            // host back to "waiting" even though the server already granted access.
            runtime.refresh()
            delay(650)
        }
    }

    fun backOnly() = onBack()
    BackHandler(onBack = ::backOnly)

    Box(Modifier.fillMaxSize().background(SpaceBlack)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ArrowBack, "Back", tint = AmberCore,
                    modifier = Modifier.background(AmberCore.copy(alpha=.10f), RoundedCornerShape(14.dp))
                        .clickable(onClick=::backOnly).padding(10.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Share My Library", color=TextBright, fontSize=25.sp, fontWeight=FontWeight.Bold)
                    Text("Private nearby sharing • approval required", color=TextMuted, fontSize=12.sp)
                }
            }

            Spacer(Modifier.height(22.dp))
            ShareCard("What can be shared", Icons.Rounded.FolderShared) {
                if (state.running) {
                    Text("Stop sharing before changing access.", color = TextBright)
                } else {
                    ShareChoice("Entire library", "Eligible local files only", mode == SharedLibraryScope.ENTIRE_LIBRARY) {
                        mode = SharedLibraryScope.ENTIRE_LIBRARY
                    }
                    ShareChoice("Selected folders", "Choose folders", mode == SharedLibraryScope.SELECTED_FOLDERS) {
                        mode = SharedLibraryScope.SELECTED_FOLDERS
                    }
                    ShareChoice("Selected movies", "${movies.size} selected", mode == SharedLibraryScope.SELECTED_MOVIES) {
                        mode = SharedLibraryScope.SELECTED_MOVIES
                    }
                    if (mode == SharedLibraryScope.SELECTED_FOLDERS) folders.forEach { id ->
                        val chosen = id in selectedFolders
                        ShareChoice(java.io.File(id).name, id, chosen) {
                            selectedFolders = if (chosen) selectedFolders - id else selectedFolders + id
                        }
                    }
                    if (mode == SharedLibraryScope.SELECTED_MOVIES) {
                        OutlinedTextField(search, { search = it; page = 0 }, singleLine = true,
                            label = { Text("Find a movie") }, modifier = Modifier.fillMaxWidth())
                        val results = remember(search, catalogue) { catalogue.filter { it.title.contains(search, true) } }
                        results.asSequence().drop(page * 8).take(8).forEach { movie ->
                            val chosen = movie.id in movies
                            ShareChoice(movie.title, movie.file.name, chosen) {
                                movies = if (chosen) movies - movie.id else movies + movie.id
                            }
                        }
                        Row {
                            TextButton(onClick = { page-- }, enabled = page > 0) { Text("Previous") }
                            TextButton(onClick = { page++ }, enabled = results.size > (page + 1) * 8) { Text("Next") }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            ShareCard("Nearby sharing", Icons.Rounded.Devices) {
                if (!state.running) {
                    ShareButton("START SHARING") {
                        scope.launch {
                            runCatching {
                                val selection = ShareLibrarySelection(mode, selectedFolders, movies)
                                runtime.startSharing(selection)
                            }.onFailure { error=it.message ?: "Could not start Nearby sharing." }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("No server or discovery advertisement runs until you start sharing.", color=TextFaint, fontSize=12.sp)
                } else {
                    Text("VISIBLE NEARBY", color=Color(0xFF55D98B), fontSize=12.sp, fontWeight=FontWeight.Black)
                    Text(runtime.deviceName, color=TextBright, fontSize=15.sp, fontWeight=FontWeight.SemiBold)
                    Text("Another CineVault can simply use Find Devices — no address typing.", color=TextMuted, fontSize=12.sp)
                    state.qrOrNull(runtime)?.let {
                        Spacer(Modifier.height(14.dp))
                        Box(Modifier.fillMaxWidth(), contentAlignment=Alignment.Center) { CineVaultInviteQr(it, expiresAtEpochMs = state.invite?.expiresAtEpochMs) }
                        Spacer(Modifier.height(7.dp))
                        Text("Or scan this code from CineVault → Network → Scan QR.", color=TextFaint, fontSize=11.sp)
                    }
                }

                state.pending?.let { request ->
                    Spacer(Modifier.height(16.dp))
                    Text("${request.remoteDeviceName} wants access", color=TextBright, fontSize=16.sp, fontWeight=FontWeight.Bold)
                    Text("Approve only if this code matches the one on ${request.remoteDeviceName}.", color=TextMuted, fontSize=12.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(formatMatchCode(pairingCode(request.inviteNonce)), color=AmberCore, fontSize=26.sp, fontWeight=FontWeight.Bold, letterSpacing=4.sp)
                    Text("Nothing is shared until you approve.", color=TextFaint, fontSize=11.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        ShareButton("APPROVE") {
                            val approvedState = runtime.approve(state)
                            approvedState.approved?.let(onSessionApproved)
                        }
                        ShareButton("DENY") { runtime.deny(state) }
                    }
                }
            }

            state.approved?.let { approved ->
                Spacer(Modifier.height(16.dp))
                ShareCard("Connected", Icons.Rounded.Security) {
                    Text("Temporary Nearby session active", color=Color(0xFF55D98B), fontWeight=FontWeight.Bold)
                    Text("Access expires automatically. Vault / Restricted content remains excluded.", color=TextMuted, fontSize=12.sp)
                }
            }

            if (shouldShowSharingBatteryTip(state.running, ignoringBattery, tipDismissed)) {
                Spacer(Modifier.height(16.dp))
                ShareCard("Keep sharing with the screen off", Icons.Rounded.BatteryAlert) {
                    Text(
                        "Some phones (vivo, Xiaomi, Samsung and others) pause background apps to save battery, " +
                            "so the other device may stall when this screen turns off. " +
                            "Set CineVault to Unrestricted / Don't optimize in battery settings. " +
                            "On vivo, also allow it under background power consumption and Autostart.",
                        color = TextMuted, fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        ShareButton("BATTERY SETTINGS") { openBatterySettings(context) }
                        Text(
                            "DON'T SHOW AGAIN", color = TextFaint, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                dismissSharingBatteryTip(context); tipDismissed = true
                            }.padding(vertical = 10.dp),
                        )
                    }
                }
            }

            if(state.running) {
                Spacer(Modifier.height(16.dp))
                ShareButton("STOP SHARING") { runtime.stopSharing() }
            }
            Spacer(Modifier.height(30.dp))
        }
    }

    error?.let { msg ->
        androidx.compose.runtime.key(Unit) { com.sole.cinevault.glasses.display.ProjectedAlertDialog(onDismissRequest={error=null}, confirmButton={ TextButton(onClick={error=null}){Text("OK")} },
            title={Text("Nearby sharing")}, text={Text(msg)}) }
    }
}

private fun CineVaultSharingState.qrOrNull(runtime: CineVaultNearbyRuntime): String? = runtime.qrPayload(this)

@Composable
private fun ShareCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF121317), RoundedCornerShape(22.dp))
        .border(1.dp, AmberCore.copy(alpha=.18f), RoundedCornerShape(22.dp)).padding(16.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Icon(icon,null,tint=AmberCore); Spacer(Modifier.width(9.dp))
            Text(title,color=TextBright,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
        }
        Spacer(Modifier.height(13.dp)); content()
    }
}
@Composable
private fun ShareChoice(title:String, subtitle:String, selected:Boolean, onClick:()->Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
        .then(if (focused) Modifier.border(3.dp, Color.White, RoundedCornerShape(16.dp)) else Modifier)
        .background(if(selected) AmberCore.copy(alpha=.10f) else Color.White.copy(alpha=.035f), RoundedCornerShape(16.dp))
        .border(1.dp,if(selected) AmberCore.copy(alpha=.45f) else Color.Transparent,RoundedCornerShape(16.dp))
        .clickable(interaction, LocalIndication.current, onClick = onClick).padding(13.dp), verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)){ Text(title,color=TextBright,fontSize=14.sp,fontWeight=FontWeight.SemiBold); Text(subtitle,color=TextMuted,fontSize=12.sp) }
        Text(if(selected)"SELECTED" else "SELECT",color=if(selected)AmberCore else TextFaint,fontSize=10.sp,fontWeight=FontWeight.Bold)
    }
}
@Composable
private fun ShareButton(text:String,onClick:()->Unit) {
    Text(text,color=Color.Black,fontSize=12.sp,fontWeight=FontWeight.Black,
        modifier=Modifier.background(AmberCore,RoundedCornerShape(50)).clickable(onClick=onClick).padding(horizontal=15.dp,vertical=10.dp))
}
