package app.gamenative.wow.debug

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import androidx.core.content.FileProvider
import android.os.SystemClock
import app.gamenative.BuildConfig
import app.gamenative.wow.touch.BeaconState
import app.gamenative.wow.touch.TouchOption
import app.gamenative.wow.touch.TouchSession
import app.gamenative.wow.touch.TouchSettings
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import timber.log.Timber

/**
 * Settings, Share debug report: one zip with a summary of the device and settings, the app's logs,
 * the game's own logs and the controller test. Emails, the saved login and other [secrets] are
 * replaced before anything is written, so the zip is safe to attach to a GitHub issue.
 */
object DebugReport {
    private const val MAX_FILE_BYTES = 1_000_000L
    private const val MAX_LOGCAT_CHARS = 3_000_000
    private val EMAIL = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val TEXT_FILES = setOf("txt", "log")
    // The WTF account folder ("123456789#1") names the Battle.net account.
    private val ACCOUNT_DIR = Regex("""\b\d{6,}#\d+\b""")

    /** The game's folder from the last launch, for the in-game Report issue (the quick menu has no launcher). */
    @Volatile var gameFolder: File? = null

    /** Replaces each secret and every email address. Secrets shorter than 4 characters are left alone. */
    fun redact(text: String, secrets: Collection<String>): String {
        var out = text
        secrets.filter { it.length >= 4 }.sortedByDescending { it.length }.forEach { out = out.replace(it, "[redacted]") }
        return ACCOUNT_DIR.replace(EMAIL.replace(out, "[email]"), "[account]")
    }

    /** Builds the zip in the cache folder. [summary] is "label: value" lines from the caller's state. */
    fun build(context: Context, summary: List<String>, gameFolder: File?, secrets: Collection<String>): File {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val dir = File(context.cacheDir, "debug_report").apply { deleteRecursively(); mkdirs() }
        val zip = File(dir, "ForeverGo-report-$stamp.zip")
        val external = context.getExternalFilesDir(null) ?: context.filesDir
        ZipOutputStream(zip.outputStream().buffered()).use { out ->
            fun put(name: String, text: String) {
                out.putNextEntry(ZipEntry(name))
                out.write(redact(text, secrets).toByteArray())
                out.closeEntry()
            }
            fun putFile(name: String, file: File) {
                if (file.isFile) runCatching { put(name, tail(file)) }.onFailure { Timber.w(it, "Report skipped $name") }
            }

            put("summary.txt", summaryText(summary))
            put("logcat.txt", logcat())
            putFile("app.log", File(DebugLog.dir(context), "app.log"))
            putFile("app.log.1", File(DebugLog.dir(context), "app.log.1"))
            putFile("wine_debug.log", File(external, "wine_logs/wine_debug.log"))
            newest(File(external, "crash_logs"), 5).forEach { putFile("crash_logs/${it.name}", it) }
            gameFolder?.let { game ->
                newest(File(game, "Logs"), 8).forEach { putFile("game/Logs/${it.name}", it) }
                newest(File(game, "Errors"), 5).forEach { putFile("game/Errors/${it.name}", it) }
            }
        }
        return zip
    }

    /** Settings, Copy diagnostics: a short text for a bug report. The app, the device and the touch state only: no account, email or path. */
    fun diagnostics(context: Context): String {
        val touch = TouchOption.entries.associate { it.key to if (it.default is Boolean) TouchSettings.bool(context, it) else TouchSettings.float(context, it) }
        val extra = mapOf("uiMode" to TouchSettings.uiMode(context).key, "stickDeadzone" to TouchSettings.stickDeadzone(context), "session" to TouchSession.mode)
        val beaconAge = TouchSession.beaconAt.takeIf { it > 0 }?.let { SystemClock.uptimeMillis() - it }
        return diagnosticsText(
            "ForeverGo ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            touch + extra, InputRouting.recent(), TouchSession.beacon?.bits, beaconAge,
        )
    }

    /** Pure, unit tested. [input] is cut to its last [InputRouting.LOG_LINES]. */
    fun diagnosticsText(app: String, device: String, touch: Map<String, Any>, input: List<String>, beacon: Int?, beaconAgeMs: Long?) = redact(buildString {
        appendLine(app)
        appendLine("Device: $device")
        appendLine()
        appendLine("Touch settings")
        touch.forEach { (key, value) -> appendLine("$key = $value") }
        appendLine()
        appendLine("Last beacon")
        appendLine(beacon?.let { "0x%06x, ${beaconAgeMs ?: "?"} ms ago: ${beaconFlags(BeaconState(it))}".format(it) } ?: "none")
        appendLine()
        appendLine("Input (last ${InputRouting.LOG_LINES})")
        input.takeLast(InputRouting.LOG_LINES).forEach { appendLine(it) }
    }, emptyList())

    private fun beaconFlags(b: BeaconState) = listOf(
        "session" to b.session, "window" to b.window, "uiHover" to b.uiHover, "typing" to b.typing, "edit" to b.edit, "padUi" to b.padUi,
        "combat" to b.combat, "lowHp" to b.lowHp, "noPad" to b.noPad, "cursorItem" to b.cursorItem, "alert" to b.alert,
        "interact" to b.interact, "hub" to b.hub, "dirty" to b.dirty,
    ).filter { it.second }.joinToString(" ") { it.first } + " kind=${b.kind} dock=%.2f".format(Locale.US, b.dockRight)

    fun share(context: Context, zip: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", zip)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "ForeverGo debug report")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share debug report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Quick menu Report issue: the zip goes to the share sheet over GitHub's bug form, which opens with the device and version filled in. */
    fun reportIssue(context: Context) {
        val zip = build(context, emptyList(), gameFolder, app.gamenative.ui.screen.wow.BattleNetSignIn.load(context)?.let { listOf(it.email, it.password) }.orEmpty())
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE
        val url = issueUrl(BuildConfig.GITHUB_REPO, "${Build.MANUFACTURER} ${Build.MODEL}", soc, Build.VERSION.RELEASE, "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        share(context, zip)
    }

    /** Pure. bug_report.yml's field ids take query values; GitHub can't take a file by URL, so the steps ask for the zip. */
    fun issueUrl(repo: String, device: String, soc: String, android: String, version: String): String {
        fun q(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        val steps = "1. \n\n(Attach the ForeverGo-report zip that Report issue just shared or saved.)"
        return "https://github.com/$repo/issues/new?template=bug_report.yml&device=${q(device)}&soc=${q(soc)}&android=${q(android)}&version=${q(version)}&steps=${q(steps)}"
    }

    private fun summaryText(summary: List<String>) = buildString {
        appendLine("ForeverGo ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else "unknown"
        appendLine("Chip: $soc, hardware ${Build.HARDWARE}")
        summary.forEach { appendLine(it) }
        appendLine()
        appendLine("Input devices")
        runCatching { InputRouting.devices().forEach { appendLine(InputRouting.describe(it)) } }
        if (ControllerTestLog.presses.isNotEmpty()) {
            appendLine()
            append(ControllerTestLog.report(emptyList()).substringBefore("\nInput devices"))
        }
    }

    /**
     * The app's part of the system log: every process running as this app, so Wine and the processes it starts
     * are included, as are Android's denials of them and an earlier run of the app that's still in the buffer.
     * Apps can read their own lines without any permission. Older logcats without `--uid` get this process only.
     */
    private fun logcat(): String = runCatching {
        val (status, text) = runLogcat("--uid", Process.myUid().toString())
        val output = if (status == 0) text else runLogcat("--pid", Process.myPid().toString()).second
        output.takeLast(MAX_LOGCAT_CHARS)
    }.getOrElse { "logcat unavailable: ${it.message}" }

    private fun runLogcat(vararg filter: String): Pair<Int, String> {
        val proc = ProcessBuilder(listOf("logcat", "-d", "-v", "threadtime") + filter).redirectErrorStream(true).start()
        val text = proc.inputStream.use { String(it.readBytes()) }
        return proc.waitFor() to text
    }

    private fun newest(dir: File, count: Int): List<File> =
        dir.listFiles { f -> f.isFile && f.extension.lowercase() in TEXT_FILES }.orEmpty().sortedByDescending { it.lastModified() }.take(count)

    /** The last [MAX_FILE_BYTES] of a file: the end of a log is where a problem shows. */
    private fun tail(file: File): String = RandomAccessFile(file, "r").use { raf ->
        val start = (raf.length() - MAX_FILE_BYTES).coerceAtLeast(0)
        raf.seek(start)
        val bytes = ByteArray((raf.length() - start).toInt())
        raf.readFully(bytes)
        (if (start > 0) "[earlier lines left out]\n" else "") + String(bytes)
    }
}
