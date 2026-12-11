package app.gamenative.wow.touch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The stick zone as the addon's Edit Mode moves and resizes it, and where the stick centres in it. */
class StickZoneTest {
    private val w = 3120f
    private val h = 1440f
    private val density = 3.75f
    private val stick = TouchLayoutStore.defaults().elements.first { it.id == "stick" }

    @Test fun fingerLandsInTheZoneOnlyInsideItsRect() {
        val zone = TouchLayoutStore.bounds(stick, w, h, density)
        val (l, t, r, b) = zone
        assertEquals(0, WowTouchLayer.owner((l + r) / 2, (t + b) / 2, listOf(zone), 0f))
        assertEquals(0, WowTouchLayer.owner(l + 1f, b - 1f, listOf(zone), 0f))
        assertNull(WowTouchLayer.owner(r + 1f, (t + b) / 2, listOf(zone), 0f))
        assertNull(WowTouchLayer.owner((l + r) / 2, t - 1f, listOf(zone), 0f))
    }

    @Test fun floatingCentresOnTheFingerLockedOnTheRestSpot() {
        assertEquals(40f to 70f, StickMath.origin(false, 40f, 70f, 100f, 200f))
        assertEquals(100f to 200f, StickMath.origin(true, 40f, 70f, 100f, 200f))
        // Locked, a finger off the fixed centre already drives the stick: left and up.
        val (cx, cy) = StickMath.origin(true, 40f, 70f, 100f, 200f)
        val drive = StickMath.vector(40f - cx, 70f - cy, 56f * density)
        assertTrue(drive.x < 0f && drive.y > 0f)
    }

    @Test fun aResizedZoneFromEditModeMovesAndScalesTheStick() {
        val layout = TouchLayoutStore.defaults()
        val moved = TouchKeySync.apply(layout, 3, mapOf("STICK" to AddonKeyPlace(Anchor.BOTTOMLEFT, 40f, 12f, 1.2f, true)), 2)!!
        val next = moved.elements.first { it.id == "stick" }
        assertEquals(Placed("stick", Anchor.BOTTOMLEFT, 40f, 12f, 1.2f), next)
        assertEquals(layout.elements.filter { it.id != "stick" }, moved.elements.filter { it.id != "stick" })
        val (l, t, r, b) = TouchLayoutStore.bounds(next, w, h, density)
        assertEquals(40f * density, l, 0.01f)
        assertEquals(h - 12f * density, b, 0.01f)
        assertEquals(w * TouchSpec.STICK_ZONE_W_FRAC * 1.2f, r - l, 0.01f)
        assertEquals(h * TouchSpec.STICK_ZONE_H_FRAC * 1.2f, b - t, 0.01f)
        // Past the stick's range the scale is clamped, as for the keys.
        val big = TouchKeySync.apply(layout, 3, mapOf("STICK" to AddonKeyPlace(Anchor.BOTTOMLEFT, 0f, 0f, 3f, true)), 2)!!
        assertEquals(1.5f, big.elements.first { it.id == "stick" }.scale)
    }
}
