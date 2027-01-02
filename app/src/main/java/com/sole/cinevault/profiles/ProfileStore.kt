package com.sole.cinevault.profiles

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Adults can open everything. Kids profiles get the restricted app (Stage 2). */
enum class ProfileKind { ADULT, KIDS }

data class Profile(
    val id: String,
    val name: String,
    val kind: ProfileKind = ProfileKind.ADULT,
    val pinSalt: String = "",
    val pinHash: String = "",
    val biometric: Boolean = false,
    val avatar: String = "",
    val recSalt: String = "",
    val recHash: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    val hasPin: Boolean get() = pinHash.isNotEmpty()
}

/** The first profile. It keeps using every file the app already had, so nothing is migrated. */
const val MAIN_PROFILE_ID = "main"

/** Pure helpers, kept free of Android so they can be unit tested. */
object ProfileLogic {
    /** The default profile keeps the original storage name; others get their own copy. */
    fun scopedName(base: String, profileId: String): String =
        if (profileId.isEmpty() || profileId == MAIN_PROFILE_ID) base else "${base}__$profileId"

    fun hashPin(pin: String, saltHex: String): String {
        val spec = PBEKeySpec(pin.toCharArray(), hexToBytes(saltHex), 12_000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        return bytesToHex(bytes)
    }

    fun newSalt(): String = bytesToHex(ByteArray(16).also { SecureRandom().nextBytes(it) })

    fun verifyPin(pin: String, saltHex: String, expectedHash: String): Boolean {
        if (expectedHash.isEmpty()) return false
        val actual = hashPin(pin, saltHex)
        return MessageDigest.isEqual(actual.toByteArray(), expectedHash.toByteArray())
    }

    fun isValidPin(pin: String): Boolean = pin.length in 4..8 && pin.all { it.isDigit() }

    fun sanitizeName(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").take(24).trim()

    fun encode(profiles: List<Profile>): String {
        val arr = JSONArray()
        profiles.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("name", it.name).put("kind", it.kind.name)
                    .put("salt", it.pinSalt).put("hash", it.pinHash)
                    .put("bio", it.biometric).put("avatar", it.avatar).put("rsalt", it.recSalt).put("rhash", it.recHash).put("created", it.createdAt).put("updated", it.updatedAt)
            )
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<Profile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id")
                if (id.isBlank()) return@mapNotNull null
                Profile(
                    id = id,
                    name = o.optString("name"),
                    kind = runCatching { ProfileKind.valueOf(o.optString("kind")) }.getOrDefault(ProfileKind.ADULT),
                    pinSalt = o.optString("salt"),
                    pinHash = o.optString("hash"),
                    biometric = o.optBoolean("bio", false),
                    avatar = o.optString("avatar"),
                    recSalt = o.optString("rsalt"),
                    recHash = o.optString("rhash"),
                    createdAt = o.optLong("created", 0L),
                    updatedAt = o.optLong("updated", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun bytesToHex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun hexToBytes(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}

/**
 * Profiles live only on this device. The active profile decides which copy of the
 * per-person data (history, favourites, positions, per-film settings) the app reads.
 */
object ProfileStore {
    private const val PREFS = "cinevault_profiles"
    private const val KEY_LIST = "list"
    private const val KEY_ACTIVE = "active"

    // In-memory only. A switch away and back invalidates a sharing grant even between HTTP reads.
    @Volatile internal var receiverProfileRevision = 0L
        private set
    @Volatile private var activeId: String = MAIN_PROFILE_ID
    @Volatile private var loaded = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Creates the first profile (adopting the existing name and data) on first run after the update. */
    fun ensureInitialised(context: Context, existingName: String) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val p = prefs(context)
            var list = ProfileLogic.decode(p.getString(KEY_LIST, null))
            if (list.none { it.id == MAIN_PROFILE_ID }) {
                val now = System.currentTimeMillis()
                list = listOf(
                    Profile(MAIN_PROFILE_ID, ProfileLogic.sanitizeName(existingName).ifBlank { "Me" }, createdAt = now, updatedAt = now)
                ) + list
                p.edit().putString(KEY_LIST, ProfileLogic.encode(list)).apply()
            }
            val saved = p.getString(KEY_ACTIVE, MAIN_PROFILE_ID) ?: MAIN_PROFILE_ID
            activeId = if (list.any { it.id == saved }) saved else MAIN_PROFILE_ID
            loaded = true
        }
    }

    fun profiles(context: Context): List<Profile> {
        ensureInitialised(context, "")
        return ProfileLogic.decode(prefs(context).getString(KEY_LIST, null))
    }

    fun activeProfileId(): String = activeId

    fun active(context: Context): Profile =
        profiles(context).firstOrNull { it.id == activeId } ?: profiles(context).first()

    /** Name for a per-profile SharedPreferences file or database. */
    fun scoped(base: String): String = ProfileLogic.scopedName(base, activeId)

    fun prefsFor(context: Context, base: String): SharedPreferences =
        context.applicationContext.getSharedPreferences(scoped(base), Context.MODE_PRIVATE)

    private fun save(context: Context, list: List<Profile>) {
        prefs(context).edit().putString(KEY_LIST, ProfileLogic.encode(list)).apply()
    }

    fun add(context: Context, name: String, kind: ProfileKind, avatar: String = ""): Profile {
        val list = profiles(context)
        val now = System.currentTimeMillis()
        val clean = ProfileLogic.sanitizeName(name).ifBlank { if (kind == ProfileKind.KIDS) "Kids" else "Profile" }
        val p = Profile(id = "p" + java.lang.Long.toString(now, 36), name = clean, kind = kind, avatar = avatar, createdAt = now, updatedAt = now)
        save(context, list + p)
        return p
    }

    fun update(context: Context, profile: Profile) {
        val now = System.currentTimeMillis()
        save(context, profiles(context).map { if (it.id == profile.id) profile.copy(updatedAt = now) else it })
    }

    fun rename(context: Context, id: String, name: String) {
        val clean = ProfileLogic.sanitizeName(name)
        if (clean.isBlank()) return
        profiles(context).firstOrNull { it.id == id }?.let { update(context, it.copy(name = clean)) }
    }

    /** Sets or removes a PIN. A new PIN returns a one-time recovery code to show the person. */
    fun setPin(context: Context, id: String, pin: String?, biometric: Boolean): String? {
        val p = profiles(context).firstOrNull { it.id == id } ?: return null
        if (pin == null) {
            update(context, p.copy(pinSalt = "", pinHash = "", biometric = false, recSalt = "", recHash = ""))
            return null
        }
        val salt = ProfileLogic.newSalt()
        val code = ParentalLogic.newRecoveryCode()
        val recSalt = ProfileLogic.newSalt()
        update(
            context,
            p.copy(
                pinSalt = salt, pinHash = ProfileLogic.hashPin(pin, salt), biometric = biometric,
                recSalt = recSalt, recHash = ProfileLogic.hashPin(ParentalLogic.normaliseRecovery(code), recSalt)
            )
        )
        return code
    }

    /** A correct recovery code removes the PIN so the owner can set a new one. */
    fun recoverWithCode(context: Context, id: String, code: String): Boolean {
        val p = profiles(context).firstOrNull { it.id == id } ?: return false
        if (p.recHash.isEmpty()) return false
        if (!ProfileLogic.verifyPin(ParentalLogic.normaliseRecovery(code), p.recSalt, p.recHash)) return false
        update(context, p.copy(pinSalt = "", pinHash = "", biometric = false, recSalt = "", recHash = ""))
        return true
    }

    /** Adult profiles that still have no PIN (needed before a Kids profile can exist). */
    fun adultsWithoutPin(context: Context): List<Profile> =
        profiles(context).filter { it.kind == ProfileKind.ADULT && !it.hasPin }

    fun checkPin(context: Context, id: String, pin: String): Boolean {
        val p = profiles(context).firstOrNull { it.id == id } ?: return false
        return ProfileLogic.verifyPin(pin, p.pinSalt, p.pinHash)
    }

    /** Used by sync: writes a profile exactly as received, keeping its own timestamp. */
    fun upsertRaw(context: Context, profile: Profile) {
        val list = profiles(context)
        save(context, if (list.any { it.id == profile.id }) list.map { if (it.id == profile.id) profile else it } else list + profile)
    }

    /** The first profile can never be deleted. Returns false when nothing was removed. */
    fun delete(context: Context, id: String): Boolean {
        if (id == MAIN_PROFILE_ID) return false
        val list = profiles(context)
        if (list.none { it.id == id }) return false
        save(context, list.filterNot { it.id == id })
        if (activeId == id) setActive(context, MAIN_PROFILE_ID)
        ProfileDataCleanup.deleteFor(context, id)
        return true
    }

    fun setActive(context: Context, id: String) {
        if (profiles(context).none { it.id == id }) return
        if (activeId != id) receiverProfileRevision++
        activeId = id
        prefs(context).edit().putString(KEY_ACTIVE, id).apply()
        com.sole.cinevault.library.PlaybackProgressCache.reset()
    }

    /** Once a Kids profile exists, adults are asked for a PIN or fingerprint when they pick their profile. */
    fun hasKidsProfile(context: Context): Boolean = profiles(context).any { it.kind == ProfileKind.KIDS }

    /** True when the app should show the "Who's watching?" screen before the library. */
    fun needsPicker(context: Context): Boolean {
        val list = profiles(context)
        return list.size > 1 || list.any { it.hasPin }
    }

}
