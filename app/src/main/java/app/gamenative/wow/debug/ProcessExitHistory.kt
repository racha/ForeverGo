package app.gamenative.wow.debug

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Reads Android 11+ (API 30) process exit history via [ActivityManager.getHistoricalProcessExitReasons].
 * Captures native crashes (SIGSEGV/SIGABRT), ANRs, and Android low-memory kills (LMK) that Java's
 * UncaughtExceptionHandler cannot observe. Only queried on demand when building a debug report.
 */
object ProcessExitHistory {
    private const val MAX_REASONS = 8
    internal const val MAX_TRACE_BYTES = 32 * 1024

    internal data class ExitEntry(
        val timestampMs: Long,
        val processName: String,
        val reason: Int,
        val status: Int,
        val importance: Int,
        val pssKb: Long,
        val rssKb: Long,
        val description: String?,
        val trace: String? = null,
    )

    fun capture(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val am = runCatching { context.getSystemService(ActivityManager::class.java) }.getOrNull() ?: return null
        val infos = runCatching { am.getHistoricalProcessExitReasons(context.packageName, 0, MAX_REASONS) }
            .getOrNull().orEmpty()
        if (infos.isEmpty()) return null

        var traceAttached = false
        val entries = infos.map { info ->
            val includeTrace = !traceAttached && (
                info.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                    info.reason == ApplicationExitInfo.REASON_ANR
                )
            val trace = if (includeTrace) {
                runCatching { info.traceInputStream?.use(::readBoundedTrace) }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.also { traceAttached = true }
            } else null
            ExitEntry(
                timestampMs = info.timestamp,
                processName = info.processName,
                reason = info.reason,
                status = info.status,
                importance = info.importance,
                pssKb = info.pss,
                rssKb = info.rss,
                description = info.description,
                trace = trace,
            )
        }
        return formatEntries(entries)
    }

    internal fun readBoundedTrace(input: InputStream, maxBytes: Int = MAX_TRACE_BYTES): String {
        val buf = ByteArray(maxBytes + 1)
        var total = 0
        while (total < buf.size) {
            val n = input.read(buf, total, buf.size - total)
            if (n <= 0) break
            total += n
        }
        val truncated = total > maxBytes
        val text = String(buf, 0, minOf(total, maxBytes), Charsets.UTF_8)
        return if (truncated) "$text\n... (truncated at $maxBytes bytes)" else text
    }

    internal fun reasonName(reason: Int): String = when (reason) {
        1 -> "EXIT_SELF"
        2 -> "SIGNALED"
        3 -> "LOW_MEMORY"
        4 -> "CRASH"
        5 -> "CRASH_NATIVE"
        6 -> "ANR"
        7 -> "INITIALIZATION_FAILURE"
        8 -> "PERMISSION_CHANGE"
        9 -> "EXCESSIVE_RESOURCE_USAGE"
        10 -> "USER_REQUESTED"
        11 -> "USER_STOPPED"
        12 -> "DEPENDENCY_DIED"
        13 -> "OTHER"
        14 -> "FREEZER"
        15 -> "PACKAGE_STATE_CHANGE"
        16 -> "PACKAGE_UPDATED"
        else -> "UNKNOWN($reason)"
    }

    internal fun formatEntries(entries: List<ExitEntry>): String {
        if (entries.isEmpty()) return ""
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return buildString {
            appendLine("Recent process exits (newest first):")
            entries.forEach { e ->
                val time = fmt.format(Date(e.timestampMs))
                val pssMb = e.pssKb / 1024
                val rssMb = e.rssKb / 1024
                val desc = e.description?.trim()?.takeIf { it.isNotEmpty() }?.let { " desc=$it" }.orEmpty()
                appendLine(
                    "- $time | proc=${e.processName} | reason=${reasonName(e.reason)} | status=${e.status} | pss=${pssMb}MB rss=${rssMb}MB | imp=${e.importance}$desc",
                )
                if (!e.trace.isNullOrBlank()) {
                    appendLine("  --- trace (${reasonName(e.reason)}) ---")
                    e.trace.lineSequence().forEach { line -> appendLine("  $line") }
                    appendLine("  --- end trace ---")
                }
            }
        }
    }
}
