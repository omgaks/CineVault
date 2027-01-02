package com.sole.cinevault.glasses

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** B12-13: whether a glasses Presentation is actually showing (set by the external renderer). */
internal object GlassesLinkState {
    var presentationShowing by mutableStateOf(false)
}

internal enum class GlassesLink(val colour: Color, val spoken: String) {
    CONNECTED(Color(0xff6fdc8c), "Glasses connected"),
    WAITING(Color(0xffffc24d), "Glasses connecting or switching"),
    DISCONNECTED(Color(0xff8a8a8e), "Glasses disconnected");
}

/** Green only when the display is connected and CineVault is actually drawing on it. */
internal fun glassesLink(displayConnected: Boolean, presentationShowing: Boolean): GlassesLink = when {
    displayConnected && presentationShowing -> GlassesLink.CONNECTED
    displayConnected -> GlassesLink.WAITING
    else -> GlassesLink.DISCONNECTED
}

/** Milliseconds until the next minute boundary, so the clock updates once a minute, no polling of seconds. */
internal fun untilNextMinute(nowMs: Long): Long = 60_000L - (nowMs % 60_000L).coerceAtLeast(0L)

/** "10:30 PM · Saturday, 26 December 2026 · " — battery is drawn after it. */
internal fun statusLine(time: String, date: String): String = "$time · $date"

/**
 * B12-13 A2 header: "CineVault | Cinema Void" on the left, a sunglasses status mark in the centre
 * (accessible name, no duplicate label) and local time, full date and battery on the right in
 * one row. Uses the device's locale, 12/24-hour setting and time zone; compact date when narrow.
 */
@Composable
internal fun CinemaVoidHeader(displayConnected: Boolean, wide: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(untilNextMinute(System.currentTimeMillis()))
            now = System.currentTimeMillis()
        }
    }
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val time = remember(now, locale) { android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(now)) }
    val date = remember(now, locale, wide) {
        val skeleton = if (wide) "EEEEdMMMMyyyy" else "EEEdMMM"
        java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale)
            .format(java.util.Date(now))
    }
    val battery = remember(now) {
        context.getSystemService(android.os.BatteryManager::class.java)
            ?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
    }
    val link = glassesLink(displayConnected, GlassesLinkState.presentationShowing)
    Box(modifier.heightIn(min = 36.dp)) {
        Text("CineVault  |  Cinema Void", Modifier.align(Alignment.CenterStart), color = Color.White, fontSize = 16.sp, maxLines = 1)
        Canvas(Modifier.align(Alignment.Center).size(46.dp, 20.dp).semantics { contentDescription = link.spoken }) {
            val lens = Size(size.width * .40f, size.height * .78f)
            val stroke = Stroke(1.6.dp.toPx())
            drawRoundRect(link.colour, Offset(0f, size.height * .1f), lens, CornerRadius(lens.height * .45f), style = stroke)
            drawRoundRect(link.colour, Offset(size.width - lens.width, size.height * .1f), lens, CornerRadius(lens.height * .45f), style = stroke)
            drawLine(link.colour, Offset(lens.width, size.height * .32f), Offset(size.width - lens.width, size.height * .32f), stroke.width)
            drawRoundRect(link.colour.copy(alpha = .22f), Offset(0f, size.height * .1f), lens, CornerRadius(lens.height * .45f))
            drawRoundRect(link.colour.copy(alpha = .22f), Offset(size.width - lens.width, size.height * .1f), lens, CornerRadius(lens.height * .45f))
        }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
            Text(statusLine(time, date) + if (battery != null) " · " else "", color = Color.White, fontSize = 14.sp, maxLines = 1)
            if (battery != null) {
                Canvas(Modifier.size(24.dp, 12.dp)) {
                    drawRect(Color.White, style = Stroke(1.dp.toPx()))
                    drawRect(Color.White, size = size.copy(width = size.width * battery / 100f))
                }
                Text(" $battery%", color = Color.White, fontSize = 14.sp)
            }
        }
    }
}
