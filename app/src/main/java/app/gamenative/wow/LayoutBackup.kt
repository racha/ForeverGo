package app.gamenative.wow

import android.content.Context
import com.winlator.core.ProcessHelper
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import timber.log.Timber

/**
 * Dated copies of the account's Edit Mode layouts and every account and character keybind file, taken before each launch,
 * so a layout an addon broke can be put back on the phone. Kept in the app's private storage, one folder per game folder.
 */
object LayoutBackup {
    const val KEEP = 10
    private const val LAYOUTS = "edit-mode-cache-account.txt"
    private const val BINDINGS = "bindings-cache.wtf"
    private const val PARTIAL = ".partial"
    private val NAME = Regex("""\d{8}-\d{6}""")

    enum class Restore { DONE, GAME_RUNNING, MISSING }

    fun store(context: Context, gameFolder: File) = File(context.filesDir, "layout-backups/${gameFolder.name}")

    /** Never blocks a launch. */
    fun backup(context: Context, gameFolder: File) {
        try {
            backup(store(context, gameFolder), File(gameFolder, "WTF"))
        } catch (e: Exception) {
            Timber.w(e, "Layout backup failed")
        }
    }

    /** Newest first. */
    fun list(context: Context, gameFolder: File): List<String> = list(store(context, gameFolder))

    fun restore(context: Context, gameFolder: File, name: String): Restore =
        restore(File(store(context, gameFolder), name), File(gameFolder, "WTF")) { ProcessHelper.listRunningWineProcesses().isNotEmpty() }

    /** The folder's name as a date, "2026-12-10 14:03". */
    fun label(name: String): String = runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(format().parse(name)!!) }.getOrDefault(name)

    /** The new backup's folder, or null when there is nothing to back up or nothing changed since the last one. */
    internal fun backup(store: File, wtf: File, now: Long = System.currentTimeMillis()): File? {
        val files = sources(wtf)
        if (files.isEmpty()) return null

        val last = list(store).firstOrNull()?.let { File(store, it) }
        if (last != null && hash(last, relative(last)) == hash(wtf, files)) return null

        val target = File(store, format().format(Date(now)))
        val partial = File(store, target.name + PARTIAL).apply { deleteRecursively() }
        files.forEach { File(wtf, it).copyTo(File(partial, it), overwrite = true) }
        target.deleteRecursively()
        check(partial.renameTo(target)) { "Couldn't finish backup ${target.path}" }
        list(store).drop(KEEP).forEach { File(store, it).deleteRecursively() }
        return target
    }

    internal fun list(store: File): List<String> = store.list().orEmpty().filter { NAME.matches(it) }.sortedDescending()

    internal fun restore(backup: File, wtf: File, gameRunning: () -> Boolean): Restore {
        if (!backup.isDirectory) return Restore.MISSING
        // The client writes these files back from memory when it exits, so a restore under a running game is lost.
        if (gameRunning()) return Restore.GAME_RUNNING

        relative(backup).forEach { File(backup, it).copyTo(File(wtf, it), overwrite = true) }
        return Restore.DONE
    }

    /** Paths relative to WTF: Account/<account>/<file> and Account/<account>/<realm>/<character>/<file>. */
    private fun sources(wtf: File): List<String> =
        File(wtf, "Account").walkTopDown().maxDepth(4).filter { it.isFile && (it.name == LAYOUTS || it.name == BINDINGS) }.map { it.relativeTo(wtf).path }.sorted().toList()

    private fun relative(root: File): List<String> = root.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).path }.sorted().toList()

    private fun hash(root: File, files: List<String>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        files.forEach { path ->
            digest.update(path.toByteArray())
            digest.update(0)
            digest.update(File(root, path).readBytes())
            digest.update(0)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun format() = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
}
