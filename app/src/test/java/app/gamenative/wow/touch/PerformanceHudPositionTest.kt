package app.gamenative.wow.touch

import org.junit.Test
import org.junit.Assert.assertEquals

import app.gamenative.ui.screen.xserver.performanceHudPosition
import app.gamenative.ui.screen.xserver.performanceHudSavedSpot

class PerformanceHudPositionTest {
    @Test fun unsetIsTopCentre() {
        val (x, y) = performanceHudPosition(-1f, -1f, 1000f, 400f, 12f)
        assertEquals(500f, x, 0f)
        assertEquals(12f, y, 0f)
    }

    @Test fun migrationDropsOldCornerDefaults() {
        assertEquals(-1f to -1f, performanceHudSavedSpot(0f, 0f, false, 1000f, 400f, 12f))
        assertEquals(-1f to -1f, performanceHudSavedSpot(42f / 900f, 42f / 340f, false, 1000f, 400f, 42f))
        assertEquals(0.5f to 0f, performanceHudSavedSpot(0.5f, 0f, false, 1000f, 400f, 12f))
    }

    @Test fun savedTopLeftSurvivesAfterMigration() {
        val (savedX, savedY) = performanceHudSavedSpot(0f, 0f, true, 1000f, 400f, 12f)
        assertEquals(0f to 0f, performanceHudPosition(savedX, savedY, 1000f, 400f, 12f))
    }

    @Test fun savedSpotSurvivesHudSizeChange() {
        assertEquals(10f to 4f, performanceHudPosition(0.01f, 0.01f, 1000f, 400f, 12f))
        assertEquals(8f to 3f, performanceHudPosition(0.01f, 0.01f, 800f, 300f, 12f))
    }

    @Test fun savedFractionStaysPut() {
        val placed = performanceHudPosition(0.25f, 1f, 800f, 200f, 12f)
        assertEquals(200f, placed.first, 0f)
        assertEquals(200f, placed.second, 0f)
    }

    @Test fun unsetAxisFallsBackAlone() {
        val (x, y) = performanceHudPosition(1f, -1f, 800f, 10f, 48f)
        assertEquals(800f, x, 0f)
        assertEquals(10f, y, 0f)
    }
}
