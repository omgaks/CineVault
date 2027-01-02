package com.sole.cinevault.glasses

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.LumenCardShape
import com.sole.cinevault.LumenGold
import com.sole.cinevault.LumenViolet
import com.sole.cinevault.glasses.stereo.PackingChoice
import com.sole.cinevault.glasses.stereo.StereoModePrefs

/** Where each eye's picture sits inside a 50 by 30 frame, so a person can match it with the film. */
internal fun layoutDrawing(choice: PackingChoice): List<Rect> = when (choice) {
    PackingChoice.AUTO, PackingChoice.MONO -> listOf(Rect(0f, 1f, 50f, 29f))
    PackingChoice.HALF_SBS -> listOf(Rect(0f, 0f, 24f, 30f), Rect(26f, 0f, 50f, 30f))
    PackingChoice.FULL_SBS -> listOf(Rect(0f, 7f, 24f, 22f), Rect(26f, 7f, 50f, 22f))
    PackingChoice.HALF_TB -> listOf(Rect(0f, 0f, 50f, 14f), Rect(0f, 16f, 50f, 30f))
    PackingChoice.FULL_TB -> listOf(Rect(13f, 0f, 37f, 14f), Rect(13f, 16f, 37f, 30f))
}

internal fun layoutName(choice: PackingChoice): String = when (choice) {
    PackingChoice.AUTO -> "Auto"
    PackingChoice.MONO -> "2D"
    PackingChoice.HALF_SBS -> "Half SBS"
    PackingChoice.FULL_SBS -> "Full SBS"
    PackingChoice.HALF_TB -> "Half Top/Bottom"
    PackingChoice.FULL_TB -> "Full Top/Bottom"
}

/** Pick the drawing that looks like the film. The handler stays with the caller. */
@Composable
internal fun LayoutPicker(onSelect: (PackingChoice) -> Unit, modifier: Modifier = Modifier) {
    val current = if (StereoModePrefs.autoSelected) PackingChoice.AUTO else StereoModePrefs.packing
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PackingChoice.entries.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { choice ->
                    val on = choice == current
                    val accent = if (on) LumenGold else LumenViolet
                    Surface(
                        onClick = { onSelect(choice) },
                        modifier = Modifier.weight(1f).heightIn(min = 76.dp).semantics { selected = on },
                        color = accent.copy(alpha = if (on) 0.22f else 0.08f), contentColor = Color.White,
                        shape = LumenCardShape, border = BorderStroke(1.3.dp, accent.copy(alpha = if (on) 1f else 0.5f)),
                    ) {
                        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Canvas(Modifier.size(width = 60.dp, height = 36.dp)) {
                                layoutDrawing(choice).forEach { face(it, choice == PackingChoice.AUTO) }
                            }
                            Text(layoutName(choice), fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

/** One eye's picture: a head and shoulders, squeezed or not exactly as the layout stores it. */
private fun DrawScope.face(frame: Rect, auto: Boolean) {
    val u = size.width / 50f
    val at = Offset(frame.left * u, frame.top * u)
    val box = Size(frame.width * u, frame.height * u)
    drawRect(if (auto) Color(0xFF3A2C5E) else Color(0xFF33496F), at, box)
    clipRect(at.x, at.y, at.x + box.width, at.y + box.height) {
        val skin = if (auto) LumenGold else Color(0xFFFFCD8A)
        drawOval(skin, Offset(at.x + box.width * 0.33f, at.y + box.height * 0.2f), Size(box.width * 0.34f, box.height * 0.42f))
        drawOval(skin, Offset(at.x + box.width * 0.2f, at.y + box.height * 0.7f), Size(box.width * 0.6f, box.height * 0.7f))
    }
}
