package com.sole.cinevault.glasses.stereo

import android.content.Context
import androidx.core.content.edit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Remembers the 3D choice. State-backed so changing it in Settings updates a playing film. */
internal object StereoModePrefs {
    private const val PREFS = "cinevault_glasses_stereo"
    private const val KEY = "mode"
    private const val SWAP_KEY = "swap_tab_eyes"
    private val order = EyeOrder()
    val swapRevision get() = order.revision
    @Volatile var swapTopBottomEyes = false
        private set(value) {
            order.update(value)
            field = value
        }
    var swapEyesSelected by mutableStateOf(false)
        private set

    private data class Binding(val path: String, val key: String?, val revision: String?,
                               val choice: PackingChoice, val epoch: Long, val edited: Boolean = false)
    private var current by mutableStateOf<Binding?>(null)
    private val titleKey get() = current?.key
    private var serial = 0L
    val packing get() = current?.choice ?: PackingChoice.AUTO
    val autoSelected get() = packing == PackingChoice.AUTO
    fun packingFor(path: String?) = current?.takeIf { it.path == path }?.choice ?: PackingChoice.AUTO
    fun owns(path: String?) = path != null && current?.path == path
    var confirmedRevision by mutableStateOf(0)
        private set
    var evidence by mutableStateOf<StereoEvidence?>(null)
    var needsReconfirmation by mutableStateOf(false)
        private set

    private fun revision(path: String) = com.sole.cinevault.mediainfo.MediaInspector.revision(path)
    private fun read(raw: String?, rev: String?): PackingChoice {
        if (raw == null || rev == null || raw.substringBefore('|') != rev) return PackingChoice.AUTO
        return PackingChoice.entries.firstOrNull { it.name == raw.substringAfter('|') } ?: PackingChoice.AUTO
    }

    // Old rows have no file revision. Preserve them privately, never promote an ambiguous
    // path-only confirmation. A v2 Auto tombstone prevents resurrection on later opens.
    fun selectPacking(context: Context, selection: PackingChoice) {
        val owner = current ?: return
        val key = owner.key
        if (key != null && owner.revision != null) {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
                putString("layout2_$key", "${owner.revision}|${selection.name}")
                putBoolean("asked2_$key", true)
            }
        }
        current = owner.copy(choice = selection, edited = true)
        needsReconfirmation = false
        evidence = null
        confirmedRevision++
    }

    fun forgetPacking(context: Context) {
        selectPacking(context, PackingChoice.AUTO)
        titleKey?.let { key ->
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { remove("asked2_$key") }
        }
    }

    fun confirmedLookup(context: Context): (String) -> PackingChoice? {
        val saved = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
            .filterKeys { it.startsWith("layout2_") }
        if (saved.isEmpty()) return { null }
        return lookup@{ path ->
            val raw = saved["layout2_${swapPreferenceKey(path) ?: return@lookup null}"] as? String ?: return@lookup null
            read(raw, revision(path)).takeUnless { it == PackingChoice.AUTO }
        }
    }

    fun layoutAsked(context: Context): Boolean {
        val owner = current ?: return true
        val key = owner.key ?: return true
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean("asked2_$key", false) && owner.revision != null &&
            prefs.getString("layout2_$key", null)?.substringBefore('|') == owner.revision
    }

    fun markLayoutAsked(context: Context) {
        if (!autoSelected) return
        val owner = current ?: return
        val key = owner.key ?: return
        val rev = owner.revision ?: return
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean("asked2_$key", true)
            putString("layout2_$key", "$rev|AUTO")
        }
    }

    fun confirmsHalfSbs(path: String): Boolean = packingFor(path) == PackingChoice.HALF_SBS &&
        current?.revision != null && choice != StereoModeChoice.OFF

    fun bindTitle(context: Context, path: String?, rev: String? = path?.let(::revision)): Long {
        load(context)
        val key = swapPreferenceKey(path)
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = key?.let { prefs.getString("layout2_$it", null) }
        val selected = read(raw, rev)
        val epoch = ++serial
        current = path?.let { Binding(it, key, rev, selected, epoch) }
        evidence = null
        needsReconfirmation = key != null && selected == PackingChoice.AUTO &&
            (if (raw == null) prefs.contains("packing_$key") && !prefs.getBoolean("auto_$key", false)
             else raw.substringBefore('|') != rev && !raw.endsWith("|AUTO"))
        val default = prefs.getBoolean(SWAP_KEY, false)
        swapTopBottomEyes = key?.let { prefs.getBoolean(it, default) } ?: default
        swapEyesSelected = swapTopBottomEyes
        confirmedRevision++
        return epoch
    }

    suspend fun resolveRevision(context: Context, path: String, epoch: Long) {
        val rev = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { revision(path) } ?: return
        val owner = current?.takeIf { it.path == path && it.epoch == epoch } ?: return
        val key = owner.key ?: return
        current = owner.copy(revision = rev)
        if (owner.edited) {
            selectPacking(context, owner.choice)
            return
        }
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("layout2_$key", null)
        current = owner.copy(revision = rev, choice = read(raw, rev))
        if (raw != null) needsReconfirmation = raw.substringBefore('|') != rev && !raw.endsWith("|AUTO")
        confirmedRevision++
    }

    fun unbind(context: Context, epoch: Long) {
        if (current?.epoch == epoch) bindTitle(context, null)
    }

    fun setSwapEyes(context: Context, enabled: Boolean) {
        load(context)
        swapTopBottomEyes = enabled
        swapEyesSelected = enabled
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(titleKey ?: SWAP_KEY, enabled).apply()
    }

    private var loaded = false
    var choice by mutableStateOf(StereoModeChoice.AUTO)
        private set

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        swapTopBottomEyes = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(SWAP_KEY, false)
        swapEyesSelected = swapTopBottomEyes
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = StereoModeChoice.fromStored(prefs.getString(KEY, null))
        choice = if (old == StereoModeChoice.OFF) old else StereoModeChoice.AUTO
    }

    fun set(context: Context, value: StereoModeChoice) {
        loaded = true
        choice = value
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, value.stored).apply()
    }
}
