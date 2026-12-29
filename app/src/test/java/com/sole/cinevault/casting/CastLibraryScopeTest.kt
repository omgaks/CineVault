package com.sole.cinevault.casting

import com.sole.cinevault.network.ShareableLibraryItem
import org.junit.Assert.assertEquals
import org.junit.Test

class CastLibraryScopeTest {
    private val items = listOf(
        ShareableLibraryItem("a", "/a.mp4", "movies", false),
        ShareableLibraryItem("b", "/b.mp4", "movies", false),
        ShareableLibraryItem("c", "/c.mp4", "series", false),
        ShareableLibraryItem("secret", "/secret.mp4", "movies", true),
    )

    private fun ids(selection: CastLibrarySelection) =
        filterCastLibrary(items, selection).map { it.id }

    @Test fun entireLibraryExcludesSecret() {
        assertEquals(listOf("a", "b", "c"), ids(CastLibrarySelection(CastLibraryScope.ENTIRE_LIBRARY)))
    }

    @Test fun currentMovieOnly() {
        assertEquals(listOf("b"), ids(CastLibrarySelection(CastLibraryScope.CURRENT_MOVIE, currentMediaId = "b")))
        assertEquals(emptyList<String>(), ids(CastLibrarySelection(CastLibraryScope.CURRENT_MOVIE, currentMediaId = "secret")))
        assertEquals(emptyList<String>(), ids(CastLibrarySelection(CastLibraryScope.CURRENT_MOVIE)))
    }

    @Test fun selectedMoviesExcludeSecret() {
        assertEquals(listOf("a", "c"), ids(CastLibrarySelection(CastLibraryScope.SELECTED_MOVIES, mediaIds = setOf("a", "c", "secret"))))
        assertEquals(emptyList<String>(), ids(CastLibrarySelection(CastLibraryScope.SELECTED_MOVIES)))
    }

    @Test fun selectedFoldersExcludeSecret() {
        assertEquals(listOf("a", "b"), ids(CastLibrarySelection(CastLibraryScope.SELECTED_FOLDERS, folderIds = setOf("movies"))))
        assertEquals(emptyList<String>(), ids(CastLibrarySelection(CastLibraryScope.SELECTED_FOLDERS)))
    }
}
