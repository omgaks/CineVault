package com.sole.cinevault.picture

import org.junit.Assert.*
import org.junit.Test

class StereoSurfacePolicyTest {
    @Test fun queuedCleanupCannotTakeNewSurfaceOrResurrectReleasedPlayer() {
        val lease = StereoSurfaceLease()
        val first = Any()
        val next = Any()
        assertTrue(lease.bind(first))
        assertTrue(lease.bind(next))
        assertFalse(lease.unbind(first))
        assertTrue(lease.unbind(next))
        assertFalse(lease.unbind(next))
        assertTrue(lease.bind(first))
        lease.release()
        assertFalse(lease.unbind(first))
        assertFalse(lease.bind(next))
    }

    @Test fun nativeSbsCanReturnToSamePassButSeparateConversionsCannot() {
        assertTrue(reusePicturePass(true, false, false, false))
        assertFalse(reusePicturePass(false, false, false, false))
        assertFalse(reusePicturePass(true, true, false, false))
        assertFalse(reusePicturePass(true, false, true, false))
        assertFalse(reusePicturePass(true, false, false, true))
    }

    @Test fun passIsNotReusedAcrossAnOutputShapeChange() {
        // b8: a reused source-shaped pass for native SBS reproduced the centred box.
        org.junit.Assert.assertFalse(reusePicturePass(true, false, false, false, oldPackedShape = false, newPackedShape = true))
        org.junit.Assert.assertFalse(reusePicturePass(true, false, false, false, oldPackedShape = true, newPackedShape = false))
        org.junit.Assert.assertTrue(reusePicturePass(true, false, false, false, oldPackedShape = true, newPackedShape = true))
    }
}
