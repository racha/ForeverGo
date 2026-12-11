package app.gamenative.wow.addons

import app.gamenative.wow.addons.provider.CurseForgeProvider
import app.gamenative.wow.addons.provider.Fixtures
import app.gamenative.wow.addons.provider.Fixtures.base
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** What the Addons store rows show, from a saved CurseForge response: the TOC link, the folder-name fallback and the mapping. */
class AddonStoreDetailsTest {
    private val server = MockWebServer()
    private var refuse = false
    private lateinit var root: File
    private lateinit var addonsDir: File
    private lateinit var manager: AddonManager

    @Before
    fun setUp() {
        server.dispatcher = Fixtures.dispatcher { req ->
            val search = Fixtures.load("cf-search.schema.json", server.base())
            when {
                refuse -> MockResponse.Builder().code(403).build()
                req.url.encodedPath == "/v1/mods/search" || req.url.encodedPath == "/v1/mods" -> Fixtures.json(search)
                else -> null
            }
        }
        server.start()
        root = Files.createTempDirectory("store").toFile()
        addonsDir = File(root, "_forever_/Interface/AddOns").apply { mkdirs() }
        val curse = CurseForgeProvider("test-key", OkHttpClient(), apiBase = server.base())
        manager = AddonManager(addonsDir, AddonDb.forAddonsDir(addonsDir), listOf(curse), OkHttpClient())
    }

    @After
    fun tearDown() {
        server.close()
        root.deleteRecursively()
    }

    private fun folder(name: String, toc: String) {
        File(addonsDir, name).mkdirs()
        File(addonsDir, "$name/$name.toc").writeText("$toc\ncore.lua\n")
        File(addonsDir, "$name/core.lua").writeText("-- $name")
    }

    @Test
    fun tocProjectIdGivesTheInstalledRowCurseForgeDetails() = runBlocking {
        folder("Questie", "## Interface: 16001\n## Title: Questie\n## Version: 9.0\n## X-Curse-Project-ID: 334372")

        val row = manager.installed().single()

        assertEquals(SourceRef(ProviderIds.CURSEFORGE, "334372"), row.installed!!.source)
        assertEquals("Questie", row.remote.name)
        assertEquals("AeroScripts", row.remote.author)
        assertEquals("https://media.forgecdn.net/avatars/thumbnails/questie.png", row.remote.iconUrl)
        assertEquals("Questie 10.0.1 Forever", row.remote.latest.getValue(AddonFlavor.MAIN).version)
        assertEquals("9.0", row.installed.version)
        assertEquals(true, row.updateAvailable)
    }

    @Test
    fun folderNameFallbackSuggestsTheProject() = runBlocking {
        folder("Questie", "## Interface: 16001")

        val row = manager.installed().single()

        assertNull(row.installed!!.source?.takeIf { row.installed.linked })
        assertEquals("334372", row.installed.suggestion!!.projectId)
        assertEquals("AeroScripts", row.installed.suggestion.author)
    }

    @Test
    fun refusedProxyLeavesAQuietPlaceholder() = runBlocking {
        refuse = true
        folder("Questie", "## Interface: 16001\n## Title: Questie\n## Author: Aero\n## X-Curse-Project-ID: 334372")

        val row = manager.installed().single()

        assertEquals("Questie", row.remote.name)
        assertEquals("Aero", row.remote.author)
        assertNull(row.remote.iconUrl)
        assertEquals(false, row.updateAvailable)
    }
}
