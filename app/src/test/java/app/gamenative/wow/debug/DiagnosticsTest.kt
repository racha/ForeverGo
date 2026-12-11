package app.gamenative.wow.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsTest {
    @Test fun keepsTheLast60InputLines() {
        repeat(70) { InputRouting.log("tap $it") }
        val recent = InputRouting.recent()
        assertEquals(60, recent.size)
        assertTrue(recent.first().endsWith("tap 10"))
        assertTrue(recent.last().endsWith("tap 69"))
    }

    @Test fun textHoldsEverySectionAndNoEmail() {
        val text = DebugReport.diagnosticsText("ForeverGo 1.0 (1)", "Pixel, Android 15 (API 35)", mapOf("stick" to true, "uiMode" to "auto"), (1..80).map { "line $it from me@example.com" }, 0b1_0000_0000_0000_0000_0001, 120L)
        assertTrue(text.contains("stick = true"))
        assertTrue(text.contains("0x100001, 120 ms ago: session window hub"))
        assertFalse(text.contains("line 20 "))
        assertTrue(text.contains("line 21 "))
        assertFalse(text.contains("@example.com"))
    }

    @Test fun noBeaconYet() = assertTrue(DebugReport.diagnosticsText("a", "b", emptyMap(), emptyList(), null, null).contains("Last beacon\nnone"))
}
