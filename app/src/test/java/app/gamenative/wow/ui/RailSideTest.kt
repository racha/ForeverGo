package app.gamenative.wow.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RailSideTest {

    @Test
    fun railSitsOppositeTheCutout() {
        assertTrue(railOnRight(cutoutLeftPx = 90, cutoutRightPx = 0))
        assertFalse(railOnRight(cutoutLeftPx = 0, cutoutRightPx = 90))
        assertFalse(railOnRight(cutoutLeftPx = 0, cutoutRightPx = 0))
        assertFalse(railOnRight(cutoutLeftPx = 40, cutoutRightPx = 40))
    }
}
