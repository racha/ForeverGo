package app.gamenative.wow.debug

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessExitHistoryTest {

    @Test
    fun formatEntriesIncludesReasonMemoryAndTrace() {
        val text = ProcessExitHistory.formatEntries(
            listOf(
                ProcessExitHistory.ExitEntry(
                    timestampMs = 1_700_000_000_000L,
                    processName = "app.wowforeverytouch",
                    reason = 5, // REASON_CRASH_NATIVE
                    status = 11,
                    importance = 100,
                    pssKb = 2_048 * 1024L,
                    rssKb = 2_560 * 1024L,
                    description = "signal 11 (SIGSEGV)",
                    trace = "backtrace:\n  #00 pc 00012345 libvulkan_mali.so",
                ),
                ProcessExitHistory.ExitEntry(
                    timestampMs = 1_699_999_000_000L,
                    processName = "app.wowforeverytouch:panvk",
                    reason = 3, // REASON_LOW_MEMORY
                    status = 9,
                    importance = 200,
                    pssKb = 512 * 1024L,
                    rssKb = 640 * 1024L,
                    description = null,
                ),
            ),
        )
        assertTrue(text.contains("reason=CRASH_NATIVE"))
        assertTrue(text.contains("pss=2048MB rss=2560MB"))
        assertTrue(text.contains("desc=signal 11 (SIGSEGV)"))
        assertTrue(text.contains("#00 pc 00012345 libvulkan_mali.so"))
        assertTrue(text.contains("proc=app.wowforeverytouch:panvk | reason=LOW_MEMORY"))
    }

    @Test
    fun readBoundedTraceCapsLargeTraces() {
        val payload = "A".repeat(100)
        val capped = ProcessExitHistory.readBoundedTrace(ByteArrayInputStream(payload.toByteArray()), maxBytes = 32)
        assertTrue(capped.startsWith("A".repeat(32)))
        assertTrue(capped.contains("truncated at 32 bytes"))

        val exact = ProcessExitHistory.readBoundedTrace(ByteArrayInputStream("short".toByteArray()), maxBytes = 32)
        assertEquals("short", exact)
    }
}
