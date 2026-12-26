package com.sole.cinevault.glasses.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureNoteTest {
    private fun note(connected: Boolean = true, open: Boolean = true, access: FilmAccess? = FilmAccess.ALLOWED, full: Boolean = true,
                     limit: PictureLimit = PictureLimit.NONE, ready: Boolean = true) = captureNote(connected, open, access, full, limit, ready)

    @Test fun aCompleteCaptureNeedsNoNote() { assertNull(note()); assertNull(note(full = false)) }

    @Test fun everyRefusalNamesItsReason() {
        assertTrue(note(connected = false)!!.contains("Connect")); assertTrue(note(open = false)!!.contains("Open a film"))
        assertTrue(note(access = FilmAccess.NOT_IN_LIBRARY, ready = false)!!.contains("library"))
        assertTrue(note(access = FilmAccess.PRIVATE, ready = false)!!.contains("private"))
        assertTrue(note(full = false, limit = PictureLimit.HDR, ready = false)!!.contains("HDR"))
        assertEquals("Waiting for the picture on the glasses.", note(access = null, ready = false))
    }

    @Test fun aBlackFilmIsAnnouncedBeforeRecording() {
        assertTrue(note(limit = PictureLimit.HDR)!!.contains("black")); assertTrue(note(limit = PictureLimit.PROTECTED)!!.contains("black"))
    }
}
