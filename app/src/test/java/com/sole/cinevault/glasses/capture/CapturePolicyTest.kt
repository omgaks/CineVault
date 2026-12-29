package com.sole.cinevault.glasses.capture

import org.junit.Assert.*
import org.junit.Test

class CapturePolicyTest {
    @org.junit.Test fun encoderMustReturnEveryAcquisitionInOrder() {
        val pts = CapturePts()
        listOf(0L, 34000L, 76000L).forEach(pts::submit)
        pts.accept(0)
        check(runCatching { pts.accept(0) }.isFailure)
        check(runCatching { pts.accept(76000) }.isFailure)
        pts.accept(34000)
        check(!pts.complete())
        pts.accept(76000)
        check(pts.complete())
        check(runCatching { pts.submit(76000) }.isFailure)
    }

    @org.junit.Test fun diagnosticSurvivesObfuscationWithoutMessages() {
        val failure = IllegalStateException("private path", java.io.IOException("secret"))
        failure.stackTrace = arrayOf(StackTraceElement("a", "b", null, 19))
        val report = captureFailureSite(failure)
        check("a.b:19" in report && "IOException" in report && "secret" !in report && "private path" !in report)
    }
    @Test fun captureRejectsHostProtectedRemoteAndUnknownOutput() {
        val allowed = CaptureAccess(true, false, false, true, true, false)
        assertTrue(allowed.eligible)
        assertFalse(allowed.copy(external = false).eligible)
        val host = allowed.copy(external = false)
        assertTrue(host.allowedFor(verifiedHostSurface = true))
        for (blocked in listOf(host.copy(secure = true), host.copy(drm = true), host.copy(local = false),
            host.copy(sdr = false), host.copy(kids = true))) assertFalse(blocked.allowedFor(true))
        assertFalse(allowed.copy(secure = true).eligible)
        assertFalse(allowed.copy(drm = true).eligible)
        assertFalse(allowed.copy(local = false).eligible)
        assertFalse(allowed.copy(sdr = false).eligible)
        assertFalse(allowed.copy(kids = true).eligible)
    }

    @Test fun packedEyesStayEqualWithoutStretchOrUpscaling() {
        assertEquals(listOf(FrameSize(1280,360), FrameSize(1920,540), FrameSize(3840,1080)),
            FrameSize(3840,1080).candidates())
        assertEquals(listOf(FrameSize(960,540)), FrameSize(960,540).candidates())
        assertEquals(FrameSize(1280,720), FrameSize(1920,1080).candidates().first())
        assertTrue(FrameSize(0,0).candidates().isEmpty())
    }

    @Test fun pauseExcludesIdleTimeAndCannotKeepResourcesForever() {
        val clock = CaptureClock()
        assertTrue(clock.tick(5000,true))
        assertTrue(clock.tick(60000,false))
        assertEquals(5000L,clock.elapsed)
        assertTrue(clock.tick(144999,false))
        assertFalse(clock.tick(145000,false))
        val idle = CaptureClock()
        assertTrue(idle.tick(0,true))
        assertFalse(idle.tick(180000,true))
    }
}
