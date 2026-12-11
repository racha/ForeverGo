package app.gamenative.wow.touch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchShieldTest {
    private val shield = 6f
    private val stick = floatArrayOf(0f, 100f, 100f, 200f)
    private val jump = floatArrayOf(110f, 150f, 150f, 190f)
    private val rects = listOf(stick, jump)

    @Test fun landingOnAControlIsThatControls() {
        assertEquals(1, WowTouchLayer.owner(130f, 170f, rects, shield))
        assertFalse(WowTouchLayer.inShield(130f, 170f, rects, shield))
    }

    @Test fun landingInAShieldIsSwallowedByThatControl() {
        assertEquals(0, WowTouchLayer.owner(50f, 96f, rects, shield))
        assertTrue(WowTouchLayer.inShield(50f, 96f, rects, shield))
        assertTrue(WowTouchLayer.inShield(154f, 170f, rects, shield))
    }

    @Test fun shieldCornersAreRound() = assertFalse(WowTouchLayer.inShield(105f, 95f, rects, shield))

    @Test fun landingOutsideEveryShieldIsTheCursors() {
        assertNull(WowTouchLayer.owner(300f, 50f, rects, shield))
        assertFalse(WowTouchLayer.inShield(300f, 50f, rects, shield))
        assertFalse(WowTouchLayer.inShield(50f, 93f, rects, shield))
    }

    // Routing runs only when a finger lands: one that lands outside stays the cursor's while it drags into a shield.
    @Test fun draggingInKeepsTheLandingRoute() {
        val path = listOf(170f to 170f, 158f to 170f, 154f to 170f)
        assertFalse(WowTouchLayer.inShield(path.first().first, path.first().second, rects, shield))
        assertTrue(path.drop(1).any { (x, y) -> WowTouchLayer.inShield(x, y, rects, shield) })
    }

    @Test fun overlappingShieldsGoToTheNearestControl() {
        // x 104: 4 from the stick, 6 from Jump.
        assertEquals(0, WowTouchLayer.owner(104f, 170f, rects, shield))
        // x 107: 7 from the stick (outside its shield), 3 from Jump.
        assertEquals(1, WowTouchLayer.owner(107f, 170f, rects, shield))
        assertEquals(1, WowTouchLayer.owner(106f, 170f, rects, shield))
    }

    @Test fun equalDistanceGoesToTheUpperControl() = assertEquals(1, WowTouchLayer.owner(105f, 170f, rects, shield))

    @Test fun noControlsNoShield() = assertNull(WowTouchLayer.owner(10f, 10f, emptyList(), shield))
}
