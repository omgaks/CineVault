package com.sole.cinevault.profiles

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Which profile is open right now. Null means the "Who's watching?" screen is showing. */
object ProfileSession {
    var openProfileId by mutableStateOf<String?>(null)
        private set

    /** Called once at app start: with a single, PIN-free profile the app opens straight away. */
    fun start(context: Context) {
        if (openProfileId != null) return
        ProfileStore.ensureInitialised(context, com.sole.cinevault.loadDisplayName(context))
        val direct = !ProfileStore.needsPicker(context)
        if (direct) ParentalPolicy.load(context)
        openProfileId = if (direct) ProfileStore.activeProfileId() else null
    }

    fun open(context: Context, id: String) {
        ProfileStore.setActive(context, id)
        ParentalPolicy.load(context)
        openProfileId = id
    }

    /** "Switch profile" button: back to the picker. */
    fun showPicker() {
        openProfileId = null
    }
}
