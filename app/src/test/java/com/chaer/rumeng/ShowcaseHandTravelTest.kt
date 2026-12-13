package com.chaer.rumeng

import com.chaer.rumeng.content.ShowcaseHandTravel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShowcaseHandTravelTest {
    @Test fun initialPlacementInASlotAndSmallJitterDoNotArmSelection() {
        val travel = ShowcaseHandTravel(.10f)

        assertFalse(travel.update(.22f, -.61f))
        repeat(10) {
            assertFalse(travel.update(.25f, -.59f))
            assertFalse(travel.update(.19f, -.63f))
        }
        assertFalse(travel.update(.31f, -.61f))
    }

    @Test fun diagonalTravelAcrossTheThresholdArmsSelection() {
        val travel = ShowcaseHandTravel(.10f)

        assertFalse(travel.update(.22f, -.61f))
        assertFalse(travel.update(.28f, -.67f))
        assertTrue(travel.update(.30f, -.68f))
        assertTrue(travel.update(.22f, -.61f))
    }

    @Test fun resetRequiresNewMovementFromTheReacquiredHandPosition() {
        val travel = ShowcaseHandTravel(.10f)
        assertFalse(travel.update(.22f, -.61f))
        assertTrue(travel.update(.34f, -.61f))

        travel.reset()

        assertFalse(travel.update(-.22f, -.61f))
        assertFalse(travel.update(-.20f, -.60f))
        assertTrue(travel.update(-.10f, -.61f))
    }
}
