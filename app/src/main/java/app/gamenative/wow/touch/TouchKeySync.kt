package app.gamenative.wow.touch

import android.content.Context
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import java.io.File
import timber.log.Timber

/** Reads the Lua table literals WoW writes to SavedVariables: `Name = value` lines, tables, strings, numbers, booleans, comments. */
object LuaTables {
    /** Top-level assignments, or null when the text is not that shape. Tables are maps; positional entries get Double keys 1, 2, ... */
    fun parse(text: String): Map<String, Any?>? = runCatching { Reader(text).assignments() }.getOrNull()

    private class Reader(private val s: String) {
        private var i = 0

        fun assignments(): Map<String, Any?> {
            val out = linkedMapOf<String, Any?>()
            while (true) {
                skip()
                if (i >= s.length) return out
                val name = name() ?: error("name at $i")
                expect('=')
                out[name] = value()
            }
        }

        private fun peek(at: Int = i) = if (at < s.length) s[at] else '\u0000'

        private fun expect(c: Char) {
            skip()
            if (peek() != c) error("'$c' at $i")
            i++
        }

        private fun skip() {
            while (i < s.length) {
                when {
                    s[i].isWhitespace() -> i++
                    s.startsWith("--", i) -> {
                        val block = longBracket(i + 2)
                        i = if (block != null) block.second else s.indexOf('\n', i).let { if (it < 0) s.length else it }
                    }
                    else -> return
                }
            }
        }

        private fun name(): String? {
            skip()
            if (!(peek().isLetter() || peek() == '_')) return null
            val start = i
            while (peek().isLetterOrDigit() || peek() == '_') i++
            return s.substring(start, i)
        }

        private fun value(): Any? {
            skip()
            val c = peek()
            return when {
                c == '{' -> table()
                c == '"' || c == '\'' -> string(c)
                c == '[' && longBracket(i) != null -> longBracket(i)!!.let { (text, end) -> i = end; text }
                c == '-' || c == '.' || c.isDigit() -> number()
                else -> when (name()) {
                    "true" -> true
                    "false" -> false
                    "nil" -> null
                    else -> error("value at $i")
                }
            }
        }

        private fun table(): Map<Any, Any?> {
            expect('{')
            val out = linkedMapOf<Any, Any?>()
            var index = 1
            while (true) {
                skip()
                if (peek() == '}') return out.also { i++ }
                val start = i
                val key: Any? = when {
                    peek() == '[' && longBracket(i) == null -> { i++; value().also { expect(']'); expect('=') } }
                    else -> name()?.let { word -> skip(); if (peek() == '=' && word !in KEYWORDS) { i++; word } else { i = start; null } }
                }
                val v = value()
                out[key ?: (index++).toDouble()] = v
                skip()
                if (peek() == ',' || peek() == ';') i++ else if (peek() != '}') error("',' at $i")
            }
        }

        private fun string(quote: Char): String {
            i++
            val sb = StringBuilder()
            while (true) {
                val c = peek()
                if (i >= s.length || c == '\n') error("unterminated string")
                i++
                if (c == quote) return sb.toString()
                if (c != '\\') { sb.append(c); continue }
                val e = peek()
                i++
                when (e) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    'r' -> sb.append('\r')
                    '\n' -> sb.append('\n')
                    in '0'..'9' -> {
                        var code = e - '0'
                        repeat(2) { if (peek().isDigit()) code = code * 10 + (s[i++] - '0') }
                        sb.append(code.toChar())
                    }
                    else -> sb.append(e)
                }
            }
        }

        private fun number(): Double {
            val start = i
            if (peek() == '-') i++
            if (s.startsWith("0x", i, ignoreCase = true)) {
                i += 2
                while (peek().isLetterOrDigit()) i++
                val hex = s.substring(start, i).replace("0x", "", ignoreCase = true)
                return hex.toLong(16).toDouble()
            }
            while (peek().isDigit() || peek() == '.' || peek() == 'e' || peek() == 'E' || ((peek() == '-' || peek() == '+') && (peek(i - 1) == 'e' || peek(i - 1) == 'E'))) i++
            return s.substring(start, i).toDouble()
        }

        // A [[...]] or [==[...]==] at [at]: its text and the index after it, or null when [at] does not open one.
        private fun longBracket(at: Int): Pair<String, Int>? {
            if (peek(at) != '[') return null
            var level = 0
            while (peek(at + 1 + level) == '=') level++
            if (peek(at + 1 + level) != '[') return null
            val close = "]" + "=".repeat(level) + "]"
            val from = at + 2 + level
            val end = s.indexOf(close, from)
            if (end < 0) error("unterminated long bracket")
            return s.substring(from, end) to end + close.length
        }
    }

    private val KEYWORDS = setOf("true", "false", "nil")
}

/** One synced control's place (Jump, Use, mic) from the addon's Edit Mode, in the addon's terms (ns.Element: x, y dp toward the centre; a middle row is y-up). */
data class AddonKeyPlace(val anchor: Anchor, val x: Float, val y: Float, val scale: Float, val visible: Boolean)

/**
 * The addon's Edit Mode can move Jump and Use. It writes ForeverGoDB.keys = { stamp = n, JUMP = { point, x, y, scale,
 * visible }, ... } to SavedVariables; a stamp newer than the one applied for the current profile moves the keys in TouchLayoutStore.
 */
object TouchKeySync {
    const val FILE = "${TouchSpec.ADDON_FOLDER}.lua"
    const val OLD_FILE = "${TouchSpec.OLD_ADDON_FOLDER}.lua"
    private const val PREFS = "wow_settings"
    private const val KEY_APPLIED = "touch_keys_stamp_"

    /** Called on the main thread after a live change was applied. */
    var onApplied: (() -> Unit)? = null

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val observers = mutableListOf<FileObserver>()

    /** ns.Element's middle row counts y up; TouchLayoutStore's counts it down. The same flip converts both ways. */
    fun addonY(anchor: Anchor, y: Float) = if (anchor.ordinal / 3 == 1) -y else y

    /** stamp and the readable key places, or null when the file holds no keys table with a stamp. */
    fun read(text: String): Pair<Int, Map<String, AddonKeyPlace>>? {
        val root = LuaTables.parse(text) ?: return null
        // A file renamed from the old addon still holds the old table until the client saves it once.
        val db = (root["ForeverGoDB"] ?: root["ForeverywhereTouchDB"]) as? Map<*, *> ?: return null
        val keys = db["keys"] as? Map<*, *> ?: return null
        val stamp = (keys["stamp"] as? Double)?.toInt() ?: return null
        return stamp to TouchLayoutStore.SYNCED.keys.mapNotNull { name -> (keys[name] as? Map<*, *>)?.let(::place)?.let { name to it } }.toMap()
    }

    private fun place(t: Map<*, *>): AddonKeyPlace? {
        val anchor = Anchor.entries.firstOrNull { it.name == t["point"] } ?: return null
        val x = (t["x"] as? Double)?.toFloat()?.takeIf { it.isFinite() } ?: return null
        val y = (t["y"] as? Double)?.toFloat()?.takeIf { it.isFinite() } ?: return null
        val scale = (t["scale"] as? Double)?.toFloat()?.takeIf { it.isFinite() && it > 0f } ?: 1f
        return AddonKeyPlace(anchor, x, y, scale, t["visible"] as? Boolean ?: true)
    }

    /** [layout] with the saved keys applied, or null when [stamp] is not newer than [applied] or nothing was readable. */
    fun apply(layout: TouchLayout, stamp: Int, keys: Map<String, AddonKeyPlace>, applied: Int): TouchLayout? {
        if (stamp <= applied || keys.isEmpty()) return null

        return layout.copy(elements = layout.elements.map { p ->
            val k = TouchLayoutStore.SYNCED.entries.firstOrNull { it.value == p.id }?.let { keys[it.key] } ?: return@map p
            p.copy(anchor = k.anchor, xDp = k.x, yDp = addonY(k.anchor, k.y), scale = k.scale.coerceIn(TouchLayoutStore.scaleRange(p.id)), visible = k.visible)
        })
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun applied(context: Context, profile: String) = prefs(context).getInt(KEY_APPLIED + profile, 0)

    internal fun accounts(wtf: File) = File(wtf, "Account").listFiles()?.filter { it.isDirectory } ?: emptyList()

    internal fun savedFile(account: File) = listOf(FILE, OLD_FILE).map { File(account, "SavedVariables/$it") }.firstOrNull(File::isFile)

    /** Applies the newest saved keys under the game's WTF folder. True when the layout changed. Never throws. */
    @Synchronized
    fun syncFromDisk(context: Context, wtf: File): Boolean = runCatching {
        val best = accounts(wtf).mapNotNull { savedFile(it)?.readText()?.let(::read) }.maxByOrNull { it.first } ?: return false
        val profile = TouchLayoutStore.profile()
        val next = apply(TouchLayoutStore.load(context, profile), best.first, best.second, applied(context, profile)) ?: return false
        TouchLayoutStore.save(context, profile, next, bumpStamp = false)
        prefs(context).edit().putInt(KEY_APPLIED + profile, best.first).apply()
        true
    }.getOrElse { Timber.w(it, "Touch key sync failed"); false }

    /**
     * Watches every SavedVariables folder (and the folders that can still create one) under [wtf] for the client writing [FILE],
     * which it does on a reload or logout. A new account or SavedVariables folder re-arms the watch. Replaces any earlier watch.
     */
    @Suppress("DEPRECATION")
    fun watch(context: Context, wtf: File) {
        stop()
        val app = context.applicationContext
        val dirs = listOf(wtf, File(wtf, "Account")) + accounts(wtf).flatMap { listOf(it, File(it, "SavedVariables")) }
        dirs.filter { it.isDirectory }.forEach { dir ->
            val observer = object : FileObserver(dir.path, CLOSE_WRITE or MOVED_TO or CREATE) {
                override fun onEvent(event: Int, path: String?) {
                    if (path == null) return
                    if (path == FILE) {
                        if (syncFromDisk(app, wtf)) main.post { onApplied?.invoke() }
                    } else if ((event and CREATE) != 0 && File(dir, path).isDirectory) {
                        main.post { watch(app, wtf) }
                    }
                }
            }
            observer.startWatching()
            synchronized(observers) { observers += observer }
        }
    }

    fun stop() = synchronized(observers) {
        observers.forEach { it.stopWatching() }
        observers.clear()
    }
}

/** ForeverGoDB.settings as the hub saved it: in-game values, their change times (epoch seconds), and whether it took the app's import. */
data class AddonSettings(val imported: Boolean, val at: Map<String, Long>, val values: Map<String, Any>)

/** Reads the hub's settings back from the same SavedVariables file as TouchKeySync, so the app mirrors them and stops overriding them. */
object TouchSettingsSync {
    /** The settings table, or null when the file has none (an addon that never ran v4). */
    fun read(text: String): AddonSettings? {
        val root = LuaTables.parse(text) ?: return null
        val db = (root["ForeverGoDB"] ?: root["ForeverywhereTouchDB"]) as? Map<*, *> ?: return null
        val settings = db["settings"] as? Map<*, *> ?: return null
        val values = (settings["values"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> if (k is String && v != null) k to v else null }.toMap()
        val at = (settings["at"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> if (k is String && v is Double) k to v.toLong() else null }.toMap()
        return AddonSettings(settings["imported"] == true, at, values)
    }

    /**
     * What the app's prefs take from the game, per option: the value (null = back to the default) and its change time.
     * SHARED: the game's value only when its time is newer than [appAt] (a tie stays the app's). ADDON: the game's value, once
     * it took the import (before that the prefs are the import). APP: never.
     */
    fun changes(saved: AddonSettings, appAt: (TouchOption) -> Long): Map<TouchOption, Pair<Any?, Long>> = TouchOption.entries.mapNotNull { option ->
        val value = saved.values[option.key]?.let { cast(option, it) }
        val at = saved.at[option.key] ?: 0L
        when (option.owner) {
            TouchOwner.SHARED -> if (value != null && at > appAt(option)) option to (value to at) else null
            TouchOwner.ADDON -> if (saved.imported) option to (value to at) else null
            TouchOwner.APP -> null
        }
    }.toMap()

    // A value of the wrong type (a hand-edited file, a renamed key) reads as unset.
    private fun cast(option: TouchOption, value: Any): Any? = when {
        option.default is Boolean -> value as? Boolean
        value is Double -> value.toFloat()
        else -> null
    }

    /** Mirrors the newest account's hub settings (by its latest change) into the app's prefs. Never throws. */
    @Synchronized
    fun syncFromDisk(context: Context, wtf: File) {
        runCatching {
            val best = TouchKeySync.accounts(wtf).mapNotNull { TouchKeySync.savedFile(it)?.readText()?.let(::read) }.maxByOrNull { it.at.values.maxOrNull() ?: 0L } ?: return
            for ((option, change) in changes(best) { TouchSettings.at(context, it) }) {
                val (value, at) = change
                TouchSettings.mirror(context, option, value, at)
            }
            if (best.imported) TouchSettings.setImported(context)
        }.onFailure { Timber.w(it, "Touch settings sync failed") }
    }
}
