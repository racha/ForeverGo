package app.gamenative.wow.touch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchCVarsTest {
    @Test fun replacesWantedLinesAndKeepsTheRest() {
        val wanted = TouchCVars.wanted { it == TouchOption.AUTO_LOOT || it == TouchOption.BAGS || it == TouchOption.COMBINED_BAGS }
        assertEquals(
            mapOf("GamePadEnable" to "1", "lockActionBars" to "1", "maxFPSBk" to "8") + NAMEPLATES + mapOf("autoLootDefault" to "1", "combinedBags" to "1"),
            wanted,
        )

        val out = TouchCVars.apply(listOf("SET portal \"EU\"", "SET autolootdefault \"0\"", "SET combinedBags \"0\""), wanted).lines()
        assertTrue(out.contains("SET portal \"EU\""))
        assertTrue(out.contains("SET autoLootDefault \"1\"") && out.contains("SET combinedBags \"1\""))
        assertFalse(out.any { it.contains("\"0\"") })
    }

    @Test fun backgroundCapIsAlwaysWrittenAndForegroundIsLeftAlone() {
        val out = TouchCVars.apply(listOf("SET maxFPSBk \"30\"", "SET maxFPS \"144\""), TouchCVars.wanted { false }).lines()
        assertEquals(listOf("SET maxFPSBk \"8\""), out.filter { it.startsWith("SET maxFPSBk") })
        assertTrue(out.contains("SET maxFPS \"144\""))
        assertFalse(TouchCVars.wanted { true }.containsKey("maxFPS"))
        assertEquals(mapOf("maxFPSBk" to "8"), TouchCVars.BACKGROUND)
    }

    @Test fun combinedBagsNeedsTheBagsOption() {
        assertFalse(TouchCVars.wanted { it == TouchOption.COMBINED_BAGS }.containsKey("combinedBags"))
    }

    @Test fun padAndLockedBarsAreAlwaysWanted() {
        assertEquals(mapOf("GamePadEnable" to "1", "lockActionBars" to "1", "maxFPSBk" to "8") + NAMEPLATES, TouchCVars.wanted { false })
    }

    @Test fun interfaceStyleFollowsTheLaunchMode() {
        val all: (TouchOption) -> Boolean = { true }
        assertEquals("0", TouchCVars.wanted(SessionMode.TOUCH, all)["InputDeviceInterfaceStyle"])
        assertEquals("0", TouchCVars.wanted(SessionMode.DESKTOP, all)["InputDeviceInterfaceStyle"])
        assertEquals("1", TouchCVars.wanted(SessionMode.PAD, all)["InputDeviceInterfaceStyle"])
        SessionMode.entries.forEach { assertEquals("1", TouchCVars.wanted(it, all)["GamePadEnable"]) }
        assertFalse(TouchCVars.wanted(SessionMode.TOUCH) { it != TouchOption.TOUCH_STYLE }.containsKey("InputDeviceInterfaceStyle"))
        assertFalse(TouchCVars.wanted(SessionMode.PAD) { it != TouchOption.PAD_STYLE }.containsKey("InputDeviceInterfaceStyle"))
    }

    @Test fun touchLaunchWritesMouseStyleOverTheFirstBootPadStyle() {
        val wtf = listOf("SET GamePadEnable \"1\"", "SET InputDeviceInterfaceStyle \"1\"", "SET gxApi \"D3D11\"")
        val touch = TouchCVars.apply(wtf, TouchCVars.wanted(SessionMode.TOUCH) { true }).lines()
        assertEquals(listOf("SET InputDeviceInterfaceStyle \"0\""), touch.filter { it.startsWith("SET InputDeviceInterfaceStyle") })
        assertTrue(touch.contains("SET GamePadEnable \"1\""))
        val pad = TouchCVars.apply(touch, TouchCVars.wanted(SessionMode.PAD) { true }).lines()
        assertEquals(listOf("SET InputDeviceInterfaceStyle \"1\""), pad.filter { it.startsWith("SET InputDeviceInterfaceStyle") })
    }

    @Test fun launchModeFromUiModeAndPads() {
        assertEquals(SessionMode.TOUCH, sessionMode(UiMode.AUTO, handoff = true, pads = 0))
        assertEquals(SessionMode.PAD, sessionMode(UiMode.AUTO, handoff = true, pads = 1))
        assertEquals(SessionMode.TOUCH, sessionMode(UiMode.AUTO, handoff = false, pads = 1))
        assertEquals(SessionMode.TOUCH, sessionMode(UiMode.TOUCH, handoff = true, pads = 1))
        assertEquals(SessionMode.PAD, sessionMode(UiMode.PAD, handoff = false, pads = 0))
        assertEquals(SessionMode.DESKTOP, sessionMode(UiMode.DESKTOP, handoff = true, pads = 1))
    }

    @Test fun nameplateSizesAreWrittenAsTheClientDefault() {
        val out = TouchCVars.apply(listOf("SET nameplateSize \"5\"", "SET nameplateSelectedScale \"1.3\"", "SET gxApi \"x\""), TouchCVars.wanted { false }).lines()
        assertEquals(listOf("SET nameplateSize \"2\""), out.filter { it.startsWith("SET nameplateSize") })
        assertTrue(out.contains("SET nameplateSelectedScale \"1.2\"") && out.contains("SET nameplateMinScale \"0.8\"") && out.contains("SET nameplateMaxScale \"1\""))
        assertTrue(out.contains("SET gxApi \"x\""))
        assertFalse(out.any { it.contains("nameplateShowEnemies") })
    }

    @Test fun bigNameplatesOptionOnlyRaisesTheSize() {
        val wanted = TouchCVars.wanted { it == TouchOption.BIG_NAMEPLATES }
        assertEquals("3", wanted["nameplateSize"])
        assertEquals("1", wanted["nameplateShowEnemies"])
        assertEquals("1.2", wanted["nameplateSelectedScale"])
        assertFalse(TouchOption.BIG_NAMEPLATES.default as Boolean)
    }

    @Test fun cacheFilesOnlyGetTheNameplateLinesTheyAlreadyHave() {
        val lines = listOf("SET nameplateSize \"5\"", "SET nameplateMaxScale \"2\"", "SET gxApi \"x\"", "SET GamePadEnable \"0\"", "")
        val out = TouchCVars.replaceCached(lines, TouchCVars.wanted { false })
        assertEquals(listOf("SET nameplateSize \"2\"", "SET nameplateMaxScale \"1\"", "SET gxApi \"x\"", "SET GamePadEnable \"0\"", ""), out)
        assertEquals(out, TouchCVars.replaceCached(out, TouchCVars.wanted { false }))
    }

    @Test fun cachedSoftTargetFollowsTheOption() {
        val on = TouchCVars.wanted { it == TouchOption.FEEL_TARGETING }
        val out = TouchCVars.replaceCached(listOf("SET SoftTargetNameplateEnemy \"0\"", "SET SoftTargetIconGameObject \"0\"", "SET SoftTargetNameplateSize \"19\""), on)
        assertEquals(listOf("SET SoftTargetNameplateEnemy \"1\"", "SET SoftTargetIconGameObject \"1\"", "SET SoftTargetNameplateSize \"19\""), out)
    }

    @Test fun cachedCombinedBagsFollowsTheOption() {
        val on = TouchCVars.wanted { it == TouchOption.BAGS || it == TouchOption.COMBINED_BAGS }
        assertEquals(listOf("SET combinedBags \"1\""), TouchCVars.replaceCached(listOf("SET combinedBags \"0\""), on))
        assertEquals(listOf("SET combinedBags \"0\""), TouchCVars.replaceCached(listOf("SET combinedBags \"0\""), TouchCVars.wanted { false }))
    }

    @Test fun cacheFilesAreRewrittenOnDisk() {
        val root = createTempDir()
        val cache = java.io.File(root, "Account/acct/realm/char/config-cache.wtf").apply { parentFile.mkdirs(); writeText("SET nameplateSize \"5\"\nSET x \"1\"\n") }
        val untouched = java.io.File(root, "Account/acct/realm/char2/config-cache.wtf").apply { parentFile.mkdirs(); writeText("SET x \"1\"\n") }
        TouchCVars.override(root, TouchCVars.wanted { false }, emptyMap())
        assertEquals("SET nameplateSize \"2\"\nSET x \"1\"\n", cache.readText())
        assertEquals("SET x \"1\"\n", untouched.readText())
        root.deleteRecursively()
    }

    @Test fun snapshotNeverTakesOurValueAndFollowsChangesMadeElsewhere() {
        val ours = mapOf("autoLootDefault" to "1", "SoftTargetEnemy" to "3", "deselectOnClick" to "0")
        val first = TouchCVars.snapshot(emptyMap(), mapOf("autolootdefault" to "0", "softtargetenemy" to "3"), ours)
        assertEquals(mapOf("autoLootDefault" to "0", "SoftTargetEnemy" to null, "deselectOnClick" to null), first)
        // Our values in force (or a line the client dropped) leave it alone; a third value is the player's own change on another client.
        assertEquals(first, TouchCVars.snapshot(first, mapOf("autolootdefault" to "1", "softtargetenemy" to "3"), ours))
        val changed = TouchCVars.snapshot(first, mapOf("autolootdefault" to "1", "softtargetenemy" to "2", "deselectonclick" to "1"), ours)
        assertEquals(mapOf("autoLootDefault" to "0", "SoftTargetEnemy" to "2", "deselectOnClick" to "1"), changed)
    }

    @Test fun putBackDropsAbsentOriginalsAndOnlyConfigGetsLinesBack() {
        val lines = listOf("SET portal \"EU\"", "SET autoLootDefault \"1\"", "SET softtargetenemy \"3\"")
        val originals = mapOf("autoLootDefault" to "0", "SoftTargetEnemy" to null, "deselectOnClick" to "1")
        assertEquals(listOf("SET portal \"EU\"", "SET autoLootDefault \"0\"", "SET deselectOnClick \"1\""), TouchCVars.putBack(lines, originals, append = true))
        assertEquals(listOf("SET portal \"EU\"", "SET autoLootDefault \"0\""), TouchCVars.putBack(lines, originals, append = false))
    }

    @Test fun touchLaunchWritesOursAndExitPutsThePlayersBack() {
        val wtf = createTempDir()
        val config = java.io.File(wtf, "Config.wtf").apply { writeText("SET portal \"EU\"\nSET autoLootDefault \"0\"\nSET maxFPSBk \"30\"\n") }
        val cache = java.io.File(wtf, "Account/ACCT/config-cache.wtf").apply { parentFile.mkdirs(); writeText("SET SoftTargetIconEnemy \"0\"\nSET nameplateSize \"5\"\n") }
        val wanted = TouchCVars.wanted { it == TouchOption.FEEL_TARGETING || it == TouchOption.AUTO_LOOT }

        val snap = TouchCVars.override(wtf, wanted, emptyMap())
        val on = TouchCVars.valuesOf(config.readLines())
        assertEquals(listOf("1", "3", "1", "8"), listOf("autolootdefault", "softtargetenemy", "softtargeticonenemy", "maxfpsbk").map { on[it] })
        assertEquals("SET SoftTargetIconEnemy \"1\"\nSET nameplateSize \"2\"\n", cache.readText())
        assertEquals(mapOf("SoftTargetIconEnemy" to "0", "nameplateSize" to "5"), snap["Account/ACCT/config-cache.wtf"])

        // A second touch launch over our own values keeps the snapshot.
        assertEquals(snap, TouchCVars.override(wtf, wanted, snap))

        TouchCVars.restore(wtf, snap)
        val off = TouchCVars.valuesOf(config.readLines())
        assertEquals("0", off["autolootdefault"])
        assertEquals("EU", off["portal"])
        assertEquals("1", off["gamepadenable"])
        assertEquals("8", off["maxfpsbk"])
        assertFalse(off.containsKey("softtargetenemy") || off.containsKey("softtargeticonenemy"))
        assertEquals("SET SoftTargetIconEnemy \"0\"\nSET nameplateSize \"5\"\n", cache.readText())
        wtf.deleteRecursively()
    }

    @Test fun anOptionSwitchedOffGetsItsOriginalBack() {
        val wtf = createTempDir()
        val config = java.io.File(wtf, "Config.wtf").apply { writeText("SET autoLootDefault \"0\"\n") }
        val snap = TouchCVars.override(wtf, TouchCVars.wanted { it == TouchOption.AUTO_LOOT }, emptyMap())
        val next = TouchCVars.override(wtf, TouchCVars.wanted { false }, snap)
        assertEquals("0", TouchCVars.valuesOf(config.readLines())["autolootdefault"])
        assertFalse(next.getValue("Config.wtf").containsKey("autoLootDefault"))
        wtf.deleteRecursively()
    }

    @Test fun snapshotSurvivesPrefsAndTheCacheWinsForTheAddon() {
        val snap = mapOf("Config.wtf" to mapOf("SoftTargetEnemy" to null, "autoLootDefault" to "0", "nameplateSize" to "2"), "Account/A/config-cache.wtf" to mapOf("nameplateSize" to "5", "x" to ""))
        assertEquals(snap, TouchCVars.decode(TouchCVars.encode(snap)))
        assertEquals(emptyMap<String, Map<String, String?>>(), TouchCVars.decode(""))
        assertEquals(mapOf("SoftTargetEnemy" to null, "autoLootDefault" to "0", "nameplateSize" to "5", "x" to ""), TouchCVars.originals(snap))
    }

    private companion object {
        val NAMEPLATES = mapOf("nameplateSize" to "2", "nameplateSelectedScale" to "1.2", "nameplateMinScale" to "0.8", "nameplateMaxScale" to "1")
    }
}
