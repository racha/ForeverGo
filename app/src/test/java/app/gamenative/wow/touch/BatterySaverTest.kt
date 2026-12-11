package app.gamenative.wow.touch

import org.junit.Assert.assertEquals
import org.junit.Test

class BatterySaverTest {
    private val after = 60_000L

    private fun cap(idle: Long, visible: Boolean = true, loading: Boolean = false, enabled: Boolean = true) = BatterySaver.autoCap(enabled, visible, idle, after, loading)

    @Test
    fun playing() = assertEquals(0, cap(idle = 0))

    @Test
    fun background() = assertEquals(BatterySaver.BACKGROUND_FPS, cap(idle = 0, visible = false))

    @Test
    fun idle() {
        assertEquals(0, cap(idle = after - 1))
        assertEquals(BatterySaver.IDLE_FPS, cap(idle = after))
        assertEquals(BatterySaver.DEEP_IDLE_FPS, cap(idle = after * 5))
    }

    @Test
    fun loadingWaitsOutARecentInput() {
        assertEquals(0, cap(idle = 2_999, loading = true))
        assertEquals(BatterySaver.IDLE_FPS, cap(idle = 3_000, loading = true))
    }

    @Test
    fun touchRestores() {
        assertEquals(0, cap(idle = 0, loading = true))
        assertEquals(0, cap(idle = 0))
    }

    @Test
    fun switchedOff() = assertEquals(0, cap(idle = after * 5, visible = false, loading = true, enabled = false))

    @Test
    fun playersOwnCapIsKeptWhenLower() {
        assertEquals(60, BatterySaver.lower(60, 0))
        assertEquals(30, BatterySaver.lower(60, 30))
        assertEquals(20, BatterySaver.lower(20, 30))
        assertEquals(8, BatterySaver.lower(0, 8))
        assertEquals(0, BatterySaver.lower(0, 0))
    }
}
