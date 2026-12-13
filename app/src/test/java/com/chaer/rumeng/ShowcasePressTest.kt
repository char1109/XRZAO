package com.chaer.rumeng

import com.chaer.rumeng.content.ShowcasePress
import com.chaer.rumeng.content.ShowcaseSide.Left
import com.chaer.rumeng.content.ShowcaseSide.Right
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShowcasePressTest {
    @Test fun aLowStartingHandCannotStampEvenWhenHeldStill() {
        val press = ShowcasePress()

        for (time in 0L..600L step 30) assertNull(press.update(Left, .01f, time))
        assertNull(press.readySide)
    }

    @Test fun aRaisedSealMustHoldContactForNinetyMillisecondsAndOnlyStampsOnce() {
        val press = ShowcasePress()

        assertNull(press.update(Left, .09f, 100))
        assertEquals(Left, press.readySide)
        assertNull(press.update(Left, .028f, 140))
        assertEquals(Left, press.readySide)
        assertNull(press.update(Left, .026f, 229))
        assertEquals(Left, press.update(Left, .026f, 230))
        assertNull(press.update(Left, .026f, 330))
        assertNull(press.update(Right, .09f, 360))
        assertNull(press.update(Right, .01f, 390))
        assertNull(press.update(Right, .01f, 500))
    }

    @Test fun changingDocumentsRequiresLiftingAgainOverTheNewDocument() {
        val press = ShowcasePress()

        assertNull(press.update(Left, .09f, 100))
        assertNull(press.update(Left, .02f, 140))
        assertNull(press.update(Right, .02f, 180))
        assertNull(press.update(Right, .02f, 280))
        assertNull(press.readySide)

        assertNull(press.update(Right, .09f, 320))
        assertNull(press.update(Right, .025f, 370))
        assertEquals(Right, press.update(Right, .025f, 460))
    }

    @Test fun staleSamplesCannotAdvanceOrSwitchAnArmedTarget() {
        val press = ShowcasePress()

        assertNull(press.update(Left, .09f, 100))
        assertNull(press.update(Right, .09f, 99))
        assertEquals(Left, press.readySide)
        assertNull(press.update(Left, .02f, 140))
        repeat(20) { assertNull(press.update(Left, .02f, 140)) }
        assertNull(press.update(Right, .09f, 139))
        assertEquals(Left, press.update(Left, .02f, 230))
    }

    @Test fun losingTrackingClearsThePressEvenOnARepeatedTimestamp() {
        val press = ShowcasePress()

        assertNull(press.update(Left, .09f, 100))
        assertNull(press.update(Left, .02f, 140))
        assertNull(press.update(null, .02f, 140))
        assertNull(press.readySide)
        assertNull(press.update(Left, .09f, 140))
        assertNull(press.update(Left, .02f, 240))
        assertNull(press.update(Left, .02f, 360))
        assertNull(press.readySide)
    }

    @Test fun aLongGapOrLiftingOffThePaperCannotCompleteAnEarlierPress() {
        val press = ShowcasePress()

        assertNull(press.update(Left, .09f, 100))
        assertNull(press.update(Left, .02f, 140))
        assertNull(press.update(Left, .02f, 491))
        assertNull(press.readySide)

        assertNull(press.update(Left, .09f, 540))
        assertNull(press.update(Left, .02f, 580))
        assertNull(press.update(Left, .04f, 640))
        assertNull(press.update(Left, .02f, 670))
        assertNull(press.update(Left, .02f, 759))
        assertEquals(Left, press.update(Left, .02f, 760))
    }
}
