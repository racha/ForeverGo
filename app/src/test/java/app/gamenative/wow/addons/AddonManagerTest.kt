package app.gamenative.wow.addons

import app.gamenative.wow.addons.provider.AddonProvider
import app.gamenative.wow.addons.provider.CurseForgeProvider
import app.gamenative.wow.addons.provider.Fixtures
import app.gamenative.wow.addons.provider.Fixtures.base
import app.gamenative.wow.addons.provider.GitHubProvider
import app.gamenative.wow.addons.provider.RemoteAddon
import app.gamenative.wow.addons.provider.RemoteFile
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AddonManagerTest {
    private class FakeProvider(
        override val id: String,
        var addons: List<RemoteAddon> = emptyList(),
        var offline: Boolean = false,
    ) : AddonProvider {
        override val enabled = true
        val gets = mutableListOf<String>()

        private fun check() {
            if (offline) throw IOException("offline")
        }

        override suspend fun search(query: String, page: Int): List<RemoteAddon> {
            check()
            return addons.filter { it.name.contains(query, ignoreCase = true) }
        }

        override suspend fun popular(page: Int): List<RemoteAddon> {
            check()
            return addons
        }

        override suspend fun get(projectId: String): RemoteAddon? {
            check()
            gets += projectId
            return addons.firstOrNull { it.projectId == projectId }
        }

        override suspend fun getMany(ids: List<String>): List<RemoteAddon> {
            check()
            return addons.filter { it.projectId in ids }
        }
    }

    private val server = MockWebServer()
    private val zips = mutableMapOf<String, ByteArray>()
    private val jsonRoutes = mutableMapOf<String, String>()
    private val requested = mutableListOf<String>()
    private lateinit var root: File
    private lateinit var addonsDir: File
    private lateinit var db: AddonDb
    private val cf = FakeProvider("curseforge")
    private val gh = FakeProvider("github")

    @Before
    fun setUp() {
        server.dispatcher = Fixtures.dispatcher { req ->
            val path = req.url.encodedPath
            synchronized(requested) { requested += path }
            zips[path]?.let { MockResponse.Builder().body(Buffer().write(it)).build() }
                ?: jsonRoutes[path]?.let { Fixtures.json(it) }
        }
        server.start()
        root = Files.createTempDirectory("manager").toFile()
        addonsDir = File(root, "_forever_/Interface/AddOns").apply { mkdirs() }
        db = AddonDb.forAddonsDir(addonsDir)
    }

    @After
    fun tearDown() {
        server.close()
        root.deleteRecursively()
    }

    private fun manager(vararg providers: AddonProvider = arrayOf(cf, gh)) =
        AddonManager(addonsDir, db, providers.toList(), OkHttpClient())

    /** Serves a zip with one addon folder and returns its URL. */
    private fun serveAddon(folder: String, toc: String = "## Interface: 16001\n## Title: $folder\n"): String {
        zips["/zips/$folder.zip"] = TestZips.addon(folder, toc)
        return "${server.base()}/zips/$folder.zip"
    }

    private fun file(id: String, url: String = "", deps: List<SourceRef> = emptyList()) = RemoteFile(id, "v$id", url, deps)

    private fun remote(
        provider: String,
        projectId: String,
        name: String,
        author: String = "Author",
        downloads: Long = 0,
        latest: Map<AddonFlavor, RemoteFile> = emptyMap(),
    ) = RemoteAddon(provider, projectId, name, "", author, null, downloads, latest, null)

    private fun record(
        id: String,
        folders: List<String>,
        flavor: AddonFlavor,
        source: SourceRef?,
        version: String? = "1",
        name: String = folders.first(),
    ) = InstalledAddon(id, name, folders, version, flavor, source, 1)

    private fun installedOnDisk(record: InstalledAddon): InstalledAddon {
        record.folders.forEach {
            File(addonsDir, it).mkdirs()
            File(addonsDir, "$it/$it.toc").writeText("## Title: $it\n")
        }
        db.save(db.load() + record)
        return record
    }

    @Test
    fun searchMergesDuplicatesAcrossProviders() = runBlocking {
        cf.addons = listOf(
            remote("curseforge", "1", "Questie", "AeroScripts", 1_000, mapOf(AddonFlavor.FALLBACK to file("c1"))),
            remote("curseforge", "2", "Bagnon", "Jaliborc", 500, mapOf(AddonFlavor.FALLBACK to file("c2"))),
        )
        gh.addons = listOf(
            remote("github", "q", "Questie ", "aeroscripts, Logon", 10, mapOf(AddonFlavor.MAIN to file("w1"))),
            remote("github", "b", "Bagnon", "Jaliborc", 900, mapOf(AddonFlavor.FALLBACK to file("w2"))),
        )

        val results = manager().search("")

        assertEquals(2, results.size)
        val questie = results.single { it.remote.name.trim() == "Questie" }
        assertEquals("github", questie.remote.provider) // the source with a Forever file wins
        assertEquals(listOf("github", "curseforge"), questie.sources)
        assertEquals(AddonFlavor.MAIN, questie.bestFlavor)
        val bagnon = results.single { it.remote.name == "Bagnon" }
        assertEquals("github", bagnon.remote.provider) // most downloads wins without Forever
        assertEquals(listOf("github", "curseforge"), bagnon.sources)
        // Forever results are listed first.
        assertEquals(questie, results.first())
    }

    @Test
    fun searchMergesSameAddonDespiteAuthorAndSuffixDifferences() = runBlocking {
        cf.addons = listOf(
            remote("curseforge", "1", "BigWigs (Boss Timers & Tools)", "Funkydude", 900, mapOf(AddonFlavor.FALLBACK to file("c1"))),
            remote("curseforge", "2", "Deadly Boss Mods", "MysticalOS", 800, mapOf(AddonFlavor.FALLBACK to file("c2"))),
        )
        gh.addons = listOf(
            remote("github", "bw", "BigWigs", "BigWigsMods", 10, mapOf(AddonFlavor.MAIN to file("w1"))),
            remote("github", "dbm", "Deadly Boss Mods", "DeadlyBossMods", 10, mapOf(AddonFlavor.MAIN to file("w2"))),
            remote("github", "dbmd", "Deadly Boss Mods - Dungeons", "DeadlyBossMods", 5, mapOf(AddonFlavor.MAIN to file("w3"))),
        )
        val results = manager().search("")
        assertEquals(3, results.size)
        assertEquals(listOf("github", "curseforge"), results.single { it.remote.projectId == "bw" }.sources)
        assertEquals(listOf("github", "curseforge"), results.single { it.remote.projectId == "dbm" }.sources)
    }

    @Test
    fun classicOnlyAddonIsMarkedClassic() = runBlocking {
        cf.addons = listOf(remote("curseforge", "1", "OldThing", latest = mapOf(AddonFlavor.FALLBACK to file("c1"))))
        val listing = manager().search("old").single()
        assertEquals(AddonFlavor.FALLBACK, listing.bestFlavor)
        assertNull(listing.installed)
        assertFalse(listing.updateAvailable)
    }

    @Test
    fun includeClassicFalseHidesClassic() = runBlocking {
        cf.addons = listOf(
            remote("curseforge", "1", "OldThing", latest = mapOf(AddonFlavor.FALLBACK to file("c1"))),
            remote("curseforge", "2", "NewThing", latest = mapOf(AddonFlavor.MAIN to file("f2"), AddonFlavor.FALLBACK to file("c2"))),
        )
        assertEquals(listOf("NewThing"), manager().search("thing", includeClassic = false).map { it.remote.name })
        assertEquals(listOf("NewThing"), manager().popular(includeClassic = false).map { it.remote.name })
        assertEquals(2, manager().popular().size)
    }

    @Test
    fun installResolvesDependencies() = runBlocking {
        installedOnDisk(record("curseforge:libd", listOf("LibD"), AddonFlavor.MAIN, SourceRef("curseforge", "libd", "d1")))
        zips["/zips/LibD.zip"] = TestZips.addon("LibD")
        cf.addons = listOf(
            remote(
                "curseforge", "a", "AddonA",
                latest = mapOf(
                    AddonFlavor.MAIN to file(
                        "a1", serveAddon("AddonA"),
                        listOf(SourceRef("curseforge", "libb"), SourceRef("curseforge", "libd"), SourceRef("curseforge", "a")),
                    ),
                ),
            ),
            remote(
                "curseforge", "libb", "LibB",
                latest = mapOf(
                    AddonFlavor.MAIN to file("b1", serveAddon("LibB"), listOf(SourceRef("curseforge", "libc"))),
                ),
            ),
            // LibC depends back on LibB: a cycle.
            remote(
                "curseforge", "libc", "LibC",
                latest = mapOf(
                    AddonFlavor.FALLBACK to file("c1", serveAddon("LibC", "## Interface: 11507\n"), listOf(SourceRef("curseforge", "libb"))),
                ),
            ),
        )

        val result = manager().install(cf.addons.first())

        assertEquals("curseforge:a", result.id)
        assertEquals(listOf("AddonA"), result.folders)
        assertEquals(SourceRef("curseforge", "a", "a1"), result.source)
        assertEquals(AddonFlavor.MAIN, result.flavor)
        val records = db.load().associateBy { it.id }
        assertEquals(setOf("curseforge:libd", "curseforge:a", "curseforge:libb", "curseforge:libc"), records.keys)
        assertEquals(AddonFlavor.FALLBACK, records.getValue("curseforge:libc").flavor)
        listOf("AddonA", "LibB", "LibC").forEach { assertTrue(it, File(addonsDir, "$it/$it.toc").isFile) }
        assertFalse("/zips/LibD.zip" in requested)
        assertFalse("libd" in cf.gets)
        // No download leftovers.
        assertTrue(root.walkTopDown().none { it.name.endsWith(".zip") })
    }

    @Test
    fun installRefusesDisabledDistribution() = runBlocking {
        val locked = remote("curseforge", "x", "Locked", latest = mapOf(AddonFlavor.FALLBACK to file("x1", "")))
        val error = runCatching { manager().install(locked) }.exceptionOrNull()
        assertTrue(error is IOException)
        assertTrue(db.load().isEmpty())
    }

    @Test
    fun updateDetectsClassicToForeverSwitch() = runBlocking {
        val questie = installedOnDisk(
            record("curseforge:1", listOf("Questie"), AddonFlavor.FALLBACK, SourceRef("curseforge", "1", "5000"), version = "v5000"),
        )
        cf.addons = listOf(remote("curseforge", "1", "Questie", latest = mapOf(AddonFlavor.FALLBACK to file("5000", serveAddon("Questie")))))
        assertTrue(manager().checkUpdates().isEmpty())

        cf.addons = listOf(
            remote(
                "curseforge", "1", "Questie",
                latest = mapOf(AddonFlavor.FALLBACK to file("5000"), AddonFlavor.MAIN to file("5001", serveAddon("Questie"))),
            ),
        )
        val updates = manager().checkUpdates()
        val listing = updates.single()
        assertTrue(listing.updateAvailable)
        assertEquals(questie, listing.installed)
        assertEquals(AddonFlavor.MAIN, listing.bestFlavor)

        val updated = manager().update(questie)
        assertEquals(AddonFlavor.MAIN, updated.flavor)
        assertEquals("5001", updated.source!!.fileId)
        assertEquals(listOf(updated), db.load())
        assertTrue(manager().checkUpdates().isEmpty())
    }

    @Test
    fun updateAllUpdatesEverythingOutdated() = runBlocking {
        installedOnDisk(InstalledAddon("curseforge:1", "A", listOf("A"), "v1", AddonFlavor.MAIN, SourceRef("curseforge", "1", "1"), 1))
        installedOnDisk(InstalledAddon("curseforge:2", "B", listOf("B"), "v1", AddonFlavor.MAIN, SourceRef("curseforge", "2", "1"), 1))
        cf.addons = listOf(
            remote("curseforge", "1", "A", latest = mapOf(AddonFlavor.MAIN to file("2", serveAddon("A")))),
            remote("curseforge", "2", "B", latest = mapOf(AddonFlavor.MAIN to file("1", serveAddon("B")))),
        )
        val updated = manager().updateAll()
        assertEquals(listOf("curseforge:1"), updated.map { it.id })
        assertEquals("2", db.load().single { it.id == "curseforge:1" }.source!!.fileId)
    }

    @Test
    fun removeKeepsSharedFolders() = runBlocking {
        val a =
            installedOnDisk(record("curseforge:a", listOf("A", "Libs", "!BugGrabber"), AddonFlavor.MAIN, SourceRef("curseforge", "a")))
        val b =
            installedOnDisk(record("curseforge:b", listOf("B", "Libs", "!BugGrabber"), AddonFlavor.MAIN, SourceRef("curseforge", "b")))

        manager().remove(a)

        assertFalse(File(addonsDir, "A").exists())
        assertTrue(File(addonsDir, "Libs").isDirectory)
        assertTrue(File(addonsDir, "!BugGrabber").isDirectory)
        assertTrue(File(addonsDir, "B").isDirectory)
        assertEquals(listOf(b), db.load())

        manager().remove(b)
        assertTrue(addonsDir.listFiles()!!.isEmpty())
        assertTrue(db.load().isEmpty())
    }

    @Test
    fun removeNeverTouchesPathsOutsideAddons() = runBlocking {
        val outside = File(root, "_forever_/WTF").apply { mkdirs() }
        val evil = InstalledAddon("x", "X", listOf("../../WTF", "/abs"), null, AddonFlavor.OTHER, null, 1)
        db.save(listOf(evil))
        manager().remove(evil)
        assertTrue(outside.isDirectory)
    }

    @Test
    fun checkUpdatesOfflineReturnsEmpty() = runBlocking {
        installedOnDisk(InstalledAddon("curseforge:1", "A", listOf("A"), "v1", AddonFlavor.MAIN, SourceRef("curseforge", "1", "1"), 1))
        cf.addons = listOf(remote("curseforge", "1", "A", latest = mapOf(AddonFlavor.MAIN to file("2", serveAddon("A")))))
        cf.offline = true
        gh.offline = true

        assertTrue(manager().checkUpdates().isEmpty())
        assertTrue(manager().search("a").isEmpty())
        // Installed addons are still listed from disk.
        assertEquals(listOf("A"), manager().installed().map { it.installed!!.name })
    }

    @Test
    fun installedListsLocalAddonsFoundOnDisk() = runBlocking {
        File(addonsDir, "Loose").mkdirs()
        File(addonsDir, "Loose/Loose.toc").writeText("## Interface: 11507\n## Title: Loose Addon\n")
        val listing = manager().installed().single()
        assertEquals("Loose Addon", listing.installed!!.name)
        assertEquals(AddonFlavor.FALLBACK, listing.bestFlavor)
        assertFalse(listing.updateAvailable)
        assertEquals("local:Loose", db.load().single().id)
    }

    @Test
    fun localAddonDescribesItselfFromItsToc() = runBlocking {
        File(addonsDir, "Loose").mkdirs()
        File(addonsDir, "Loose/Loose.toc").writeText("## Interface: 11507\n## Title: Loose\n## Notes: |cff00ff00Tracks|r your bags\n## Author: Someone\n")
        val remote = manager().installed().single().remote
        assertEquals("Tracks your bags", remote.summary)
        assertEquals("Someone", remote.author)
        assertTrue(remote.screenshots.isEmpty())
    }

    @Test
    fun tocNotesFallsBackToEnUs() {
        assertEquals("Hello", tocNotes(TocParser.parse("A", "A.toc", "## Notes-enUS: Hello\n")))
        assertEquals("", tocNotes(null))
    }

    @Test
    fun installFromGitHubUrl() = runBlocking {
        jsonRoutes["/repos/me/Foo/releases/latest"] = """
            {"tag_name":"1.0","name":"Foo","assets":[
              {"id":11,"name":"Foo-1.0-classic.zip","content_type":"application/zip","browser_download_url":"${server.base()}/zips/Classic.zip"},
              {"id":12,"name":"Foo-1.0-forever.zip","content_type":"application/zip","browser_download_url":"${server.base()}/zips/Foo.zip"}]}
        """.trimIndent()
        serveAddon("Foo")
        val github = GitHubProvider(OkHttpClient(), apiBase = server.base(), catalogUrl = "${server.base()}/no-catalog.json")

        val result = manager(cf, github).installFromUrl("https://github.com/me/Foo/releases")

        assertEquals("github:me/Foo", result.id)
        assertEquals(SourceRef("github", "me/Foo", "12"), result.source)
        assertEquals(listOf("Foo"), result.folders)
        assertEquals(AddonFlavor.MAIN, result.flavor)
        assertTrue(File(addonsDir, "Foo/Foo.toc").isFile)
        assertFalse("/zips/Classic.zip" in requested)
    }

    @Test
    fun installFromDirectZipUrl(): Unit = runBlocking {
        val path = serveAddon("Zipped", "## Interface: 11507\n## Title: Zipped Thing\n## Version: 3.2\n").removePrefix(server.base())
        val rewrite = Interceptor { chain ->
            val real = server.base().toHttpUrl()
            chain.proceed(chain.request().newBuilder().url(chain.request().url.newBuilder().scheme(real.scheme).host(real.host).port(real.port).build()).build())
        }
        val url = "https://addons.example.test$path"
        val result = AddonManager(addonsDir, db, listOf(cf, gh), OkHttpClient.Builder().addInterceptor(rewrite).build()).installFromUrl(url)
        assertEquals("Zipped Thing", result.name)
        assertEquals("3.2", result.version)
        assertEquals(SourceRef("url", url), result.source)
        assertEquals(AddonFlavor.FALLBACK, result.flavor)
        assertTrue(File(addonsDir, "Zipped/Zipped.toc").isFile)
    }

    @Test
    fun installFromUrlRefusesPlainHttpAndNonUrls(): Unit = runBlocking {
        val url = serveAddon("Zipped")
        assertThrows(IllegalArgumentException::class.java) { runBlocking { manager().installFromUrl(url) } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { manager().installFromUrl("not a url") } }
        assertTrue(addonsDir.listFiles()!!.isEmpty())
    }

    @Test
    fun installFromZipFileInstallsAnAddonItCantIdentify() = runBlocking {
        val zip = TestZips.write(File(root, "picked.zip"), TestZips.text(
            "Hello-main/Hello.toc" to "## Interface: 16001\n## Title: Hello There\n## Version: 2.0\n",
            "Hello-main/core.lua" to "--",
        ))
        val result = manager().installFromZip(zip).single()
        assertEquals("local:Hello", result.id)
        assertEquals("Hello There", result.name)
        assertTrue(File(addonsDir, "Hello/core.lua").isFile)
        assertEquals(listOf("local:Hello"), db.load().map { it.id })
    }

    @Test
    fun installFromZipFileThenSuggestsAProjectByName() = runBlocking {
        cf.addons = listOf(remote("curseforge", "77", "Hello There", latest = mapOf(AddonFlavor.MAIN to file("c1"))))
        val zip = TestZips.write(File(root, "picked.zip"), TestZips.text(
            "Hello-main/Hello.toc" to "## Interface: 16001\n## Title: Hello There\n## Version: 2.0\n",
            "Hello-main/core.lua" to "--",
        ))
        val m = manager()
        m.installFromZip(zip)
        val record = m.installed().single().installed!!
        assertFalse(record.linked)
        assertEquals("77", record.suggestion!!.projectId)
    }

    @Test
    fun installFromZipFileReplacesTheCopyItOverwrites() = runBlocking {
        installedOnDisk(record("curseforge:9", listOf("Hello"), AddonFlavor.MAIN, SourceRef("curseforge", "9", "f1")))
        val zip = TestZips.write(File(root, "picked.zip"), TestZips.addon("Hello", "## Interface: 16001\n## Title: Hello\n## X-Curse-Project-ID: 10\n"))
        manager().installFromZip(zip)
        assertEquals(listOf("curseforge:10"), db.load().map { it.id })
    }

    @Test
    fun installFromZipFileReplacesTheSameAddonInAnOldFolder() = runBlocking {
        val toc = "## Interface: 16001\n## Title: Foo\n## X-Curse-Project-ID: 123\n"
        // An earlier import installed Foo/Foo_Forever.toc as Foo_Forever.
        File(addonsDir, "Foo_Forever").mkdirs()
        File(addonsDir, "Foo_Forever/Foo_Forever.toc").writeText(toc)
        installedOnDisk(record("local:Other", listOf("Other"), AddonFlavor.MAIN, null))
        manager().installed()
        assertEquals(listOf("Foo_Forever"), db.load().single { it.id == "curseforge:123" }.folders)

        val zip = TestZips.write(File(root, "picked.zip"), TestZips.text("Foo/Foo_Forever.toc" to toc, "Foo/core.lua" to "--"))
        val result = manager().installFromZip(zip).single()

        assertEquals("curseforge:123", result.id)
        assertEquals(listOf("Foo"), result.folders)
        assertFalse(File(addonsDir, "Foo_Forever").exists())
        assertTrue(File(addonsDir, "Other").isDirectory)
        assertEquals(setOf("local:Other", "curseforge:123"), db.load().map { it.id }.toSet())
        assertEquals(2, manager().installed().size)
    }

    @Test
    fun installFromZipFileOfOneModuleKeepsTheRestOfTheAddon() = runBlocking {
        // DBM ships several folders under one CurseForge project; a zip may hold only one of them.
        installedOnDisk(record("curseforge:3358", listOf("DBM-Core", "DBM-GUI"), AddonFlavor.MAIN, SourceRef("curseforge", "3358")))
        val toc = "## Interface: 16001\n## Title: DBM Raids\n## X-Curse-Project-ID: 3358\n"
        val zip = TestZips.write(File(root, "module.zip"), TestZips.text("DBM-Raids/DBM-Raids.toc" to toc, "DBM-Raids/core.lua" to "--"))

        manager().installFromZip(zip)

        assertTrue(File(addonsDir, "DBM-Core").isDirectory)
        assertTrue(File(addonsDir, "DBM-GUI").isDirectory)
        val dbm = db.load().single { it.id == "curseforge:3358" }
        assertEquals(setOf("DBM-Core", "DBM-GUI", "DBM-Raids"), dbm.folders.toSet())
        assertEquals(1, manager().installed().size)
    }

    @Test
    fun updateWithTheListedVersionSkipsAnotherLookupAndReportsProgress() = runBlocking {
        val a = installedOnDisk(InstalledAddon("curseforge:1", "A", listOf("A"), "v1", AddonFlavor.MAIN, SourceRef("curseforge", "1", "1"), 1))
        cf.addons = listOf(remote("curseforge", "1", "A", latest = mapOf(AddonFlavor.MAIN to file("2", serveAddon("A")))))
        val listing = manager().checkUpdates().single()
        val steps = mutableListOf<AddonManager.Step>()

        val updated = manager().update(a, listing.remote) { steps += it }

        assertEquals("2", updated.source!!.fileId)
        assertTrue("asked the source again: ${cf.gets}", cf.gets.isEmpty())
        val downloads = steps.filterIsInstance<AddonManager.Step.Downloading>()
        assertTrue(downloads.isNotEmpty())
        assertEquals(downloads.last().total, downloads.last().bytes)
        assertEquals(AddonManager.Step.Unpacking, steps.last())
    }

    @Test
    fun updateAllRunsSideBySideAndUpdatesEach() = runBlocking {
        (1..5).forEach { n ->
            installedOnDisk(InstalledAddon("curseforge:$n", "A$n", listOf("A$n"), "v1", AddonFlavor.MAIN, SourceRef("curseforge", "$n", "1"), 1))
        }
        cf.addons = (1..5).map { n -> remote("curseforge", "$n", "A$n", latest = mapOf(AddonFlavor.MAIN to file("2", serveAddon("A$n")))) }

        val updated = manager().updateAll()

        assertEquals((1..5).map { "curseforge:$it" }.toSet(), updated.map { it.id }.toSet())
        assertTrue(db.load().all { it.source!!.fileId == "2" })
        assertEquals(5, db.load().size)
    }

    @Test
    fun forgeCdnDownloadSendsTheKeyOnlyToThatHost() = runBlocking {
        zips["/files/1/1/Cdn.zip"] = TestZips.addon("Cdn")
        val seen = mutableListOf<Pair<String, String?>>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            seen += req.url.host to req.header("x-api-key")
            val real = server.base().toHttpUrl()
            val url = req.url.newBuilder().scheme(real.scheme).host(real.host).port(real.port).build()
            chain.proceed(req.newBuilder().url(url).build())
        }.build()
        val curse = CurseForgeProvider("secret-key", client)
        val mgr = AddonManager(addonsDir, db, listOf(curse, gh), client)
        mgr.installFromUrl("https://edge.forgecdn.net/files/1/1/Cdn.zip")
        mgr.installFromUrl("https://example.com/files/1/1/Cdn.zip")
        assertEquals("edge.forgecdn.net" to "secret-key", seen[0])
        assertEquals("example.com" to null, seen[1])
    }

    @Test
    fun curseForgeAddonWithoutTheProviderOpensItsPage() = runBlocking {
        File(addonsDir, "Questie").mkdirs()
        File(addonsDir, "Questie/Questie.toc").writeText(
            "## Interface: 16001\n## Title: Questie\n## X-Curse-Project-ID: 334372\n## X-Website: https://www.curseforge.com/wow/addons/questie\n",
        )
        File(addonsDir, "Locked").mkdirs()
        File(addonsDir, "Locked/Locked.toc").writeText("## Interface: 16001\n## Title: Locked\n## X-Curse-Project-ID: 4444\n")
        val rows = manager(gh).installed().associateBy { it.installed!!.folders.single() }
        assertEquals("https://www.curseforge.com/wow/addons/questie", rows.getValue("Questie").pages["curseforge"])
        assertEquals("https://www.curseforge.com/wow/addons/4444", rows.getValue("Locked").pages["curseforge"])
    }

    @Test
    fun foreverGoCannotBeRemovedOrReplaced() = runBlocking {
        val toc = File(addonsDir, "ForeverGo/ForeverGo.toc")
        toc.parentFile!!.mkdirs()
        toc.writeText("original\n")
        val record = manager().installed().single().installed!!
        assertTrue(record.bundled)
        assertThrows(BundledAddonProtected::class.java) { runBlocking { manager().remove(record) } }
        assertThrows(BundledAddonProtected::class.java) { runBlocking { manager().update(record) } }
        assertEquals("original\n", toc.readText())

        val zip = TestZips.write(
            File(root, "fg.zip"),
            TestZips.text(
                "ForeverGo-main/ForeverGo.toc" to "## Interface: 16001\n## Title: ForeverGo\n## Version: 9\n",
                "ForeverGo-main/core.lua" to "--",
                "Hello/Hello.toc" to "## Title: Hello\n",
                "Hello/core.lua" to "--",
            ),
        )
        assertThrows(BundledAddonProtected::class.java) { runBlocking { manager().installFromZip(zip) } }
        assertEquals("original\n", toc.readText())
        assertFalse(File(addonsDir, "Hello").exists())

        zips["/zips/ForeverGo.zip"] = TestZips.addon("ForeverGo", "## Interface: 16001\n## Title: ForeverGo\n## Version: 9\n")
        val rewrite = Interceptor { chain ->
            val real = server.base().toHttpUrl()
            val url = chain.request().url.newBuilder().scheme(real.scheme).host(real.host).port(real.port).build()
            chain.proceed(chain.request().newBuilder().url(url).build())
        }
        val mgr = AddonManager(addonsDir, db, listOf(cf, gh), OkHttpClient.Builder().addInterceptor(rewrite).build())
        assertThrows(BundledAddonProtected::class.java) { runBlocking { mgr.installFromUrl("https://example.com/zips/ForeverGo.zip") } }
        assertEquals("original\n", toc.readText())
    }
}
