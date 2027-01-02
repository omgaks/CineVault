package com.sole.cinevault.casting

import com.sole.cinevault.network.CineVaultDirectMedia
import com.google.android.gms.cast.MediaStatus
import com.sole.cinevault.casting.CastConfirmationGate.Action
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CastStartBoundaryTest {
    @get:Rule val temp = TemporaryFolder()
    private fun movie(name: String, folder: String): CineVaultDirectMedia {
        val file = temp.newFile(name)
        return CineVaultDirectMedia(castFileId(file.absolutePath), name, file, folder)
    }

    @Test fun pausedRequestsRejectUnrelatedOrPrematurePlayingCallbacks() {
        val paused = CastConfirmationGate(false)
        assertEquals(Action.WAIT, paused.inspect(false, MediaStatus.PLAYER_STATE_PLAYING, 0))
        assertEquals(Action.PAUSE, paused.inspect(true, MediaStatus.PLAYER_STATE_PLAYING, 0))
        assertEquals(Action.WAIT, paused.inspect(true, MediaStatus.PLAYER_STATE_PLAYING, 0))
        assertEquals(Action.PAUSED, paused.inspect(true, MediaStatus.PLAYER_STATE_PAUSED, 0))
        val playing = CastConfirmationGate(true)
        assertEquals(Action.WAIT, playing.inspect(true, MediaStatus.PLAYER_STATE_PAUSED, 0))
        assertEquals(Action.WAIT, playing.inspect(true, MediaStatus.PLAYER_STATE_BUFFERING, 0))
        assertEquals(Action.PLAYING, playing.inspect(true, MediaStatus.PLAYER_STATE_PLAYING, 0))
        assertEquals(Action.FAIL, playing.inspect(true, MediaStatus.PLAYER_STATE_IDLE, MediaStatus.IDLE_REASON_ERROR))
        assertEquals(Action.WAIT, playing.inspect(true, MediaStatus.PLAYER_STATE_IDLE, MediaStatus.IDLE_REASON_FINISHED))
    }

    @Test fun mixedCasePathsAndConflictingIdentifiersCannotSubstituteCurrentMovie() {
        val a = movie("One.mp4", "A")
        val b = movie("two.mp4", "B")
        assertNotEquals(a.id, castFileId(a.file.absolutePath.lowercase()))
        assertEquals(a.id, castFileId(a.file.absolutePath))
        assertTrue(a.id.matches(Regex("[a-f0-9]{64}")))
        for (conflict in listOf(b.copy(id = a.id), a.copy(folderId = "B"), a.copy(isVaultOrSecret = true))) {
            for (items in listOf(listOf(a, conflict), listOf(conflict, a))) {
                assertNull(prepareCastStartRequest(items, a.file.absolutePath, 0, true,
                    CastLibraryScope.ENTIRE_LIBRARY, emptySet(), emptySet()))
            }
        }
    }

    @Test fun allScopesRequireCurrentMovieAndPreservePausedIntent() {
        val a = movie("one.mp4", "A")
        val b = movie("two.mp4", "B")
        val hidden = movie("secret.mp4", "A").copy(isVaultOrSecret = true)
        val unsupported = movie("other.txt", "A")
        val items = listOf(a, b, hidden)
        fun request(scope: CastLibraryScope, ids: Set<String>, folders: Set<String>) =
            prepareCastStartRequest(items, a.file.absolutePath, 8000, false, scope, ids, folders)
        for (scope in CastLibraryScope.values()) {
            val grant = requireNotNull(request(scope, setOf(a.id, hidden.id), setOf("A")))
            assertFalse(grant.autoplay)
            assertEquals(8000L, grant.positionMs)
            assertEquals(a.id, grant.mediaId)
            assertEquals(if (scope == CastLibraryScope.ENTIRE_LIBRARY) listOf(a,b) else listOf(a), grant.plan.media)
            if (scope == CastLibraryScope.SELECTED_MOVIES || scope == CastLibraryScope.SELECTED_FOLDERS) {
                assertNull(request(scope, emptySet(), emptySet()))
                assertNull(request(scope, setOf(b.id), setOf("B")))
            }
        }
        for (path in listOf("", hidden.file.absolutePath, unsupported.file.absolutePath, "/missing")) {
            assertNull(prepareCastStartRequest(items + unsupported, path, 0, true,
                CastLibraryScope.ENTIRE_LIBRARY, emptySet(), emptySet()))
        }
    }

    @Test fun changingPrivacyAndFailedPreferencesAreCheckedOnEveryRead() {
        val a = movie("One.mp4", "A")
        var paths = emptySet<String>()
        var folders = emptySet<String>()
        val live = CastLivePrivacy({ paths }, { folders })
        assertTrue(live.permits(a))
        assertFalse(live.permits(a.copy(folderId = "restricted:locked")))
        assertFalse(live.permits(a.copy(isVaultOrSecret = true)))
        paths = setOf(a.file.canonicalPath)
        assertFalse(live.permits(a))
        paths = setOf("leaf::one.mp4")
        assertFalse(live.permits(a))
        paths = emptySet()
        folders = setOf(a.file.parentFile!!.absolutePath)
        assertFalse(live.permits(a))
        assertFalse(CastLivePrivacy({ error("unavailable") }, { emptySet() }).permits(a))
    }
}
