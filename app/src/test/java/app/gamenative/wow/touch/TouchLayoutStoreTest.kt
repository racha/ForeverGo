package app.gamenative.wow.touch

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.gamenative.wow.product.GameAccounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TouchLayoutStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val w = 3120f
    private val h = 1440f
    private val density = 3.75f

    @Before fun clean() {
        context.getSharedPreferences("wow_settings", Context.MODE_PRIVATE).edit().clear().commit()
        GameAccounts.chosen = null
    }

    // The S26's .45 state: Jump and the mic stored at spots from before the wheel link, Use moved on purpose.
    private val stale = TouchLayoutStore.defaults().let { d ->
        d.copy(elements = d.elements.map { p ->
            when (p.id) {
                "key:JUMP" -> p.copy(xDp = 196.2f, yDp = 29f, scale = 1.1f)
                "mic" -> p.copy(xDp = 164.3f, yDp = 17f, visible = false)
                "key:USE" -> p.copy(xDp = 60f, yDp = 70f)
                else -> p
            }
        })
    }

    @Test fun relinkPutsJumpAndMicBackOnTheirLinkedSpots() {
        val next = TouchLayoutStore.relink(stale).elements.associateBy { it.id }
        assertEquals(Placed("key:JUMP", Anchor.BOTTOMRIGHT, 168.5f, 22f, scale = 1.1f), next["key:JUMP"])
        assertEquals(Placed("mic", Anchor.BOTTOMLEFT, 192f, 10f, visible = false), next["mic"])
        assertEquals(stale.elements.first { it.id == "key:USE" }, next["key:USE"])
        assertEquals(stale.elements.first { it.id == "stick" }, next["stick"])
    }

    @Test fun aStoredLayoutIsRelinkedOnceThenMovesStay() {
        TouchLayoutStore.save(context, "default", stale)
        val jump = { TouchLayoutStore.load(context, "default").elements.first { it.id == "key:JUMP" } }
        assertEquals(168.5f to 22f, jump().let { it.xDp to it.yDp })
        val moved = TouchLayoutStore.load(context, "default").let { l -> l.copy(elements = l.elements.map { if (it.id == "key:JUMP") it.copy(xDp = 150f) else it }) }
        TouchLayoutStore.save(context, "default", moved)
        assertEquals(150f, jump().xDp)
    }

    @Test fun micIsTheAddonsSyncedSlot() {
        assertEquals(26f to 26f, TouchLayoutStore.sizeDp("mic"))
        assertEquals("mic", TouchLayoutStore.SYNCED["MIC"])
        assertEquals(TouchLayoutStore.KEY_IDS.toSet() + "mic" + "stick" + "latch", TouchLayoutStore.SYNCED.values.toSet())
    }

    // The idle stick is drawn in its zone; a thumb on the drawn ring must land in the zone, at every stick scale.
    @Test fun idleStickRingLiesInsideItsZone() {
        listOf(0.5f, 1f, 1.5f).forEach { scale ->
            val (zw, zh) = TouchLayoutStore.sizePx("stick", scale, w, h, density)
            val r = TouchSpec.STICK_R_DP * density * scale
            val (cx, cy) = zw * TouchSpec.STICK_REST_X_FRAC to zh * TouchSpec.STICK_REST_Y_FRAC
            assertTrue("scale $scale", cx - r >= 0f && cx + r <= zw && cy - r >= 0f && cy + r <= zh)
        }
    }

    @Test fun jsonRoundTrip() {
        val layout = TouchLayout(2, TouchLayoutStore.defaults().elements.map { if (it.id == "key:USE") it.copy(anchor = Anchor.RIGHT, xDp = 12.5f, yDp = -3f, scale = 1.1f, visible = false) else it })
        assertEquals(layout.elements.toSet(), TouchLayoutStore.fromJson(TouchLayoutStore.toJson(layout))!!.elements.toSet())
    }

    @Test fun badOrPartialJsonFallsBackToDefaults() {
        assertEquals(null, TouchLayoutStore.fromJson("{oops"))
        val partial = TouchLayoutStore.fromJson("""{"v":1,"elements":[{"id":"stick","anchor":"TOP","x":4,"y":5,"scale":9}]}""")!!
        assertEquals(TouchLayoutStore.defaults().elements.map { it.id }.toSet(), partial.elements.map { it.id }.toSet())
        assertEquals(1.5f, partial.elements.first { it.id == "stick" }.scale)
        context.getSharedPreferences("wow_settings", Context.MODE_PRIVATE).edit().putString("touch_layout_default", "nope").commit()
        assertEquals(TouchLayoutStore.defaults(), TouchLayoutStore.load(context, "default"))
    }

    @Test fun oldIdsAreDroppedOnLoad() {
        val old = """{"v":1,"elements":[{"id":"wheel","anchor":"BOTTOMRIGHT","x":0,"y":0},{"id":"topRow","anchor":"TOP","x":0,"y":0},""" +
            """{"id":"combat","anchor":"BOTTOMRIGHT","x":224,"y":12},{"id":"gear","anchor":"TOPLEFT","x":12,"y":12},""" +
            """{"id":"free:1","anchor":"CENTER","x":0,"y":0,"action":{"type":"slot","bar":1,"slot":1}},{"id":"mic","anchor":"TOPLEFT","x":20,"y":30,"scale":1.5}]}"""
        val layout = TouchLayoutStore.fromJson(old)!!
        assertEquals(TouchLayoutStore.defaults().elements.map { it.id }.toSet(), layout.elements.map { it.id }.toSet())
        assertEquals(Placed("mic", Anchor.TOPLEFT, 20f, 30f, 1.5f), layout.elements.first { it.id == "mic" })
    }

    @Test fun clampsOnScreen() {
        val size = 2 * TouchSpec.MIC_R_DP * density
        val far = Placed("mic", Anchor.TOPLEFT, 5000f, -5000f)
        val (l, t, r, b) = TouchLayoutStore.bounds(far, w, h, density)
        assertEquals(w - size, l, 0.01f)
        assertEquals(0f, t, 0.01f)
        assertEquals(w, r, 0.01f)
        assertEquals(size, b, 0.01f)
    }

    @Test fun defaultsShowStickMicAndJump() {
        val rects = TouchLayoutStore.normalizedRects(context, 3120, 1440, density)
        // Jump sits bottom-right beside the wheel, the mic bottom-left by the stick, the latch in the bottom-left corner.
        assertEquals(setOf("stick", "mic", "key:CHAT", "latch", "key:JUMP", "key:USE"), rects.keys)
        val latch = rects.getValue("latch")
        assertTrue(latch.left < 0.02f && latch.bottom > 0.95f)
        val jump = rects.getValue("key:JUMP")
        assertTrue(jump.left > 0.5f && jump.bottom > 0.9f)
        val mic = rects.getValue("mic")
        assertTrue(mic.right < 0.5f && mic.bottom > 0.9f)
    }

    @Test fun togglesAndHiddenAreOmitted() {
        TouchSettings.set(context, TouchOption.MOD_LATCH, true)
        TouchSettings.set(context, TouchOption.KEY_BUTTONS, false)
        val layout = TouchLayoutStore.defaults().let { it.copy(elements = it.elements.map { p -> if (p.id == "mic") p.copy(visible = false) else p }) }
        val stamp = TouchSettings.stamp(context)
        TouchLayoutStore.save(context, TouchLayoutStore.profile(), layout)
        assertEquals(stamp + 1, TouchSettings.stamp(context))
        assertEquals(setOf("stick", "latch"), TouchLayoutStore.normalizedRects(context, 3120, 1440, density).keys)
        TouchSettings.set(context, TouchOption.MOD_LATCH, false)
        assertFalse("latch" in TouchLayoutStore.normalizedRects(context, 3120, 1440, density))
    }

    @Test fun scaleIsStoredAndClamped() {
        val before = TouchLayoutStore.normalizedRects(context, 3120, 1440, density).getValue("key:JUMP")
        TouchLayoutStore.setScale(context, "key:JUMP", 1.1f)
        assertEquals(1.1f, TouchLayoutStore.scaleOf(context, "key:JUMP"), 1e-4f)
        assertEquals(1.68f, TouchLayoutStore.scaleOf(context, "key:USE"), 1e-4f)
        assertTrue(TouchLayoutStore.normalizedRects(context, 3120, 1440, density).getValue("key:JUMP").width() > before.width())
        TouchLayoutStore.setScale(context, "key:JUMP", 9f)
        assertEquals(1.2f, TouchLayoutStore.scaleOf(context, "key:JUMP"), 1e-4f)
    }

    @Test fun v9DropsSavedV8Layouts() {
        context.getSharedPreferences("wow_settings", Context.MODE_PRIVATE).edit()
            .putString("touch_layout_v9_default", """{"v":2,"elements":[{"id":"key:JUMP","anchor":"TOPLEFT","x":1,"y":2}]}""")
            .commit()
        assertEquals(TouchLayoutStore.defaults(), TouchLayoutStore.load(context, "default"))
    }

    @Test fun jumpSitsUnderTheLowerEndOfTheArc() {
        val jump = TouchLayoutStore.defaults().elements.first { it.id == "key:JUMP" }
        assertEquals(Anchor.BOTTOMRIGHT, jump.anchor)
        assertEquals(22f, jump.yDp, 0.01f)
        assertEquals(168.5f, jump.xDp, 0.01f)
        assertEquals(1f, jump.scale, 0.01f)
        val rect = TouchLayoutStore.normalizedRects(context, 3120, 1440, density).getValue("key:JUMP")
        assertEquals(42f * density / w, rect.width(), 0.001f)
    }

    @Test fun profilesPerGameAccount() {
        GameAccounts.chosen = "WoW2"
        assertEquals("WoW2", TouchLayoutStore.profile())
        TouchLayoutStore.setScale(context, "mic", 1.5f)
        assertEquals(1.5f, TouchLayoutStore.load(context, "WoW2").elements.first { it.id == "mic" }.scale, 1e-4f)
        assertEquals(1f, TouchLayoutStore.load(context, "default").elements.first { it.id == "mic" }.scale, 1e-4f)
    }
}
