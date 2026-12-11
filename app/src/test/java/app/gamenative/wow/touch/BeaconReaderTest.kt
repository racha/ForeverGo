package app.gamenative.wow.touch

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BeaconReaderTest {
    private val sync = booleanArrayOf(true, false, true, true)

    private fun cells(bits: Int, parityOk: Boolean = true): BooleanArray {
        val c = BooleanArray(BeaconCodec.CELLS)
        sync.copyInto(c)
        for (i in 0 until BeaconCodec.PAYLOAD) c[4 + i] = bits shr i and 1 == 1
        c[BeaconCodec.CELLS - 2] = (Integer.bitCount(bits) % 2 == 1) == parityOk
        c[BeaconCodec.CELLS - 1] = true

        return c
    }

    /** Frame painted like the addon: 4 x 4 px cells along the bottom-left edge over a mid-grey screen. Colours are r, g, b. */
    private fun frame(
        cells: BooleanArray,
        width: Int = 200,
        height: Int = 40,
        stride: Int = width,
        bgra: Boolean = false,
        order: ByteOrder = ByteOrder.BIG_ENDIAN,
        white: IntArray = intArrayOf(255, 255, 255),
        black: IntArray = intArrayOf(0, 0, 0),
    ): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(stride * height * 4).order(order)
        for (y in 0 until height) for (x in 0 until width) {
            val cell = x / BeaconCodec.CELL_PX
            val inBeacon = y >= height - BeaconCodec.CELL_PX && cell < BeaconCodec.CELLS
            val (r, g, b) = if (!inBeacon) intArrayOf(128, 128, 128) else if (cells[cell]) white else black
            val at = (y * stride + x) * 4
            buf.put(at, (if (bgra) b else r).toByte())
            buf.put(at + 1, g.toByte())
            buf.put(at + 2, (if (bgra) r else b).toByte())
            buf.put(at + 3, 255.toByte())
        }

        return buf
    }

    @Before fun clear() = BeaconReader.reset()

    @Test fun readsPayload() {
        val bits = 1 or (1 shl 2) or (1 shl 9) or (45 shl 10) or (1 shl 17)
        assertEquals(bits, BeaconReader.sample(frame(cells(bits)), 200, 200, 40))
        assertEquals(0, BeaconReader.sample(frame(cells(0)), 200, 200, 40))
    }

    @Test fun eachBitLandsInItsCell() {
        for (i in 0 until BeaconCodec.PAYLOAD) assertEquals(1 shl i, BeaconReader.sample(frame(cells(1 shl i)), 200, 200, 40))
    }

    @Test fun rgbaAndBgraAndByteOrderReadTheSame() {
        val bits = 0b1010_0110_0011
        val c = cells(bits)
        assertEquals(bits, BeaconReader.sample(frame(c, bgra = true), 200, 200, 40))
        assertEquals(bits, BeaconReader.sample(frame(c, order = ByteOrder.LITTLE_ENDIAN), 200, 200, 40))
        assertEquals(bits, BeaconReader.sample(frame(c, bgra = true, order = ByteOrder.LITTLE_ENDIAN), 200, 200, 40))
    }

    @Test fun strideWiderThanWidth() {
        val bits = 0b1100_0001
        assertEquals(bits, BeaconReader.sample(frame(cells(bits), width = 150, stride = 192), 192, 150, 40))
        assertNull(BeaconReader.sample(frame(cells(bits), width = 150, stride = 192), 150, 150, 40))
    }

    @Test fun zeroStrideFallsBackToWidth() {
        assertEquals(5, BeaconReader.sample(frame(cells(5)), 0, 200, 40))
    }

    @Test fun whiteThresholdIgnoresAlpha() {
        val bits = 0b11
        // 129 + 128 + 128 = 385 is white; 128 * 3 = 384 is black; alpha 255 never counts.
        assertEquals(bits, BeaconReader.sample(frame(cells(bits), white = intArrayOf(129, 128, 128), black = intArrayOf(128, 128, 128)), 200, 200, 40))
        assertNull(BeaconReader.sample(frame(cells(bits), white = intArrayOf(128, 128, 128)), 200, 200, 40))
        assertNull(BeaconReader.sample(frame(cells(bits), white = intArrayOf(255, 0, 0)), 200, 200, 40))
    }

    @Test fun rejectsSyncParityEndAndBadGeometry() {
        assertNull(BeaconReader.sample(frame(cells(6, parityOk = false)), 200, 200, 40))
        assertNull(BeaconReader.sample(frame(cells(6).also { it[0] = false }), 200, 200, 40))
        assertNull(BeaconReader.sample(frame(cells(6).also { it[BeaconCodec.CELLS - 1] = false }), 200, 200, 40))
        assertNull(BeaconReader.sample(frame(BooleanArray(BeaconCodec.CELLS)), 200, 200, 40))
        assertNull(BeaconReader.sample(ByteBuffer.allocateDirect(64), 200, 200, 40))
        assertNull(BeaconReader.sample(frame(cells(6), width = 100), 100, 100, 40))
        assertNull(BeaconReader.sample(frame(cells(6)), 200, 200, 2))
    }

    @Test fun emitsAfterTwoEqualSamplesOnly() {
        val a = BeaconReader.raw(frame(cells(1)), 200, 200, 40)
        val b = BeaconReader.raw(frame(cells(5)), 200, 200, 40)
        val junk = BeaconReader.raw(frame(cells(1, parityOk = false)), 200, 200, 40)

        assertFalse(BeaconReader.step(a, 10))
        assertEquals(10, BeaconReader.sampleAt)
        assertTrue(BeaconReader.step(a, 20))
        assertFalse(BeaconReader.step(a, 30))
        assertFalse(BeaconReader.step(b, 40))
        assertFalse(BeaconReader.step(junk, 50))
        assertEquals(40, BeaconReader.sampleAt)
        assertTrue(BeaconReader.step(b, 60))
        assertFalse(BeaconReader.step(a, 70))
        assertFalse(BeaconReader.step(b, 80))
    }

    @Test fun staleAfter1500ms() {
        val a = BeaconReader.raw(frame(cells(1)), 200, 200, 40)
        assertFalse(BeaconReader.expire(5000))
        BeaconReader.step(a, 100)
        BeaconReader.step(a, 116)
        assertFalse(BeaconReader.expire(1615))
        assertTrue(BeaconReader.expire(1616))
        assertFalse(BeaconReader.expire(3000))
        assertFalse(BeaconReader.step(a, 3016))
        assertTrue(BeaconReader.step(a, 3032))
    }
}
