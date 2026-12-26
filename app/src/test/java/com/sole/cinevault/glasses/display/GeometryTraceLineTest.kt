package com.sole.cinevault.glasses.display

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WP1 evidence line: window, per-eye viewport and what is duplicated, nothing identifying. */
class GeometryTraceLineTest {
    @Test fun dualEyeWindowReportsHalfWidthEyes() {
        val line = geometryTraceLine(3840, 1080, dual = true, film = true, projected = false, packed = true,
            nativeStereo = true, fullFrameFilm = true, video = "NATIVE_STEREO", ui = "DUPLICATED_MONO",
            eyeSplit = false, stereoCursor = true, controls = false, scale = 1f)
        assertEquals("geometry window=3840x1080 eye=1920x1080 dual=true film=true projected=false packed=true " +
            "nativeStereo=true fullFrameFilm=true video=NATIVE_STEREO ui=DUPLICATED_MONO uiDuplicated=false " +
            "haloPerEye=true controls=false scale=1.00", line)
    }

    @Test fun flatWindowUsesTheWholeWidth() {
        val line = geometryTraceLine(1920, 1080, dual = false, film = false, projected = false, packed = false,
            nativeStereo = false, fullFrameFilm = false, video = "SINGLE_FRAME", ui = "SINGLE_FRAME",
            eyeSplit = false, stereoCursor = false, controls = true, scale = 0.92f)
        assertTrue(line.contains("eye=1920x1080"))
        assertTrue(line.endsWith("scale=0.92"))
    }
}
