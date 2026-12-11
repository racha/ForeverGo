package app.gamenative.wow.touch

import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchAddonInstallerTest {
    private fun saved(dir: File, name: String, text: String) = File(dir, "SavedVariables").apply { mkdirs() }.let { File(it, name).apply { writeText(text) } }

    @Test fun oldSavedVariablesAreRenamedForAccountAndCharacters() {
        val accounts = Files.createTempDirectory("wtf").toFile()
        val account = File(accounts, "ME")
        val char = File(account, "Realm/Hero")
        saved(account, "ForeverywhereTouch.lua", "old account")
        saved(account, "ForeverywhereTouch.lua.bak", "old bak")
        saved(char, "ForeverywhereTouch.lua", "old char")

        TouchAddonInstaller.renameSavedVariables(accounts)

        assertEquals("old account", File(account, "SavedVariables/ForeverGo.lua").readText())
        assertEquals("old bak", File(account, "SavedVariables/ForeverGo.lua.bak").readText())
        assertEquals("old char", File(char, "SavedVariables/ForeverGo.lua").readText())
        assertFalse(File(account, "SavedVariables/ForeverywhereTouch.lua").exists())
        assertFalse(File(char, "SavedVariables/ForeverywhereTouch.lua").exists())
    }

    @Test fun aMissingAddonFolderIsSkippedNotTheRest() {
        val addOns = Files.createTempDirectory("addons").toFile()
        val assets = mockk<android.content.res.AssetManager>()
        every { assets.list(any()) } returns emptyArray()
        every { assets.list("wow/addons/ForeverGo") } returns arrayOf("Core.lua")
        every { assets.list("wow/addons/ForeverGo_Controller") } returns arrayOf("Controller.lua")
        every { assets.open(any()) } answers { "-- ${firstArg<String>()}".byteInputStream() }
        val context = mockk<android.content.Context> { every { this@mockk.assets } returns assets }

        TouchAddonInstaller.installFolders(context, addOns)

        assertTrue(File(addOns, "ForeverGo/Core.lua").exists())
        assertFalse("no ForeverGo_Touch assets: skipped", File(addOns, "ForeverGo_Touch").exists())
        assertEquals("-- wow/addons/ForeverGo_Controller/Controller.lua", File(addOns, "ForeverGo_Controller/Controller.lua").readText())
    }

    @Test fun existingForeverGoFileIsNeverOverwritten() {
        val accounts = Files.createTempDirectory("wtf").toFile()
        val account = File(accounts, "ME")
        val old = saved(account, "ForeverywhereTouch.lua", "old")
        val new = saved(account, "ForeverGo.lua", "new")

        TouchAddonInstaller.renameSavedVariables(accounts)

        assertEquals("new", new.readText())
        assertTrue(old.exists())
        assertEquals("old", old.readText())
    }

    @Test fun heartbeatRefreshesEvery480sUntilTheGameEnds() {
        val settings = File(Files.createTempDirectory("ForeverGo").toFile(), "Settings.lua").apply { writeText("ForeverGoAppSettings = {\n\theartbeat = 100,\n}\n") }
        val executor = mockk<ScheduledExecutorService>()
        val future = mockk<ScheduledFuture<Any>>(relaxed = true)
        val task = slot<Runnable>()
        every { executor.scheduleAtFixedRate(capture(task), any(), any(), any()) } returns future
        var clock = 500L

        TouchHeartbeat.start(settings, executor) { clock }
        verify { executor.scheduleAtFixedRate(any(), 480, 480, TimeUnit.SECONDS) }
        task.captured.run()
        assertTrue(settings.readText().contains("\theartbeat = 500,"))
        clock = 980
        task.captured.run()
        assertTrue(settings.readText().contains("\theartbeat = 980,"))

        TouchHeartbeat.stop()
        verify { future.cancel(false) }
    }

    @Test fun heartbeatRewritesOnlyItsLineAtomically() {
        val dir = Files.createTempDirectory("ForeverGo").toFile()
        val before = "-- GENERATED\r\nForeverGoAppSettings = {\n\tstamp = 7,\n\theartbeat = 100,\n\tkeys = { heartbeat = 3 },\n}\n"
        val settings = File(dir, "Settings.lua").apply { writeText(before) }

        TouchHeartbeat.beat(settings, 1765300000)

        assertEquals(before.replace("\theartbeat = 100,", "\theartbeat = 1765300000,"), settings.readText())
        assertEquals(listOf("Settings.lua"), dir.list()!!.toList())
        val neutral = File(dir, "Neutral.lua").apply { writeText("-- no settings\n") }
        TouchHeartbeat.beat(neutral, 1)
        assertEquals("-- no settings\n", neutral.readText())
    }
}
