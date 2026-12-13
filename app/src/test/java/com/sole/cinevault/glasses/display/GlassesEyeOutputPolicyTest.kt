package com.sole.cinevault.glasses.display

import org.junit.Assert.assertEquals
import org.junit.Test

class GlassesEyeOutputPolicyTest {
    @Test fun allHardwareAndFilmCombinations() {
        for (hardware in listOf(false, true)) {
            for (playing in listOf(false, true)) {
                for (stereo in listOf(false, true)) {
                    val plan = GlassesEyeOutputPolicy.resolve(hardware, playing, stereo)
                    val mono = if (hardware) GlassesEyeOutput.DUPLICATED_MONO else GlassesEyeOutput.SINGLE_FRAME
                    assertEquals(mono, plan.interfaceLayer)
                    assertEquals(
                        if (hardware && playing && stereo) GlassesEyeOutput.NATIVE_STEREO else mono,
                        plan.video,
                    )
                }
            }
        }
    }
}
