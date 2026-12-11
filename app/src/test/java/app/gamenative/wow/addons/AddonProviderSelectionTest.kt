package app.gamenative.wow.addons

import java.io.File
import org.junit.Test
import okhttp3.Protocol
import okhttp3.Response
import java.nio.file.Files
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody

class AddonProviderSelectionTest {
    @Test
    fun blankKeyUsesTheCatalogAndNeverCallsTheProxy() = runBlocking {
        val hosts = mutableListOf<String>()
        val http = client(hosts)
        val providers = addonProviders("", "", AddonTarget.FOREVER, http)
        assertEquals(listOf(ProviderIds.GITHUB), providers.map { it.id })
        val root = Files.createTempDirectory("providers").toFile()
        try {
            val addons = File(root, "Interface/AddOns").apply { mkdirs() }
            val manager = AddonManager(addons, AddonDb.forAddonsDir(addons), providers, http)
            manager.popular(category = AddonCategory.MAP)
            manager.search("quest", category = AddonCategory.QUESTS)
        } finally {
            root.deleteRecursively()
        }
        assertTrue(hosts.isNotEmpty())
        assertTrue(hosts.none { "yorudev" in it || "curseforge" in it })
    }

    @Test
    fun keyCallsCurseForgeDirectly() = runBlocking {
        val hosts = mutableListOf<String>()
        val http = client(hosts)
        val providers = addonProviders("k", "", AddonTarget.FOREVER, http)
        assertEquals(listOf(ProviderIds.CURSEFORGE, ProviderIds.GITHUB), providers.map { it.id })
        assertTrue(providers.first().enabled)
        val root = Files.createTempDirectory("providers").toFile()
        try {
            val addons = File(root, "Interface/AddOns").apply { mkdirs() }
            val manager = AddonManager(addons, AddonDb.forAddonsDir(addons), providers, http)
            manager.popular(provider = ProviderIds.CURSEFORGE)
            manager.search("quest", provider = ProviderIds.CURSEFORGE)
        } finally {
            root.deleteRecursively()
        }
        assertTrue(hosts.any { it == "api.curseforge.com" })
        assertTrue(hosts.none { "yorudev" in it })
    }

    @Test
    fun proxyCallsTheWorkerNotCurseForge() = runBlocking {
        val hosts = mutableListOf<String>()
        val keys = mutableListOf<String?>()
        val http = client(hosts, keys)
        val providers = addonProviders("", "https://cf.example.workers.dev", AddonTarget.FOREVER, http)
        assertEquals(listOf(ProviderIds.CURSEFORGE, ProviderIds.GITHUB), providers.map { it.id })
        assertTrue(providers.first().enabled)
        val root = Files.createTempDirectory("providers").toFile()
        try {
            val addons = File(root, "Interface/AddOns").apply { mkdirs() }
            val manager = AddonManager(addons, AddonDb.forAddonsDir(addons), providers, http)
            manager.popular(provider = ProviderIds.CURSEFORGE)
            manager.search("quest", provider = ProviderIds.CURSEFORGE)
        } finally {
            root.deleteRecursively()
        }
        assertTrue(hosts.isNotEmpty())
        assertTrue(hosts.all { it == "cf.example.workers.dev" })
        assertTrue(hosts.none { it == "api.curseforge.com" })
        assertTrue(keys.isNotEmpty() && keys.all { it == null })
    }

    @Test
    fun nonHttpsProxyIsIgnored() {
        val http = client(mutableListOf())
        val httpProxy = addonProviders("", "http://cf.example.workers.dev", AddonTarget.FOREVER, http)
        val bareHost = addonProviders("", "cf.example.workers.dev", AddonTarget.FOREVER, http)
        assertEquals(listOf(ProviderIds.GITHUB), httpProxy.map { it.id })
        assertEquals(listOf(ProviderIds.GITHUB), bareHost.map { it.id })
    }

    private fun client(hosts: MutableList<String>, keys: MutableList<String?> = mutableListOf()) =
        OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            hosts += req.url.host
            keys += req.header("x-api-key")
            val curse = "curseforge" in req.url.host || req.url.host.endsWith(".workers.dev")
            val json = if (curse) """{"data":[]}""" else """{"addons":[]}"""
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(json.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
}
