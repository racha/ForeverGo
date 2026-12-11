package app.gamenative.wow.touch

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.gamenative.wow.product.GameAccounts
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TouchSettingsSyncTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val screen = TouchScreen(3120, 1440, 3.75f, 2.89f)

    // The shape the client writes for the hub's settings (Core.lua ns.Set) to WTF/Account/<account>/SavedVariables/ForeverGo.lua.
    private fun saved(imported: Boolean = true, wheelAt: Long = 2000) = """
        ForeverGoDB = {
        	["settings"] = {
        		["values"] = {
        			["dockLeft"] = false,
        			["windowScale"] = 1.4,
        			["wheel"] = false,
        			["stick"] = false,
        			["beacon"] = "yes",
        		},
        		["at"] = {
        			["dockLeft"] = 1500,
        			["windowScale"] = 1600,
        			["wheel"] = $wheelAt,
        		},
        		["imported"] = $imported,
        	},
        	["v"] = 1,
        }
    """.trimIndent()

    private fun wtf(text: String) = Files.createTempDirectory("wtf").toFile().also { File(it, "Account/ME/SavedVariables").apply { mkdirs() }.resolve("ForeverGo.lua").writeText(text) }

    private fun lua() = TouchSettingsLua.render(context, true, screen)

    @Before fun clean() {
        context.getSharedPreferences("wow_settings", Context.MODE_PRIVATE).edit().clear().commit()
        GameAccounts.chosen = null
    }

    @Test fun readsTheHubSettings() {
        val settings = TouchSettingsSync.read(saved())!!
        assertTrue(settings.imported)
        assertEquals(false, settings.values["dockLeft"])
        assertEquals(1.4, settings.values["windowScale"])
        assertEquals(2000L, settings.at["wheel"])
        assertNull(TouchSettingsSync.read("ForeverGoDB = { [\"keys\"] = { [\"stamp\"] = 1 } }"))
    }

    @Test fun sharedLastChangeWinsAndATieStaysTheApps() {
        val settings = TouchSettingsSync.read(saved())!!
        assertEquals(false to 2000L, TouchSettingsSync.changes(settings) { 1999L }[TouchOption.WHEEL])
        assertFalse(TouchOption.WHEEL in TouchSettingsSync.changes(settings) { 2000L })
        assertFalse(TouchOption.WHEEL in TouchSettingsSync.changes(settings) { 2001L })
    }

    @Test fun addonKeysMirrorOnlyAfterTheImportAndAppKeysNever() {
        val after = TouchSettingsSync.changes(TouchSettingsSync.read(saved())!!) { 0L }
        assertEquals(false to 1500L, after[TouchOption.DOCK_LEFT])
        assertEquals(1.4f to 1600L, after[TouchOption.WINDOW_SCALE])
        // Not set in game: back to the default. A wrong type reads as unset.
        assertEquals(null to 0L, after[TouchOption.BAGS])
        assertEquals(null to 0L, after[TouchOption.BEACON])
        assertFalse(TouchOption.STICK in after)
        val before = TouchSettingsSync.changes(TouchSettingsSync.read(saved(imported = false))!!) { 0L }
        assertEquals(setOf(TouchOption.WHEEL), before.keys)
    }

    @Test fun gameChangeNewerThanTheAppsIsAdoptedWithoutBumpingTheStamp() {
        TouchSettings.set(context, TouchOption.STICK, true)
        val stamp = TouchSettings.stamp(context)
        TouchSettingsSync.syncFromDisk(context, wtf(saved(wheelAt = System.currentTimeMillis() / 1000 + 60)))

        assertEquals(stamp, TouchSettings.stamp(context))
        assertFalse(TouchSettings.bool(context, TouchOption.WHEEL))
        assertFalse(TouchSettings.bool(context, TouchOption.DOCK_LEFT))
        assertEquals(1.4f, TouchSettings.float(context, TouchOption.WINDOW_SCALE), 1e-4f)
        assertTrue(TouchSettings.bool(context, TouchOption.STICK))
        assertTrue(lua().contains("\t\twheel = { v = false, at = ${TouchSettings.at(context, TouchOption.WHEEL)} },"))
    }

    @Test fun appChangeNewerThanTheGamesWins() {
        TouchSettings.set(context, TouchOption.WHEEL, true)
        val at = TouchSettings.at(context, TouchOption.WHEEL)
        assertTrue(at > 2000L)
        TouchSettingsSync.syncFromDisk(context, wtf(saved()))

        assertTrue(TouchSettings.bool(context, TouchOption.WHEEL))
        assertTrue(lua().contains("\t\twheel = { v = true, at = $at },"))
    }

    @Test fun onlyAppKeysBumpTheStamp() {
        TouchSettings.set(context, TouchOption.WHEEL, false)
        TouchSettings.set(context, TouchOption.DOCK_LEFT, false)
        assertEquals(0, TouchSettings.stamp(context))
        TouchSettings.set(context, TouchOption.HAPTICS, false)
        assertEquals(1, TouchSettings.stamp(context))
    }

    @Test fun appKeyChangeLeavesTheAddonSideAlone() {
        TouchSettings.setImported(context)
        val before = lua().lines()
        TouchSettings.set(context, TouchOption.HAPTICS, false)
        val changed = lua().lines().filterIndexed { i, line -> line != before[i] }

        assertEquals(listOf("\tstamp = 1,", "\t\thaptics = false,"), changed)
    }

    @Test fun importIsSentOnceUntilTheAddonTookIt() {
        TouchSettings.mirror(context, TouchOption.DOCK_LEFT, false, 0)
        TouchSettings.mirror(context, TouchOption.HUD, true, 0)
        assertTrue(lua().contains("\timport = {\n\t\tdockLeft = false,\n\t},"))

        TouchSettingsSync.syncFromDisk(context, wtf(saved(imported = false)))
        assertTrue(lua().contains("\timport = {"))

        TouchSettingsSync.syncFromDisk(context, wtf(saved()))
        assertTrue(TouchSettings.imported(context))
        assertFalse(lua().contains("import ="))
    }
}
