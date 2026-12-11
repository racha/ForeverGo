package app.gamenative.wow.touch

import org.junit.Assert.assertArrayEquals
import org.junit.Test

/** S26 Ultra landscape, 3120 x 1440 px at 3.75 px/dp, 139 px camera cutout on the left (rotation 90) or right (270). */
class S26JumpTest {
    private val w = 3120f
    private val h = 1440f
    private val density = 3.75f

    private fun at(id: String, safe: SafeArea) = TouchLayoutStore.bounds(TouchLayoutStore.defaults().elements.first { it.id == id }, w, h, density, safe)

    @Test fun rightKeysKeepTheirExactPlaceWithACutoutOnEitherSide() {
        // Jump: right edge 168.5 dp, bottom edge 22 dp from the bottom-right corner, 42 dp across: where the addon draws it.
        val jump = floatArrayOf(w - 168.5f * density - 42f * density, h - 22f * density - 42f * density, w - 168.5f * density, h - 22f * density)
        for (corner in listOf(0f, 120f, 200f)) {
            assertArrayEquals(jump, at("key:JUMP", SafeArea(side = 139f, corner = corner)), 0.01f)
            assertArrayEquals(at("key:USE", SafeArea()), at("key:USE", SafeArea(side = 139f, corner = corner)), 0.01f)
        }
    }

    @Test fun aMovedControlKeepsItsPlaceOverTheCutout() {
        val latch = TouchLayoutStore.defaults().elements.first { it.id == "latch" }
        val safe = SafeArea(side = 139f)
        assertArrayEquals(floatArrayOf(139f), floatArrayOf(TouchLayoutStore.bounds(latch, w, h, density, safe)[0]), 0.01f)
        val moved = latch.copy(xDp = 0f, yDp = 200f)
        assertArrayEquals(floatArrayOf(0f), floatArrayOf(TouchLayoutStore.bounds(moved, w, h, density, safe)[0]), 0.01f)
    }
}
