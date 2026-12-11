package app.gamenative.wow.touch

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardFollowerTest {
    private val calls = mutableListOf<String>()
    private val pending = mutableListOf<() -> Unit>()
    private val follower = KeyboardFollower({ calls += "show" }, { calls += "hide" }) { delay, task ->
        assertEquals(KeyboardFollower.DEBOUNCE_MS, delay)
        pending += task
        val cancel: () -> Unit = { pending -= task }
        cancel
    }

    private fun settle() = pending.toList().also { pending.clear() }.forEach { it() }

    @Test fun showsAfterDebounceAndHidesWhenTypingEnds() {
        follower.update(true)
        assertEquals(emptyList<String>(), calls)
        settle()
        follower.update(false)
        settle()
        assertEquals(listOf("show", "hide"), calls)
    }

    @Test fun blipNeverShows() {
        follower.update(true)
        follower.update(false)
        settle()
        assertEquals(emptyList<String>(), calls)
    }

    @Test fun repeatedTypingShowsOnce() {
        repeat(3) { follower.update(true); settle() }
        assertEquals(listOf("show"), calls)
    }

    @Test fun forceHideHidesAtOnceAndCancelsPendingShow() {
        follower.update(true)
        follower.forceHide()
        settle()
        assertEquals(listOf("hide"), calls)
    }

    @Test fun showsAgainAfterForceHide() {
        follower.update(true); settle()
        follower.forceHide()
        follower.update(true); settle()
        assertEquals(listOf("show", "hide", "show"), calls)
    }
}
