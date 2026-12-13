package com.chaer.rumeng

import com.chaer.rumeng.content.ShowcaseDwell
import com.chaer.rumeng.content.ShowcaseSide.Left
import com.chaer.rumeng.content.ShowcaseSide.Right
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShowcaseDwellTest {
    @Test fun quicklyPassingOverATargetDoesNotSelectIt() {
        val dwell = ShowcaseDwell(650)

        assertNull(dwell.update(Left, 0))
        assertNull(dwell.update(Left, 400))
        assertNull(dwell.update(null, 500))
        assertNull(dwell.update(Left, 650))
    }

    @Test fun onlyFreshSamplesCompleteOneContinuousDwell() {
        val dwell = ShowcaseDwell(650)

        assertNull(dwell.update(Left, 100))
        repeat(100) { assertNull(dwell.update(Left, 100)) }
        assertNull(dwell.update(Left, 749))
        assertEquals(Left, dwell.update(Left, 750))
        assertNull(dwell.update(Left, 750))
        assertNull(dwell.update(null, 800))
        assertNull(dwell.update(Right, 900))
        assertNull(dwell.update(Right, 1600))
    }

    @Test fun switchingTargetsRestartsTheDwellTimer() {
        val dwell = ShowcaseDwell(650)

        assertNull(dwell.update(Left, 0))
        assertNull(dwell.update(Left, 600))
        assertNull(dwell.update(Right, 640))
        assertNull(dwell.update(Right, 650))
        assertNull(dwell.update(Right, 1289))
        assertEquals(Right, dwell.update(Right, 1290))
    }

    @Test fun losingTrackingClearsTheTargetEvenOnARepeatedTimestamp() {
        val dwell = ShowcaseDwell(650)

        assertNull(dwell.update(Left, 100))
        assertNull(dwell.update(Left, 700))
        assertNull(dwell.update(null, 700))
        assertNull(dwell.update(Left, 700))
        assertNull(dwell.update(Left, 750))
        assertNull(dwell.update(Left, 1399))
        assertEquals(Left, dwell.update(Left, 1400))
    }
}
