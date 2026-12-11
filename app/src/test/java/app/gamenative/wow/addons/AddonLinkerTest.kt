package app.gamenative.wow.addons

import app.gamenative.wow.addons.provider.AddonProvider
import app.gamenative.wow.addons.provider.RemoteAddon
import app.gamenative.wow.addons.provider.RemoteFile
import java.io.File
import java.io.IOException
import java.lang.reflect.Modifier
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonLinkerTest {
    private class FakeCurse : AddonProvider {
        override val id = ProviderIds.CURSEFORGE
        override val enabled = true
        var addons: List<RemoteAddon> = emptyList()
        var offline = false
        val searches = mutableListOf<String>()

        override suspend fun search(query: String, page: Int): List<RemoteAddon> {
            if (offline) throw IOException("offline")
            searches += query
            return addons.filter { query.contains(it.name, ignoreCase = true) || it.name.contains(query, ignoreCase = true) }
        }

        override suspend fun popular(page: Int) = addons
        override suspend fun get(projectId: String) = addons.firstOrNull { it.projectId == projectId }
        override suspend fun getMany(ids: List<String>) = addons.filter { it.projectId in ids }
    }

    private val root = Files.createTempDirectory("linker").toFile()
    private val addonsDir = File(root, "_forever_/Interface/AddOns").apply { mkdirs() }
    private val curse = FakeCurse()
    private val linker = AddonLinker(addonsDir, listOf(curse), AddonTarget.FOREVER)

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun folder(name: String, toc: String = "## Interface: 11508\n## Title: $name\n", lua: String = "-- $name"): String {
        File(addonsDir, name).mkdirs()
        File(addonsDir, "$name/$name.toc").writeText("$toc\ncore.lua\n")
        File(addonsDir, "$name/core.lua").writeText(lua)
        return name
    }

    private fun local(vararg folders: String, source: SourceRef? = null) =
        InstalledAddon(source?.let { "${it.provider}:${it.projectId}" } ?: "local:${folders.first()}", folders.first(), folders.toList(), "1", AddonFlavor.MAIN, source, 1)

    private fun remote(projectId: String, name: String, author: String = "", version: String = "1", downloads: Long = 0) =
        RemoteAddon(
            ProviderIds.CURSEFORGE, projectId, name, "", author, null, downloads,
            mapOf(AddonFlavor.MAIN to RemoteFile("f$projectId", version, "https://x/$projectId.zip", emptyList())), null,
        )

    private fun toc(text: String) = TocParser.parse("X", "X.toc", text)

    @Test
    fun tocProjectIdLinksWithoutNetwork() = runBlocking {
        folder("Questie", "## Title: Questie\n## X-Curse-Project-ID: 334372")
        val questie = local("Questie")
        assertEquals(mapOf(questie.id to SourceRef(ProviderIds.CURSEFORGE, "334372")), linker.find(listOf(questie)))
        assertTrue(curse.searches.isEmpty())
    }

    @Test
    fun githubUrlInTheTocLinksToGitHub() = runBlocking {
        folder("Mapster", "## Title: Mapster\n## X-Donate: https://github.com/sponsors/someone\n## X-Website: https://github.com/Nevcairiel/Mapster")
        val mapster = local("Mapster")
        assertEquals(SourceRef(ProviderIds.GITHUB, "Nevcairiel/Mapster"), linker.find(listOf(mapster))[mapster.id])
    }

    @Test
    fun nameAuthorAndVersionBeatNameAlone() {
        val record = local("Bagger")
        val tocs = listOf(toc("## Interface: 11508\n## Title: |cff00ff00Bagger|r\n## Author: Jane & Bob\n## Version: 2.4.1"))
        val popular = remote("1", "Bagger", author = "Someone", version = "9.0", downloads = 1_000_000)
        val right = remote("2", "Bagger (Bags)", author = "jane", version = "v2.4.1", downloads = 10)
        assertEquals("2", AddonLinker.rank(record, tocs, listOf(popular, right))!!.projectId)
        // Name alone still proposes, the more downloaded first.
        assertEquals("1", AddonLinker.rank(record, tocs.take(0), listOf(popular, remote("3", "Bagger", downloads = 5)))!!.projectId)
    }

    @Test
    fun unrelatedNamesAreNotProposed() {
        assertNull(AddonLinker.rank(local("Bagger"), emptyList(), listOf(remote("1", "Totally Different"), remote("2", "Bag"))))
    }

    @Test
    fun proposalNeverLinksAndOfflineIsRetried() = runBlocking {
        folder("Bagger", "## Interface: 11508\n## Title: Bagger")
        curse.addons = listOf(remote("1", "Bagger", author = "Jane"))
        curse.offline = true
        assertTrue(linker.propose(listOf(local("Bagger"))).isEmpty())
        curse.offline = false
        val proposals = linker.propose(listOf(local("Bagger")))
        assertEquals(LinkSuggestion("1", "Bagger", "Jane"), proposals["local:Bagger"])
        assertTrue(linker.find(listOf(local("Bagger"))).isEmpty())
    }

    @Test
    fun applyFoldsIntoAnAlreadyInstalledProject() {
        val installed = local("Suite", source = SourceRef(ProviderIds.CURSEFORGE, "7", "70"))
        val lib = local("LibThing")
        val result = AddonLinker.apply(listOf(installed, lib), mapOf(lib.id to SourceRef(ProviderIds.CURSEFORGE, "7", "71")))
        assertEquals(listOf(installed.copy(folders = listOf("Suite", "LibThing"))), result)
    }

    @Test
    fun linkedTriedAndDismissedRecordsCostNothing() = runBlocking {
        folder("Done")
        folder("Tried")
        folder("No")
        val records = listOf(
            local("Done", source = SourceRef(ProviderIds.CURSEFORGE, "1")),
            local("Tried").copy(linkTried = true),
            local("No").copy(dismissed = true),
        )
        assertTrue(linker.find(records).isEmpty())
        assertTrue(linker.propose(records).isEmpty())
        assertTrue(curse.searches.isEmpty())
    }

    @Test
    fun managerSuggestsOnceAndAcceptingLinks() = runBlocking {
        folder("Found", "## Interface: 11508\n## Title: Found\n## Author: Jane")
        folder("Unknown")
        curse.addons = listOf(remote("55", "Found", author = "Jane"))
        val manager = AddonManager(addonsDir, AddonDb.forAddonsDir(addonsDir), listOf(curse), OkHttpClient())

        val listed = manager.installed().associateBy { it.installed!!.folders.first() }
        val found = listed.getValue("Found").installed!!
        assertFalse(found.linked)
        assertEquals("55", found.suggestion!!.projectId)
        assertTrue(listed.getValue("Unknown").installed!!.let { it.linkTried && it.suggestion == null })

        val calls = curse.searches.size
        manager.installed()
        assertEquals(calls, curse.searches.size)

        val linked = manager.linkTo(found, SourceRef(ProviderIds.CURSEFORGE, found.suggestion!!.projectId))
        assertEquals("curseforge:55", linked.id)
        assertNull(linked.suggestion)
        assertEquals("-- Found", File(addonsDir, "Found/core.lua").readText())
    }

    @Test
    fun dismissedSuggestionIsNotMadeAgain() = runBlocking {
        folder("Found")
        curse.addons = listOf(remote("55", "Found"))
        val manager = AddonManager(addonsDir, AddonDb.forAddonsDir(addonsDir), listOf(curse), OkHttpClient())
        val record = manager.installed().single().installed!!
        assertTrue(record.suggestion != null)

        manager.dismissSuggestion(record)
        val after = manager.installed().single().installed!!
        assertNull(after.suggestion)
        assertTrue(after.dismissed)
        assertEquals(1, curse.searches.size)
    }

    @Test
    fun noFingerprintCodeIsLeft() {
        assertThrows(ClassNotFoundException::class.java) { Class.forName("app.gamenative.wow.addons.CurseFingerprint") }
        val dir = File("src/main/java/app/gamenative/wow").takeIf { it.isDirectory } ?: File("app/src/main/java/app/gamenative/wow")
        val hits = dir.walkTopDown().filter { it.extension == "kt" && ("addons" in it.path) }.filter { "fingerprint" in it.readText().lowercase() }.map { it.name }.toList()
        assertEquals(emptyList<String>(), hits)
    }

    @Test
    fun wagoAndWowInterfaceAreGone() {
        listOf("WagoProvider", "WowInterfaceProvider").forEach { name ->
            assertThrows(ClassNotFoundException::class.java) { Class.forName("app.gamenative.wow.addons.provider.$name") }
        }
        val ids = ProviderIds::class.java.declaredFields.filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java }.map { it.get(null) }
        assertEquals(setOf(ProviderIds.CURSEFORGE, ProviderIds.GITHUB, ProviderIds.URL, ProviderIds.LOCAL), ids.toSet())
        assertNull(AddonCategory::class.java.methods.firstOrNull { it.name.contains("WowInterface", ignoreCase = true) })
    }
}
