package app.gamenative.wow.touch

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class SafeAreaTest {
    private val w = 1000f
    private val h = 500f

    private fun place(l: Float, t: Float, size: Float, safe: SafeArea) = TouchLayoutStore.safePlace(floatArrayOf(l, t, l + size, t + size), w, h, safe)

    private fun assertAt(l: Float, t: Float, rect: FloatArray) = assertArrayEquals(floatArrayOf(l, t, l + 50f, t + 50f), rect, 0.01f)

    @Test fun noSafeAreaChangesNothing() = assertAt(0f, 0f, place(0f, 0f, 50f, SafeArea()))

    @Test fun cutoutBandIsClearedAtBothSideEdges() {
        assertAt(40f, 200f, place(10f, 200f, 50f, SafeArea(side = 40f)))
        assertAt(910f, 200f, place(950f, 200f, 50f, SafeArea(side = 40f)))
        assertAt(400f, 200f, place(400f, 200f, 50f, SafeArea(side = 40f)))
    }

    @Test fun cutoutNeverTouchesTopOrBottom() = assertAt(400f, 0f, place(400f, 0f, 50f, SafeArea(side = 40f)))

    @Test fun cornerPushesTheCheaperWay() {
        // Flush in the corner: both ways cost the full radius, x wins the tie.
        assertAt(100f, 0f, place(0f, 0f, 50f, SafeArea(corner = 100f)))
        // 60 down: a small step right reaches the arc (100 - sqrt(100² - 40²)).
        assertAt(8.35f, 60f, place(0f, 60f, 50f, SafeArea(corner = 100f)))
        assertAt(1000f - 50f - 8.35f, 500f - 50f - 60f, place(950f, 390f, 50f, SafeArea(corner = 100f)))
    }

    @Test fun insideTheArcOrPastTheCornerStays() {
        assertAt(30f, 30f, place(30f, 30f, 50f, SafeArea(corner = 100f)))
        assertAt(0f, 120f, place(0f, 120f, 50f, SafeArea(corner = 100f)))
    }

    @Test fun cutoutAndCornerTogether() = assertAt(40f, 380f, place(0f, 380f, 50f, SafeArea(side = 40f, corner = 30f)))

    @Test fun placeAtInvertsBounds() {
        val density = 3f
        listOf(Placed("key:JUMP", Anchor.BOTTOMRIGHT, 168.5f, 22f), Placed("stick", Anchor.BOTTOMLEFT, 12f, 7f), Placed("mic", Anchor.TOP, 20f, 15f)).forEach { p ->
            val (l, t) = TouchLayoutStore.bounds(p, w, h, density)
            val back = TouchLayoutStore.placeAt(p, l, t, w, h, density)
            assertEquals(p.xDp, back.xDp, 0.01f)
            assertEquals(p.yDp, back.yDp, 0.01f)
        }
    }
}
