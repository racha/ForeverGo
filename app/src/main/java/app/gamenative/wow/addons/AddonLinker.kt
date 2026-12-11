package app.gamenative.wow.addons

import app.gamenative.wow.addons.provider.AddonProvider
import app.gamenative.wow.addons.provider.GitHubProvider
import app.gamenative.wow.addons.provider.RemoteAddon
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Finds the source of addons that aren't tied to CurseForge or GitHub (copied in by hand, or installed from a zip link).
 * Only the `.toc` is read; the addon's files are never read or modified.
 *
 * [find] links on what the TOC states: its `X-Curse-Project-ID`, else a GitHub repository its TOC points at.
 * [propose] suggests a CurseForge project for the rest from a name search ranked by the TOC's metadata; the player
 * decides, nothing is linked from a suggestion alone.
 */
internal class AddonLinker(private val addonsDir: File, private val providers: List<AddonProvider>, private val target: AddonTarget) {
    /** The source named by the TOC of each of [records] that needs one, by record id. */
    suspend fun find(records: List<InstalledAddon>): Map<String, SourceRef> {
        val pending = records.filter { !it.bundled && !it.linked && !it.linkTried }
        if (pending.isEmpty()) return emptyMap()
        val tocs = readTocs(pending)
        return pending.mapNotNull { r ->
            val list = tocs.getValue(r.id)
            val source = list.firstNotNullOfOrNull { it.curseId }?.let { SourceRef(ProviderIds.CURSEFORGE, it) }
                ?: githubHint(list)?.let { SourceRef(ProviderIds.GITHUB, it) }
            source?.let { r.id to it }
        }.toMap()
    }

    /**
     * The best CurseForge candidate for each of [records] that has none yet, by record id; null when nothing fit.
     * A record whose search couldn't run (offline) is left out, so it's tried again next time.
     */
    suspend fun propose(records: List<InstalledAddon>): Map<String, LinkSuggestion?> {
        val pending = records.filter { !it.bundled && !it.linked && !it.linkTried && !it.dismissed }
        val curse = providers.firstOrNull { it.id == ProviderIds.CURSEFORGE && it.enabled }
        if (pending.isEmpty() || curse == null) return emptyMap()
        val tocs = readTocs(pending)
        val gate = Semaphore(4)
        val found = coroutineScope {
            pending.map { r ->
                async {
                    gate.withPermit {
                        try {
                            val list = tocs.getValue(r.id)
                            val queries = listOfNotNull(list.firstNotNullOfOrNull { it.title }, r.folders.firstOrNull()).distinct()
                            val hits = queries.flatMap { curse.search(it, 0) }.distinctBy { it.projectId }
                            r.id to rank(r, list, hits)?.let { LinkSuggestion(it.projectId, it.name, it.author) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        }
                    }
                }
            }.awaitAll()
        }
        return found.filterNotNull().toMap()
    }

    private suspend fun readTocs(records: List<InstalledAddon>) = withContext(Dispatchers.IO) {
        records.associate { r -> r.id to r.folders.mapNotNull { FlavorRules.pickToc(File(addonsDir, it), target) } }
    }

    private fun githubHint(tocs: List<Toc>): String? = tocs.asSequence()
        .flatMap { toc -> listOfNotNull(toc.raw["x-github"], toc.raw["x-website"]) + toc.raw.filterKeys { "donat" !in it }.values }
        .mapNotNull { value -> githubUrl.find(value)?.value?.let(GitHubProvider::fromUrl) }
        .firstOrNull { !it.startsWith("sponsors/", ignoreCase = true) }

    companion object {
        private val githubUrl = Regex("""(?:https?://)?(?:www\.)?github\.com/\S+""", RegexOption.IGNORE_CASE)

        /**
         * [records] with [links] applied: a linked record takes its source's id, and records that end up with one id
         * (several folders of one project, or a project already installed) collapse into the first of them, keeping
         * every folder and the source that names a file.
         */
        fun apply(records: List<InstalledAddon>, links: Map<String, SourceRef>): List<InstalledAddon> = records
            .map { r -> links[r.id]?.let { ref -> r.copy(id = "${ref.provider}:${ref.projectId}", source = ref, suggestion = null) } ?: r }
            .groupBy { it.id }
            .values
            .map { same ->
                same.reduce { a, b ->
                    a.copy(folders = (a.folders + b.folders).distinct(), source = listOfNotNull(a.source, b.source).firstOrNull { it.fileId != null } ?: a.source)
                }
            }

        fun applyProposals(records: List<InstalledAddon>, proposals: Map<String, LinkSuggestion?>): List<InstalledAddon> =
            records.map { r -> if (r.id in proposals) r.copy(suggestion = proposals[r.id], linkTried = true) else r }

        private const val NAME_EXACT = 100
        private const val NAME_PARTIAL = 40
        private const val AUTHOR = 30
        private const val VERSION = 20
        private const val FLAVOR = 10
        private const val MIN_PARTIAL = 4

        private val authorSplit = Regex("""[,&/;]|\band\b""", RegexOption.IGNORE_CASE)

        private fun authors(text: String?) = text?.let(TocParser::stripFormatting).orEmpty().split(authorSplit).map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

        /**
         * The candidate that best fits [record]: its name must match the TOC title, the record's name or a folder
         * (exactly, or by one containing the other); then a shared author, the TOC's version among the candidate's
         * file versions and a file for the target's main flavor add to the score. Ties go to the more downloaded.
         */
        fun rank(record: InstalledAddon, tocs: List<Toc>, candidates: List<RemoteAddon>): RemoteAddon? {
            val names = (tocs.mapNotNull { it.title } + record.name + record.folders).map(::nameKey).filter { it.isNotEmpty() }.toSet()
            val wanted = tocs.firstNotNullOfOrNull { it.raw["author"] }.let(::authors)
            val version = tocs.firstNotNullOfOrNull { it.version }?.takeIf { it.isNotBlank() && '@' !in it }
            val hasInterface = tocs.any { it.interfaces.isNotEmpty() }
            return candidates.mapNotNull { c ->
                val key = nameKey(c.name)
                val name = when {
                    key in names -> NAME_EXACT
                    names.any { n -> n.length >= MIN_PARTIAL && key.length >= MIN_PARTIAL && (key.contains(n) || n.contains(key)) } -> NAME_PARTIAL
                    else -> 0
                }
                if (name == 0) return@mapNotNull null
                val score = name +
                    (if ((authors(c.author) intersect wanted).isNotEmpty()) AUTHOR else 0) +
                    (if (version != null && c.latest.values.any { it.version.contains(version, ignoreCase = true) }) VERSION else 0) +
                    (if (hasInterface && AddonFlavor.MAIN in c.latest) FLAVOR else 0)
                c to score
            }.maxWithOrNull(compareBy({ it.second }, { it.first.downloads }))?.first
        }
    }
}

/** An addon name for comparing across sites: letters and digits only, without a bracketed suffix ("BigWigs (Boss Timers)"). */
internal fun nameKey(name: String): String = name.replace(Regex("""\s*[(\[].*?[)\]]"""), "").lowercase().filter { it.isLetterOrDigit() }
