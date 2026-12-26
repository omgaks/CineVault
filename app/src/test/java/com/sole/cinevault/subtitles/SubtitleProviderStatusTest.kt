package com.sole.cinevault.subtitles

import org.junit.Assert.assertEquals
import org.junit.Test

/** WP12: missing key, refused key, busy, provider error and genuine no-result stay distinct. */
class SubtitleProviderStatusTest {
    @Test fun outcomesAreClassifiedFromCodeAndDetail() {
        assertEquals(ProviderOutcome.KeyMissing, providerOutcome(0, SUBTITLE_KEY_MISSING))
        assertEquals(ProviderOutcome.KeyRefused, providerOutcome(403, "You cannot consume this service"))
        assertEquals(ProviderOutcome.KeyRefused, providerOutcome(401, "HTTP 401"))
        assertEquals(ProviderOutcome.Busy, providerOutcome(429, "HTTP 429"))
        assertEquals(ProviderOutcome.Failed(503), providerOutcome(503, "HTTP 503"))
        assertEquals(ProviderOutcome.Failed(0), providerOutcome(0, "timeout"))
    }

    @Test fun emptySuccessIsNoResultsNotAnError() {
        assertEquals(ProviderOutcome.NoResults, providerOutcome(SubtitleSearchListResult.Success(emptyList())))
        assertEquals(ProviderOutcome.NoResults, providerOutcome(SubtitleSearchListResult.NoResults))
    }

    @Test fun bothEmptyIsAPlainNoResult() {
        assertEquals("No subtitles found for this search",
            subtitleSearchStatus(ProviderOutcome.NoResults, ProviderOutcome.NoResults))
    }

    @Test fun eachProviderIsDescribedSeparately() {
        assertEquals("OpenSubtitles isn't set up in this build (no API key); SubDL isn't set up in this build (no API key)",
            subtitleSearchStatus(ProviderOutcome.KeyMissing, ProviderOutcome.KeyMissing))
        assertEquals("OpenSubtitles refused this build's API key; SubDL found no results",
            subtitleSearchStatus(ProviderOutcome.KeyRefused, ProviderOutcome.NoResults))
        assertEquals("OpenSubtitles found no results; SubDL had a server error (HTTP 502)",
            subtitleSearchStatus(ProviderOutcome.NoResults, ProviderOutcome.Failed(502)))
        assertEquals("OpenSubtitles couldn't be reached; SubDL is busy, try again shortly",
            subtitleSearchStatus(ProviderOutcome.Failed(0), ProviderOutcome.Busy))
    }
}
