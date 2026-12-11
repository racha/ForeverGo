package app.gamenative.ui.components

import app.gamenative.ui.components.SplashTimeline.FADE_MS
import app.gamenative.ui.components.SplashTimeline.TOTAL_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplashTimelineTest {
    private val phases = with(SplashTimeline) { listOf(PORTAL, FRAME, RINGS, PHONE, MONO_W, MONO_INFINITY) }

    @Test
    fun everyPhaseAndRuneFinishesBeforeTheFade() {
        phases.forEach { assertTrue("$it ends after $TOTAL_MS", it.start + it.duration <= TOTAL_MS) }
        (0 until SplashTimeline.RUNE_COUNT).forEach { assertEquals(1f, SplashTimeline.rune(it, TOTAL_MS.toFloat()), 0f) }
    }

    @Test
    fun wholeSplashTakesOneAndAHalfSeconds() {
        assertEquals(1500, SplashTimeline.PLAY_MS + FADE_MS)
        assertTrue(SplashTimeline.isDone(1500L, SplashTimeline.fadeStart(false)))
        assertFalse(SplashTimeline.isDone(1499L, SplashTimeline.fadeStart(false)))
        assertEquals(TOTAL_MS.toFloat(), SplashTimeline.drawTime(SplashTimeline.PLAY_MS - 1L, SplashTimeline.PLAY_MS, false), 2f)
    }

    @Test
    fun runesLightInTurn() {
        val t = 800f
        assertTrue(SplashTimeline.rune(0, t) > SplashTimeline.rune(1, t))
        assertEquals(0f, SplashTimeline.rune(23, t), 0f)
    }

    @Test
    fun fadeRunsFromOpaqueToClear() {
        val start = SplashTimeline.fadeStart(false)
        assertEquals(1f, SplashTimeline.alpha(start.toLong(), start), 0f)
        assertEquals(0.5f, SplashTimeline.alpha(start + FADE_MS / 2L, start), 0.01f)
        assertEquals(0f, SplashTimeline.alpha(start + FADE_MS.toLong(), start), 0f)
    }

    @Test
    fun tapSkipsToFinishedCrestAndFadesNow() {
        val fadeStart = SplashTimeline.skippedFadeStart(400, SplashTimeline.fadeStart(false))
        assertEquals(400, fadeStart)
        assertEquals(TOTAL_MS.toFloat(), SplashTimeline.drawTime(400, fadeStart, false), 0f)
        assertTrue(SplashTimeline.isDone(400L + FADE_MS, fadeStart))
        // A tap during the fade never pushes it later.
        assertEquals(TOTAL_MS, SplashTimeline.skippedFadeStart(TOTAL_MS + 100L, TOTAL_MS))
    }

    @Test
    fun reducedMotionShowsStaticCrestThenFades() {
        val start = SplashTimeline.fadeStart(true)
        assertEquals(SplashTimeline.STATIC_HOLD_MS, start)
        assertEquals(TOTAL_MS.toFloat(), SplashTimeline.drawTime(0, start, true), 0f)
        assertTrue(SplashTimeline.isDone(start + FADE_MS.toLong(), start))
    }

    @Test
    fun showsOncePerProcessAndNeverOverARunningGame() {
        assertTrue(SplashTimeline.shouldShow(alreadyShown = false, gameRunning = false))
        assertFalse(SplashTimeline.shouldShow(alreadyShown = true, gameRunning = false))
        assertFalse(SplashTimeline.shouldShow(alreadyShown = false, gameRunning = true))
    }

    @Test
    fun drawsLiveTimeBeforeTheFade() {
        assertEquals(800f * TOTAL_MS / SplashTimeline.PLAY_MS, SplashTimeline.drawTime(800, SplashTimeline.PLAY_MS, false), 0.01f)
    }
}
