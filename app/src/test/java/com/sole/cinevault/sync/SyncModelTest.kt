package com.sole.cinevault.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SyncModelTest {
    private fun e(stamp: Long, value: String, deleted: Boolean = false) = SyncEntry(stamp, deleted, value)

    @Test
    fun newestChangeWins() {
        val m = SyncMerge.mergeEntry("fav@main", e(1, "a"), e(2, "b"))!!
        assertEquals("b", m.value)
        assertEquals("a", SyncMerge.mergeEntry("fav@main", e(5, "a"), e(2, "b"))!!.value)
    }

    @Test
    fun deletionIsRememberedAndNotBroughtBack() {
        val m = SyncMerge.mergeEntry("fav@main", e(1, "1"), e(3, "", deleted = true))!!
        assertTrue(m.deleted)
        // A newer re-add beats the tombstone.
        assertFalse(SyncMerge.mergeEntry("fav@main", e(4, "1"), e(3, "", deleted = true))!!.deleted)
    }

    @Test
    fun positionsKeepTheFurthestPoint() {
        val m = SyncMerge.mergeEntry("pos@main", e(10, "3000000"), e(20, "1000000"))!!
        assertEquals("3000000", m.value)
        assertEquals(20L, m.stamp)
        assertEquals("5000", SyncMerge.mergeEntry("pos@main", e(10, "100"), e(20, "5000"))!!.value)
    }

    @Test
    fun missingSideKeepsTheOther() {
        assertEquals("x", SyncMerge.mergeEntry("hist@main", null, e(1, "x"))!!.value)
        assertEquals("y", SyncMerge.mergeEntry("hist@main", e(1, "y"), null)!!.value)
        assertNull(SyncMerge.mergeEntry("hist@main", null, null))
    }

    @Test
    fun packagesMergeSpaceBySpace() {
        val a = SyncPackage(spaces = mapOf("fav@main" to mapOf("one.mkv" to e(1, "1"))))
        val b = SyncPackage(spaces = mapOf("fav@main" to mapOf("two.mkv" to e(2, "1")), "pic@main" to mapOf("one.mkv" to e(3, "p"))))
        val m = SyncMerge.merge(a, b)
        assertEquals(setOf("one.mkv", "two.mkv"), m.spaces["fav@main"]!!.keys)
        assertEquals("p", m.spaces["pic@main"]!!["one.mkv"]!!.value)
    }

    @Test
    fun replaceMarksLocalOnlyItemsDeleted() {
        val local = SyncPackage(spaces = mapOf("fav@main" to mapOf("mine.mkv" to e(1, "1"), "both.mkv" to e(1, "1"))))
        val remote = SyncPackage(spaces = mapOf("fav@main" to mapOf("both.mkv" to e(1, "1"))))
        val r = SyncMerge.replaceWith(local, remote, 99)
        assertTrue(r.spaces["fav@main"]!!["mine.mkv"]!!.deleted)
        assertFalse(r.spaces["fav@main"]!!["both.mkv"]!!.deleted)
    }

    @Test
    fun bookStampsChangesAndTombstonesOnlyWhenAbsenceMeansSomething() {
        val book = mapOf("a" to e(1, "1"), "b" to e(1, "2"), "gone" to e(1, "3"))
        val out = SyncBook.refresh(book, mapOf("a" to "1", "b" to "9", "c" to "4"), now = 50, mayTombstone = { it == "gone" })
        assertEquals(1L, out["a"]!!.stamp)       // unchanged keeps its time
        assertEquals(50L, out["b"]!!.stamp)      // changed gets a new time
        assertEquals(50L, out["c"]!!.stamp)      // new
        val absentButNotHere = SyncBook.refresh(mapOf("x" to e(1, "1")), emptyMap(), 50, { false })
        assertFalse(absentButNotHere["x"]!!.deleted)
        assertTrue(out["gone"]!!.deleted)
    }

    @Test
    fun encryptedFileRoundTripsAndRejectsAWrongPassphrase() {
        val pkg = SyncPackage(device = "d", created = 5, spaces = mapOf("fav@main" to mapOf("a.mkv" to e(7, "1"))))
        val bytes = SyncCodec.encode(pkg, "correct horse")
        assertEquals(pkg, SyncCodec.decode(bytes, "correct horse"))
        try {
            SyncCodec.decode(bytes, "wrong one")
            fail("should not decode")
        } catch (_: WrongPassphraseException) {
        }
        try {
            SyncCodec.decode(byteArrayOf(1, 2, 3), "x")
            fail("should not decode")
        } catch (_: WrongPassphraseException) {
        }
    }
}
