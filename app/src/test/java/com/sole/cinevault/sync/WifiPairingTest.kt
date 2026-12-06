package com.sole.cinevault.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

class WifiPairingTest {
    @Test
    fun messagesOnlyOpenWithTheRightKey() {
        val key = PairCrypto.newKey()
        val sealed = PairCrypto.seal(PairMessage("pair", "id1", "Tablet"), key)
        val opened = PairCrypto.open(sealed, key)
        assertNotNull(opened)
        assertEquals("Tablet", opened!!.name)
        assertNull(PairCrypto.open(sealed, PairCrypto.newKey()))
        assertNull(PairCrypto.open(byteArrayOf(1, 2, 3), key))
    }

    @Test
    fun syncMessageCarriesAPackage() {
        val key = PairCrypto.newKey()
        val pkg = SyncPackage(device = "d", spaces = mapOf("fav@main" to mapOf("a.mkv" to SyncEntry(3, false, "1"))))
        val opened = PairCrypto.open(PairCrypto.seal(PairMessage("sync", "x", "n", pkg), key), key)!!
        assertEquals(pkg, opened.pkg)
    }

    @Test
    fun inviteTextRoundTripsAndRejectsJunk() {
        val key = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32) { it.toByte() })
        val invite = PairInvite("192.168.1.20", 40123, key, "device-1", "Ash's tablet & TV")
        assertEquals(invite, PairInviteCodec.decode(PairInviteCodec.encode(invite)))
        assertNull(PairInviteCodec.decode("hello"))
        assertNull(PairInviteCodec.decode("cinevault-pair:1?h=1.2.3.4&p=99999&k=$key&d=x"))
        assertNull(PairInviteCodec.decode("cinevault-pair:1?h=1.2.3.4&p=80&k=short&d=x"))
    }
}
