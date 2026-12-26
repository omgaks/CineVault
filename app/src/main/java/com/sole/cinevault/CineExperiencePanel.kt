package com.sole.cinevault

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.tvmode.TelevisionModeDetector
import com.sole.cinevault.tvmode.TvFocusableSlot
import com.sole.cinevault.ui.theme.GelRose
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextMuted

/**
 * One button on an experience panel. The first primary action is the default. [danger] marks an
 * action that removes something; it is never the filled default button.
 */
internal data class ExperienceAction(
    val label: String, val primary: Boolean = false, val danger: Boolean = false, val onClick: () -> Unit
)

/**
 * B11-09: the one reusable CineVault "illustrated" panel for important moments (hardware 3D
 * exit, playback recovery, and later mode transitions). Metallic Lumen frame, one gel accent,
 * an icon illustration in a ringed medallion, a title, short body, optional steps and actions.
 * It states facts only: callers never pass "done" text for a result that isn't known.
 * Motion is a slow ring breath, off when the system or app asks for reduced motion.
 * It draws in whatever composition hosts it, so in hardware 3D the glasses copy draws one per eye.
 */
@Composable
internal fun CineExperiencePanel(
    icon: ImageVector,
    accent: Color,
    title: String,
    body: String,
    actions: List<ExperienceAction>,
    modifier: Modifier = Modifier,
    steps: List<String> = emptyList(),
) {
    val motion = rememberMotionEnabled()
    val breath = if (motion) {
        val transition = rememberInfiniteTransition(label = "experienceRing")
        val value by transition.animateFloat(0.45f, 0.9f,
            infiniteRepeatable(tween(1_600), RepeatMode.Reverse), label = "experienceRingAlpha")
        value
    } else 0.7f
    Column(
        modifier = modifier
            .widthIn(max = 420.dp)
            .lumenFrame(accent)
            .padding(horizontal = 22.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .border(2.dp, accent.copy(alpha = breath), CircleShape)
                .background(accent.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, color = TextBright, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, color = TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
        if (steps.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                steps.forEachIndexed { index, step ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(end = 8.dp))
                        Text(step, color = TextBright, fontSize = 13.sp)
                    }
                }
            }
        }
        if (actions.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            // On a TV the remote starts on the first button, which is always the safe one.
            val context = LocalContext.current
            val isTelevision = remember(context) { TelevisionModeDetector.isRunningOnTelevision(context) }
            val firstButton = remember { FocusRequester() }
            if (isTelevision) LaunchedEffect(title) { firstButton.requestFocus() }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                actions.forEachIndexed { index, action ->
                    val shape = RoundedCornerShape(14.dp)
                    val edge = if (action.danger) GelRose else accent
                    TvFocusableSlot(
                        isTelevision = isTelevision, shape = shape, onActivate = action.onClick,
                        focusRequester = if (index == 0) firstButton else null
                    ) {
                    Text(
                        action.label,
                        color = if (action.danger) GelRose else if (action.primary) Color.Black else TextBright,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .background(if (action.primary && !action.danger) accent else Color(0x33FFFFFF), shape)
                            .border(1.dp, edge.copy(alpha = if (action.primary) 1f else 0.6f), shape)
                            .clickable(role = Role.Button, onClick = action.onClick)
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                    )
                    }
                }
            }
        }
    }
}
