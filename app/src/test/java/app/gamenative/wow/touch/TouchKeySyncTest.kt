package app.gamenative.wow.touch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TouchKeySyncTest {
    // The shape the client writes to WTF/Account/<account>/SavedVariables/ForeverGo.lua.
    private val saved = """
        ForeverGoDB = {
        	["overrides"] = {
        		["values"] = {
        		},
        		["stamp"] = 7,
        	},
        	["v"] = 1,
        	["keys"] = {
        		["JUMP"] = {
        			["y"] = 30.5,
        			["x"] = 40,
        			["point"] = "BOTTOM",
        			["scale"] = 1.1,
        			["visible"] = true,
        		},
        		["USE"] = {
        			["y"] = 12,
        			["x"] = -8,
        			["point"] = "RIGHT",
        			["scale"] = 9,
        		},
        		["stamp"] = 5,
        	},
        	["layouts"] = {
        		["Realm-Me"] = {
        			["name"] = "Me \"the\" \\ one",
        			["list"] = {
        				"a", -- [1]
        				[[long]], -- [2]
        				-1.5e2, -- [3]
        			},
        		},
        	},
        }
        ForeverGoOther = nil
    """.trimIndent()

    private val layout = TouchLayoutStore.defaults()

    @Test fun readerParsesSavedVariables() {
        val root = LuaTables.parse(saved)!!
        val db = root["ForeverGoDB"] as Map<*, *>
        assertEquals(1.0, db["v"])
        val me = (db["layouts"] as Map<*, *>)["Realm-Me"] as Map<*, *>
        assertEquals("Me \"the\" \\ one", me["name"])
        assertEquals(mapOf(1.0 to "a", 2.0 to "long", 3.0 to -150.0), me["list"])
        assertEquals(true, root.containsKey("ForeverGoOther"))
    }

    @Test fun readsKeysAndStamp() {
        val (stamp, keys) = TouchKeySync.read(saved)!!
        assertEquals(5, stamp)
        assertEquals(AddonKeyPlace(Anchor.BOTTOM, 40f, 30.5f, 1.1f, true), keys["JUMP"])
        assertEquals(AddonKeyPlace(Anchor.RIGHT, -8f, 12f, 9f, true), keys["USE"])
    }

    @Test fun newerStampApplies() {
        val (stamp, keys) = TouchKeySync.read(saved)!!
        val next = TouchKeySync.apply(layout, stamp, keys, applied = 4)!!
        val jump = next.elements.first { it.id == "key:JUMP" }
        assertEquals(Placed("key:JUMP", Anchor.BOTTOM, 40f, 30.5f, 1.1f, true), jump)
        val use = next.elements.first { it.id == "key:USE" }
        // A middle-row y counts up in the addon and down in TouchLayoutStore; the scale is clamped to the key's range.
        assertEquals(Placed("key:USE", Anchor.RIGHT, -8f, -12f, 2.2f, true), use)
        assertEquals(layout.elements.filter { !it.id.startsWith("key:") }, next.elements.filter { !it.id.startsWith("key:") })
    }

    @Test fun micMovesLikeTheKeys() {
        val text = "ForeverGoDB = { [\"keys\"] = { [\"stamp\"] = 2, [\"MIC\"] = { [\"point\"] = \"LEFT\", [\"x\"] = 30, [\"y\"] = 12, [\"scale\"] = 1.2 } } }"
        val (stamp, keys) = TouchKeySync.read(text)!!
        assertEquals(AddonKeyPlace(Anchor.LEFT, 30f, 12f, 1.2f, true), keys["MIC"])
        val next = TouchKeySync.apply(layout, stamp, keys, applied = 0)!!
        assertEquals(Placed("mic", Anchor.LEFT, 30f, -12f, 1.2f, true), next.elements.first { it.id == "mic" })
        assertEquals(layout.elements.filter { it.id != "mic" }, next.elements.filter { it.id != "mic" })
    }

    @Test fun renamedFileStillHoldingTheOldTableIsRead() {
        val text = "ForeverywhereTouchDB = { [\"keys\"] = { [\"stamp\"] = 4, [\"MIC\"] = { [\"point\"] = \"LEFT\", [\"x\"] = 30, [\"y\"] = 12 } } }"
        assertEquals(4, TouchKeySync.read(text)!!.first)
        assertEquals("ForeverGo.lua", TouchKeySync.FILE)
        assertEquals("ForeverywhereTouch.lua", TouchKeySync.OLD_FILE)
    }

    @Test fun olderOrSameStampIsIgnored() {
        val (stamp, keys) = TouchKeySync.read(saved)!!
        assertNull(TouchKeySync.apply(layout, stamp, keys, applied = 5))
        assertNull(TouchKeySync.apply(layout, stamp, keys, applied = 9))
    }

    @Test fun malformedIsIgnored() {
        assertNull(TouchKeySync.read("ForeverGoDB = { [\"keys\"] = { [\"JUMP\"] = { "))
        assertNull(TouchKeySync.read("ForeverGoDB = { [\"v\"] = 1 }"))
        assertNull(TouchKeySync.read("ForeverGoDB = { [\"keys\"] = { [\"JUMP\"] = { [\"point\"] = \"TOP\", [\"x\"] = 1, [\"y\"] = 2 } } }"))
        assertNull(LuaTables.parse("not lua at all {"))
        // A key with a bad anchor or no x is skipped; with nothing readable left, nothing is applied.
        val bad = TouchKeySync.read("ForeverGoDB = { [\"keys\"] = { [\"stamp\"] = 3, [\"JUMP\"] = { [\"point\"] = \"NOWHERE\", [\"x\"] = 1, [\"y\"] = 2 }, [\"USE\"] = { [\"point\"] = \"TOP\", [\"y\"] = 2 } } }")!!
        assertEquals(3 to emptyMap<String, AddonKeyPlace>(), bad)
        assertNull(TouchKeySync.apply(layout, bad.first, bad.second, applied = 0))
    }

    @Test fun addonYRoundTripsThroughSettingsLua() {
        Anchor.entries.forEach { anchor -> assertEquals(7f, TouchKeySync.addonY(anchor, TouchKeySync.addonY(anchor, 7f))) }
        assertEquals(-7f, TouchKeySync.addonY(Anchor.LEFT, 7f))
        assertEquals(7f, TouchKeySync.addonY(Anchor.BOTTOMRIGHT, 7f))
    }
}
