package app.gamenative

import android.content.Context
import android.os.Build
import android.system.Os
import android.system.OsConstants
import app.gamenative.wow.debug.Redactor
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A local running crash handler.
 * Any uncaught exceptions will be saved located locally in a text file, aka: Crash Report.
 * File location: /<user storage>/Android/data/app.gamenative/files/crash_logs/
 */
class CrashHandler(
    private val context: Context,
    private val defaultHandler: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {

    companion object {
        private const val LOG_CAT_COUNT = 256
        private const val CRASH_FILE_HISTORY_COUNT = 5
        private val viewerLaunched = AtomicBoolean(false)

        val timestamp: String
            get() = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(Date())

        /**
         * Logcat command
         */
        private fun logcatCommand(count: Int): String = "logcat -d -t $count --pid=${android.os.Process.myPid()}"

        fun initialize(context: Context) {
            val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
            val crashHandler = CrashHandler(context.applicationContext, defaultHandler)
            Thread.setDefaultUncaughtExceptionHandler(crashHandler)
        }

        /**
         * Helper method to get logcat info live
         */
        fun getAppLogs(lineCount: Int = LOG_CAT_COUNT): String {
            var process: Process? = null
            var reader: BufferedReader? = null

            return try {
                process = Runtime.getRuntime().exec(logcatCommand(lineCount))
                reader = BufferedReader(InputStreamReader(process.inputStream))

                val log = StringBuilder()
                var line: String?

                while (reader.readLine().also { line = it } != null) {
                    log.append(line).append("\n")
                }

                log.toString()
            } catch (e: Exception) {
                "Failed to capture logs: ${e.message}"
            } finally {
                reader?.close()
                process?.destroy()
            }
        }
    }

    private val crashFileDir by lazy {
        File(context.getExternalFilesDir(null) ?: context.filesDir, "crash_logs").apply {
            if (!exists()) mkdirs()
        }
    }

    private val recentLogcat: String
        get() = try {
            val process = Runtime.getRuntime().exec("logcat -d -t $LOG_CAT_COUNT --pid=${android.os.Process.myPid()}")
            process.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            "Failed to retrieve logcat: ${e.message}"
        }

    private val cleanupOldCrashFiles: () -> Unit = {
        crashFileDir.listFiles()?.let { files ->
            if (files.size > CRASH_FILE_HISTORY_COUNT) {
                files.sortByDescending { it.lastModified() }
                files.drop(CRASH_FILE_HISTORY_COUNT).forEach { it.delete() }
            }
        }
    }

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        val saved = saveCrashToFile(thread, throwable)
        if (saved != null && PluviaApp.isActivityInForeground && viewerLaunched.compareAndSet(false, true)) {
            runCatching {
                context.startActivity(CrashReportActivity.buildIntent(context, saved.first, saved.second))
            }
        }
        defaultHandler?.uncaughtException(thread, throwable)
    }

    internal fun buildRedactedReport(thread: Thread, throwable: Throwable, includeLogcat: Boolean = true): String {
        val stackTrace = StringWriter().apply {
            val pw = PrintWriter(this)
            throwable.printStackTrace(pw)
        }.toString()
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val versionLine = runCatching {
            val pkg = context.packageManager.getPackageInfo(context.packageName, 0)
            "${pkg.versionName} (${pkg.longVersionCode})"
        }.getOrDefault("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else Build.HARDWARE
        val pageSize = runCatching { Os.sysconf(OsConstants._SC_PAGESIZE) }.getOrDefault(0L)
        val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()

        val raw = buildString {
            appendLine("Timestamp: $stamp")
            appendLine("App Version: $versionLine")
            appendLine()
            appendLine("---------- Device Information ----------")
            appendLine("${Build.MANUFACTURER} - ${Build.BRAND} - ${Build.MODEL}")
            appendLine("Android Version: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Chip: $soc | ABI: $abi | Page size: ${if (pageSize > 0) "${pageSize / 1024} KB" else "unknown"}")
            appendLine("Thread: ${thread.name}")
            appendLine()
            appendLine("---------- Cause ----------")
            appendLine("Exception: ${throwable.javaClass.name}")
            appendLine("Message: ${throwable.message}")
            appendLine()
            appendLine("---------- Stack Trace ----------")
            appendLine(stackTrace)
            if (includeLogcat) {
                appendLine()
                appendLine("---------- Logcat ----------")
                appendLine(recentLogcat)
            }
        }
        return runCatching { Redactor.of(context, null, listOf(raw)).clean(raw) }
            .getOrElse { Redactor(emptyList()).clean(raw) }
    }

    internal fun saveCrashToFile(thread: Thread, throwable: Throwable, includeLogcat: Boolean = true): Pair<File?, String>? {
        return try {
            val crashReport = buildRedactedReport(thread, throwable, includeLogcat)
            val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
            val outFile = File(crashFileDir, "pluvia_crash_$stamp.txt")
            outFile.writeText(crashReport)
            cleanupOldCrashFiles()
            outFile to crashReport
        } catch (_: Exception) {
            null
        }
    }
}
