package com.sole.cinevault.sync

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser

/** The encrypted preference is the only place where the pre-1982 field names are valid. */
internal object PairedDeviceStoreCodec {
    private val gson = Gson()
    private val current = setOf("id", "name", "keyB64")
    private val legacy = setOf("a", "b", "c")
    private val uuid = Regex("[0-9a-fA-F]{8}-(?:[0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}")
    // PairCrypto stores 32 bytes as unpadded base64url. The final two bits are padding.
    private val encodedKey = Regex("[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]")

    fun validId(id: String?): Boolean = id != null && uuid.matches(id)

    // A failed read cannot authorize a peer or be treated as an empty store on write.
    fun read(load: () -> String?): List<PairedDevice>? {
        val json = try {
            load()
        } catch (_: SecurityException) {
            return null
        } catch (_: java.security.GeneralSecurityException) {
            return null
        } catch (_: java.io.IOException) {
            return null
        } catch (_: ClassCastException) {
            return null
        }
        return decode(json)
    }

    fun encode(devices: List<PairedDevice>): String = gson.toJson(devices)

    fun decode(json: String?): List<PairedDevice> {
        if (json.isNullOrBlank()) return emptyList()
        val root = try {
            JsonParser.parseString(json)
        } catch (_: JsonParseException) {
            return emptyList()
        }
        if (!root.isJsonArray) return emptyList()
        return root.asJsonArray.mapNotNull { element ->
            if (!element.isJsonObject) return@mapNotNull null
            val row = element.asJsonObject
            // Never combine an identity from one schema with a secret from the other.
            when (row.keySet()) {
                current -> row.device("id", "name", "keyB64")
                legacy -> row.device("a", "b", "c")
                else -> null
            }
        }
    }

    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun JsonObject.device(idField: String, nameField: String, keyField: String): PairedDevice? {
        val id = string(idField)?.takeIf(uuid::matches) ?: return null
        val key = string(keyField)?.removeSuffix("=")?.takeIf(encodedKey::matches) ?: return null
        val name = string(nameField) ?: return null
        return PairedDevice(id, name.ifBlank { "Device" }, key)
    }
}
