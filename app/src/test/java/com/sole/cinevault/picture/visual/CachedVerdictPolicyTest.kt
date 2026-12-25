package com.sole.cinevault.picture.visual

import com.sole.cinevault.picture.PictureConfidence
import com.sole.cinevault.picture.PictureContent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** B11-04: b10 T2 replayed an inconclusive result on every open; weak results now expire. */
class CachedVerdictPolicyTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day
    private fun verdict(content: PictureContent?, confidence: PictureConfidence) =
        VisualVerdict(content, confidence, 6, 0, emptyMap(), "test")

    @Test
    fun reliableResultsAreKeptIndefinitely() {
        assertTrue(cachedVerdictUsable(verdict(PictureContent.FILM, PictureConfidence.MEDIUM), now - 60 * day, now))
        assertTrue(cachedVerdictUsable(verdict(PictureContent.ANIME, PictureConfidence.HIGH), 0L, now))
    }

    @Test
    fun inconclusiveResultsExpireAfterThreeDays() {
        val inconclusive = verdict(null, PictureConfidence.LOW)
        assertTrue(cachedVerdictUsable(inconclusive, now - 2 * day, now))
        assertFalse(cachedVerdictUsable(inconclusive, now - 3 * day, now))
    }

    @Test
    fun lowConfidenceCategoriesAlsoExpire() {
        val weak = verdict(PictureContent.FILM, PictureConfidence.LOW)
        assertTrue(cachedVerdictUsable(weak, now - day, now))
        assertFalse(cachedVerdictUsable(weak, now - 4 * day, now))
    }

    @Test
    fun weakEntriesWithoutASaveTimeAreNotTrusted() =
        // Older-format entries carry no time: a weak one is looked at again.
        assertFalse(cachedVerdictUsable(verdict(null, PictureConfidence.LOW), 0L, now))

    @Test
    fun aClockThatMovedBackwardsDoesNotKeepAWeakResultForever() =
        assertFalse(cachedVerdictUsable(verdict(null, PictureConfidence.LOW), now + day, now))
}
