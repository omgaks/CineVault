package com.sole.cinevault

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal fun PlayerControlsVisibilityShell(
    visible: Boolean,
    duplicateEyes: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        if (duplicateEyes) {
            com.sole.cinevault.glasses.display.ExternalFlatControlsLayer(duplicateEyes = true) {
                Box(modifier = Modifier.fillMaxSize(), content = content)
            }
        } else {
            Box(modifier = Modifier.fillMaxSize(), content = content)
        }
    }
}
