package com.sole.cinevault.casting

import com.sole.cinevault.network.CineVaultDirectMedia
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CastSelectionPlanTest {
    @get:Rule val temp = TemporaryFolder()

    private fun catalogue(): List<CineVaultDirectMedia> {
        val file = temp.newFile("movie.mp4")
        return listOf(
            CineVaultDirectMedia("a", "A", file, "movies"),
            CineVaultDirectMedia("b", "B", file, "series"),
            CineVaultDirectMedia("secret", "Secret", file, "movies", isVaultOrSecret = true),
            CineVaultDirectMedia("missing", "Missing", File(temp.root, "missing.mp4"), "movies"),
            CineVaultDirectMedia("invalid/id", "Invalid", file, "movies"),
            CineVaultDirectMedia("a", "Duplicate", file, "movies"),
        )
    }

    @Test fun entireLibraryExcludesRestrictedMissingInvalidAndDuplicate() {
        val plan = planCastSelection(catalogue(), CastLibrarySelection(CastLibraryScope.ENTIRE_LIBRARY))
        assertEquals(listOf("a", "b"), plan?.media?.map { it.id })
    }

    @Test fun currentMovieMustBeEligible() {
        val items = catalogue()
        assertEquals(listOf("a"), planCastSelection(items, CastLibrarySelection(CastLibraryScope.CURRENT_MOVIE, currentMediaId = "a"))?.media?.map { it.id })
        for (id in listOf(null, "secret", "missing", "unknown")) {
            assertNull(planCastSelection(items, CastLibrarySelection(CastLibraryScope.CURRENT_MOVIE, currentMediaId = id)))
        }
    }

    @Test fun selectedScopesNeverExpandWhenEmpty() {
        val items = catalogue()
        assertNull(planCastSelection(items, CastLibrarySelection(CastLibraryScope.SELECTED_MOVIES)))
        assertNull(planCastSelection(items, CastLibrarySelection(CastLibraryScope.SELECTED_FOLDERS)))
        assertNull(planCastSelection(emptyList(), CastLibrarySelection(CastLibraryScope.ENTIRE_LIBRARY)))
        assertEquals(listOf("b"), planCastSelection(items, CastLibrarySelection(CastLibraryScope.SELECTED_MOVIES, mediaIds = setOf("b", "secret")))?.media?.map { it.id })
        assertEquals(listOf("a"), planCastSelection(items, CastLibrarySelection(CastLibraryScope.SELECTED_FOLDERS, folderIds = setOf("movies")))?.media?.map { it.id })
    }

    @Test fun selectionIsSnapshotted() {
        val ids = mutableSetOf("a")
        val plan = planCastSelection(catalogue(), CastLibrarySelection(CastLibraryScope.SELECTED_MOVIES, mediaIds = ids))
        ids.add("b")
        assertEquals(setOf("a"), plan?.selection?.mediaIds)
    }
}
