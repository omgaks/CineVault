package com.sole.cinevault.sync

import com.google.gson.Gson
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PairedDeviceStoreCodecTest {
    private val id = "ab120034-462b-44e1-8304-137289730abc"
    private val key = Base64.getUrlEncoder().withoutPadding().encodeToString(PairCrypto.newKey())
    private val legacy = """{"a":"$id","b":"Tablet","c":"$key"}"""
    private val device = PairedDevice(id, "Tablet", key)

    @Test fun oldReleaseRowReachesDiscoveryWithTheOriginalIdentityAndKey() {
        val paired = PairedDeviceStoreCodec.decode("[$legacy]")
        assertEquals("ab120034", paired.single().id.take(8))
        assertTrue(paired.single() == device)
        val encoded = PairedDeviceStoreCodec.encode(paired)
        assertTrue(encoded.contains("\"keyB64\""))
        assertTrue(PairedDeviceStoreCodec.decode(encoded).single() == device)
    }

    @Test fun corruptNeighborsCannotCrashDiscoveryOrDiscardValidPeers() {
        val second = device.copy(id = "cd340056" + id.drop(8))
        val json = """[null,{},false,$legacy,{"id":null,"name":"x","keyB64":"$key"},
            {"id":123,"name":"x","keyB64":"$key"},${Gson().toJson(second)}]"""
        val paired = PairedDeviceStoreCodec.decode(json)
        assertEquals(listOf("ab120034", "cd340056"), paired.map { it.id.take(8) })
        assertTrue(paired.last() == second)
    }

    @Test fun paddedKeysNormalizeBeforeTheNextWrite() {
        val padded = legacy.replace(key, "$key=")
        assertTrue(PairedDeviceStoreCodec.decode("[$padded]").single() == device)
        assertTrue(PairedDeviceStoreCodec.decode("[${legacy.replace(key, "$key==")}]").isEmpty())
    }

    @Test fun unreadableCiphertextDoesNotAuthorizePeersOrPermitOverwritingTheStore() {
        val failed = PairedDeviceStoreCodec.read { throw SecurityException("bad authentication tag") }
        assertTrue(failed == null)
        assertTrue(failed.orEmpty().isEmpty())
        assertTrue(PairedDeviceStoreCodec.read { "[]" } == emptyList<PairedDevice>())
    }

    @Test(expected = kotlinx.coroutines.CancellationException::class)
    fun cancellationStillPropagates() {
        PairedDeviceStoreCodec.read { throw kotlinx.coroutines.CancellationException("cancelled") }
    }

    @Test fun invalidAndAmbiguousRowsNeverBecomeTrustedDevices() {
        val mixed = legacy.dropLast(1) + ""","id":"$id"}"""
        for (bad in listOf(null, "", "null", "{}", "[", "[null]", "[$mixed]",
            "[${legacy.replace(id, "bad")}]", "[${legacy.replace(key, key.drop(1))}]",
            "[${legacy.replace(key, "!".repeat(43))}]", "[${legacy.replace("\"Tablet\"", "null")}]")) {
            assertTrue(PairedDeviceStoreCodec.decode(bad).isEmpty())
        }
    }
}
