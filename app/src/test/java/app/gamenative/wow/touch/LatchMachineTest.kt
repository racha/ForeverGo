package app.gamenative.wow.touch

import org.junit.Assert.assertEquals
import org.junit.Test

class LatchMachineTest {
    private val fast = TouchSpec.LATCH_DOUBLE_TAP_MS
    private val slow = TouchSpec.LATCH_DOUBLE_TAP_MS + 1

    @Test fun offGoesOneShot() = assertEquals(LatchMode.ONE_SHOT, LatchMachine.next(LatchMode.OFF, 0))

    @Test fun doubleTapLocks() = assertEquals(LatchMode.LOCK, LatchMachine.next(LatchMode.ONE_SHOT, fast))

    @Test fun lateSecondTapClears() = assertEquals(LatchMode.OFF, LatchMachine.next(LatchMode.ONE_SHOT, slow))

    @Test fun lockClears() = assertEquals(LatchMode.OFF, LatchMachine.next(LatchMode.LOCK, fast))

    @Test fun hapticsRisingEdgesOnly() {
        fun s(vararg bits: Int) = BeaconState(bits.fold(1) { a, b -> a or (1 shl b) })
        assertEquals(listOf(Buzz.HEAVY_CLICK), TouchHaptics.buzzesFor(s(), s(6)))
        assertEquals(emptyList<Buzz>(), TouchHaptics.buzzesFor(s(6), s(6)))
        assertEquals(listOf(Buzz.DOUBLE_CLICK), TouchHaptics.buzzesFor(s(6), s(6, 7)))
        assertEquals(listOf(Buzz.CLICK, Buzz.CLICK), TouchHaptics.buzzesFor(s(), s(16, 18)))
        assertEquals(emptyList<Buzz>(), TouchHaptics.buzzesFor(null, s(6)))
    }
}
