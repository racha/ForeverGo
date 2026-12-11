package app.gamenative.wow.touch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BeaconCodecTest {
    private fun cells(bits: Int, parityOk: Boolean = true, end: Boolean = true): BooleanArray {
        val c = BooleanArray(BeaconCodec.CELLS)
        booleanArrayOf(true, false, true, true).copyInto(c)
        for (i in 0 until BeaconCodec.PAYLOAD) c[4 + i] = bits shr i and 1 == 1
        c[BeaconCodec.CELLS - 2] = (Integer.bitCount(bits) % 2 == 1) == parityOk
        c[BeaconCodec.CELLS - 1] = end

        return c
    }

    @Test fun roundTrip() {
        val bits = 1 or (1 shl 2) or (1 shl 16) or (1 shl 18)
        assertEquals(bits, BeaconCodec.decode(cells(bits)))
        assertEquals(0, BeaconCodec.decode(cells(0)))
    }

    @Test fun rejectsBadFrames() {
        assertNull(BeaconCodec.decode(cells(5, parityOk = false)))
        assertNull(BeaconCodec.decode(cells(5, end = false)))
        assertNull(BeaconCodec.decode(cells(5).also { it[1] = true }))
        assertNull(BeaconCodec.decode(BooleanArray(10)))
    }

    @Test fun stateBits() {
        val state = BeaconState(1 or (1 shl 2) or (63 shl 10) or (1 shl 17))
        assertTrue(state.session && state.uiHover)
        assertFalse(state.window)
        assertEquals(1f, state.dockRight, 0.001f)
        assertEquals(2, state.kind)
    }

    @Test fun flagTruthTable() {
        val flags = listOf<(BeaconState) -> Boolean>(
            { it.session }, { it.window }, { it.uiHover }, { it.typing }, { it.edit },
            { it.padUi }, { it.combat }, { it.lowHp }, { it.noPad }, { it.cursorItem },
        )
        for (bit in flags.indices) {
            val state = BeaconState(BeaconCodec.decode(cells(1 shl bit))!!)
            flags.forEachIndexed { i, flag -> assertEquals("bit $bit flag $i", i == bit, flag(state)) }
            assertFalse(state.alert)
            assertEquals(0f, state.dockRight, 0f)
        }
        assertTrue(BeaconState(1 shl 16).alert)
        assertEquals(1, BeaconState(1 shl 18).kind)
        assertEquals(3, BeaconState(3 shl 17).kind)
        assertEquals(32 / 63f, BeaconState(1 shl 10).dockRight, 0.001f)
    }

    @Test fun hubAndDirtyBits() {
        val hub = BeaconState(BeaconCodec.decode(cells(1 shl 20))!!)
        assertTrue(hub.hub && hub.window)
        assertFalse(hub.dirty)
        val dirty = BeaconState(BeaconCodec.decode(cells(1 shl 21))!!)
        assertTrue(dirty.dirty)
        assertFalse(dirty.hub || dirty.window)
    }

    @Test fun reloadBit() {
        val reload = BeaconState(BeaconCodec.decode(cells(1 shl 24))!!)
        assertTrue(reload.reload)
        assertFalse(reload.dirty || reload.error || reload.session)
        assertFalse(BeaconState(BeaconCodec.decode(cells(1 shl 23))!!).reload)
    }
}
