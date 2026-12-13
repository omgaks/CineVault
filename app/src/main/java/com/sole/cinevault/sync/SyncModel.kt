package com.sole.cinevault.sync

import com.google.gson.Gson
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** One remembered item. A deleted item stays as a "tombstone" so it does not come back from another device. */
data class SyncEntry(val stamp: Long, val deleted: Boolean, val value: String)

/** Everything one device knows, grouped into named spaces such as "history@main" or "profiles". */
data class SyncPackage(
    val version: Int = 1,
    val device: String = "",
    val created: Long = 0L,
    val spaces: Map<String, Map<String, SyncEntry>> = emptyMap()
)

/** Pure merge rules, shared by the backup file, folder sync and Wi-Fi pairing. */
object SyncMerge {
    /** Watch positions keep the furthest point reached; everything else keeps the newest change. */
    private fun furthestWins(space: String) = space.startsWith("pos@")

    fun mergeEntry(space: String, local: SyncEntry?, remote: SyncEntry?): SyncEntry? {
        if (local == null) return remote
        if (remote == null) return local
        if (furthestWins(space) && !local.deleted && !remote.deleted) {
            val l = local.value.toLongOrNull() ?: 0L
            val r = remote.value.toLongOrNull() ?: 0L
            val winner = if (r > l) remote else local
            return winner.copy(stamp = maxOf(local.stamp, remote.stamp))
        }
        return if (remote.stamp > local.stamp) remote else local
    }

    fun mergeSpace(space: String, local: Map<String, SyncEntry>, remote: Map<String, SyncEntry>): Map<String, SyncEntry> {
        val out = LinkedHashMap<String, SyncEntry>()
        (local.keys + remote.keys).forEach { k ->
            mergeEntry(space, local[k], remote[k])?.let { out[k] = it }
        }
        return out
    }

    fun merge(local: SyncPackage, remote: SyncPackage): SyncPackage {
        val names = local.spaces.keys + remote.spaces.keys
        return local.copy(
            created = maxOf(local.created, remote.created),
            spaces = names.associateWith { mergeSpace(it, local.spaces[it].orEmpty(), remote.spaces[it].orEmpty()) }
        )
    }

    /** "Replace" import: the package is the truth. Anything only this device has is marked deleted. */
    fun replaceWith(local: SyncPackage, remote: SyncPackage, now: Long): SyncPackage {
        val names = local.spaces.keys + remote.spaces.keys
        return remote.copy(
            spaces = names.associateWith { name ->
                val r = remote.spaces[name].orEmpty()
                val l = local.spaces[name].orEmpty()
                val out = LinkedHashMap(r)
                l.forEach { (k, e) -> if (k !in r && !e.deleted) out[k] = SyncEntry(now, true, "") }
                out
            }
        )
    }
}

class WrongPassphraseException : Exception("Wrong passphrase or damaged file")

/** Passphrase-protected container: "CVS1" + salt + iv + AES-256-GCM(gzip(json)). */
object SyncCodec {
    private val MAGIC = byteArrayOf('C'.code.toByte(), 'V'.code.toByte(), 'S'.code.toByte(), '1'.code.toByte())
    private const val ITERATIONS = 150_000
    private val gson = Gson()

    private fun key(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, 256)
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded, "AES")
    }

    fun encode(pkg: SyncPackage, passphrase: String): ByteArray {
        val rng = SecureRandom()
        val salt = ByteArray(16).also(rng::nextBytes)
        val iv = ByteArray(12).also(rng::nextBytes)
        val plain = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write(gson.toJson(pkg).toByteArray(Charsets.UTF_8)) }
        }.toByteArray()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(passphrase, salt), GCMParameterSpec(128, iv))
        return MAGIC + salt + iv + cipher.doFinal(plain)
    }

    fun decode(bytes: ByteArray, passphrase: String): SyncPackage {
        if (bytes.size < MAGIC.size + 16 + 12 + 16 || !bytes.copyOfRange(0, 4).contentEquals(MAGIC)) {
            throw WrongPassphraseException()
        }
        val salt = bytes.copyOfRange(4, 20)
        val iv = bytes.copyOfRange(20, 32)
        val body = bytes.copyOfRange(32, bytes.size)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(passphrase, salt), GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(body)
            val json = GZIPInputStream(ByteArrayInputStream(plain)).use { it.readBytes() }.toString(Charsets.UTF_8)
            gson.fromJson(json, SyncPackage::class.java) ?: throw WrongPassphraseException()
        } catch (e: AEADBadTagException) {
            throw WrongPassphraseException()
        } catch (e: java.security.GeneralSecurityException) {
            throw WrongPassphraseException()
        }
    }
}

/** Keeps a time for each item without hooking every place the app saves something. */
object SyncBook {
    /**
     * Compares what is stored on this device now with what was seen last time.
     * A changed or new item gets a fresh time; an item that disappeared becomes a tombstone,
     * but only when its absence means something ([mayTombstone]), for example not when the
     * file simply is not on this device.
     */
    fun refresh(
        book: Map<String, SyncEntry>,
        current: Map<String, String>,
        now: Long,
        mayTombstone: (String) -> Boolean,
        stampOf: ((String, String) -> Long)? = null
    ): Map<String, SyncEntry> {
        val out = LinkedHashMap<String, SyncEntry>()
        current.forEach { (k, v) ->
            val old = book[k]
            out[k] = if (old != null && !old.deleted && old.value == v) old
            else SyncEntry(stampOf?.invoke(k, v) ?: now, false, v)
        }
        book.forEach { (k, e) ->
            if (k in current) return@forEach
            out[k] = when {
                e.deleted -> e
                mayTombstone(k) -> SyncEntry(now, true, "")
                else -> e
            }
        }
        return out
    }
}
