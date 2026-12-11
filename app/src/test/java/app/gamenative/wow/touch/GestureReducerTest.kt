package app.gamenative.wow.touch

import android.view.InputDevice
import android.view.MotionEvent

import app.gamenative.wow.touch.GestureReducer.Beacon
import app.gamenative.wow.touch.Out.AfterClick
import app.gamenative.wow.touch.Out.Button
import app.gamenative.wow.touch.Out.MoveBy
import app.gamenative.wow.touch.Out.MoveTo
import app.gamenative.wow.touch.Out.Wheel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureReducerTest {
    private val d = 1f
    private val r = GestureReducer(d)
    private val log = ArrayList<Out>()

    private fun GestureReducer.feed(outs: List<Out>) = outs.also { log.addAll(it) }

    private fun down(id: Int, x: Float, y: Float, t: Long) = r.feed(r.down(id, x, y, t))
    private fun move(id: Int, x: Float, y: Float, t: Long) = r.feed(r.move(id, x, y, t))
    private fun up(id: Int, x: Float, y: Float, t: Long) = r.feed(r.up(id, x, y, t))
    private fun tick(t: Long) = r.feed(r.tick(t))
    private fun left(down: Boolean) = Button(MouseButton.LEFT, down)
    private fun right(down: Boolean) = Button(MouseButton.RIGHT, down)

    @Test fun tapIsLeftClickAfterClickMs() {
        assertEquals(listOf<Out>(MoveTo(100f, 200f)), down(0, 100f, 200f, 0))
        assertEquals(listOf<Out>(left(true)), up(0, 102f, 201f, 100))
        assertEquals(listOf<Out>(left(false), AfterClick), tick(100 + TouchSpec.CLICK_MS))
    }

    @Test fun slowReleaseWithoutHoldIsNoClick() {
        down(0, 10f, 10f, 0)
        assertEquals(emptyList<Out>(), up(0, 10f, 10f, 400))
    }

    @Test fun holdIsRightClickWithHapticAndRestIgnored() {
        down(0, 10f, 10f, 0)
        assertEquals(TouchSpec.HOLD_RIGHT_CLICK_MS.toLong(), r.wakeAt)
        assertEquals(listOf(right(true), Out.Haptic), tick(450))
        assertEquals(emptyList<Out>(), move(0, 300f, 300f, 460))
        assertEquals(listOf<Out>(right(false), AfterClick), tick(450 + TouchSpec.CLICK_MS))
        assertEquals(listOf<Out>(MoveTo(0f, 0f)), up(0, 300f, 300f, 600)) // the cursor parks at once: the held tooltip hides
        assertFalse(log.contains(left(true)))
    }

    @Test fun uiDragWhenBeaconSaysHover() {
        r.beacon = Beacon(uiHover = true, window = false, at = 50)
        down(0, 100f, 100f, 10)
        val outs = move(0, 130f, 100f, 60)
        assertEquals(listOf<Out>(left(true), MoveTo(130f, 100f)), outs)
        assertEquals(listOf<Out>(MoveTo(140f, 100f)), move(0, 140f, 100f, 70))
        assertEquals(listOf<Out>(left(false), AfterClick), up(0, 140f, 100f, 80))
    }

    @Test fun cameraOffMakesWorldDragAUiDrag() {
        r.camera = false
        r.beacon = Beacon(uiHover = false, window = false, at = 50)
        down(0, 100f, 100f, 10)
        assertEquals(listOf<Out>(left(true), MoveTo(130f, 100f)), move(0, 130f, 100f, 60))
        assertFalse(log.any { it is MoveBy })
    }

    @Test fun dragInsideDockedPanelIsUiEvenWithAStaleNoHoverSample() {
        r.viewWidth = 1000f
        r.beacon = Beacon(uiHover = false, window = true, at = 50, dockRight = 0.4f)
        down(0, 100f, 100f, 10)
        assertEquals(listOf<Out>(left(true), MoveTo(130f, 100f)), move(0, 130f, 100f, 60))
    }

    @Test fun cameraDragSteersWithTheRightButtonWhileAutoRunning() {
        r.steer = { true }
        r.beacon = Beacon(uiHover = false, window = false, at = 50)
        down(0, 100f, 100f, 10)
        assertTrue(move(0, 130f, 100f, 60).contains(right(true)))
        assertTrue(up(0, 130f, 100f, 80).contains(right(false)))
    }

    @Test fun autoRunStartingMidDragSwitchesTheCameraDragToTheRightButton() {
        var steering = false
        r.steer = { steering }
        r.beacon = Beacon(uiHover = false, window = false, at = 50)
        down(0, 100f, 100f, 10)
        assertTrue(move(0, 130f, 100f, 60).contains(left(true)))
        steering = true
        assertEquals(listOf<Out>(left(false), right(true), MoveBy(5f, 0f)), move(0, 135f, 100f, 70))
        steering = false
        assertEquals(listOf<Out>(right(false), left(true), MoveBy(5f, 0f)), move(0, 140f, 100f, 80))
        assertTrue(up(0, 140f, 100f, 90).contains(left(false)))
    }

    @Test fun worldDragWhenBeaconSaysNoHover() {
        r.beacon = Beacon(uiHover = false, window = false, at = 50)
        down(0, 100f, 100f, 10)
        assertEquals(listOf<Out>(left(true), MoveBy(30f, 0f)), move(0, 130f, 100f, 60))
        assertEquals(listOf<Out>(MoveBy(5f, -3f)), move(0, 135f, 97f, 70))
        assertEquals(listOf<Out>(left(false)), up(0, 135f, 97f, 80))
    }

    @Test fun staleBeaconWaitsThenTimesOutToRestRule() {
        r.beacon = Beacon(uiHover = true, window = false, at = 5)
        down(0, 100f, 100f, 10)
        assertEquals(emptyList<Out>(), move(0, 130f, 100f, 50))
        assertEquals(emptyList<Out>(), move(0, 140f, 100f, 60))
        assertEquals(50L + TouchSpec.HOVER_WAIT_MS, r.wakeAt)
        val outs = tick(50 + TouchSpec.HOVER_WAIT_MS)
        assertEquals(listOf(left(true), MoveBy(40f, 0f)), outs)
    }

    @Test fun freshBeaconArrivingDuringWaitDecides() {
        r.beacon = Beacon(true, false, 5)
        down(0, 100f, 100f, 10)
        move(0, 130f, 100f, 50)
        move(0, 140f, 100f, 60)
        r.beacon = Beacon(true, false, 70)
        assertEquals(listOf(left(true), MoveTo(130f, 100f), MoveTo(140f, 100f)), tick(70))
    }

    @Test fun noBeaconRestRule() {
        down(0, 100f, 100f, 0)
        assertEquals(listOf(left(true), MoveBy(30f, 0f)), move(0, 130f, 100f, 100))
        r.cancel()
        val r2 = GestureReducer(d)
        r2.down(0, 100f, 100f, 0)
        val outs = r2.move(0, 130f, 100f, TouchSpec.REST_DRAG_MS)
        assertEquals(listOf(left(true), MoveTo(130f, 100f)), outs)
    }

    @Test fun preemptClicksSecondFingerThenResumesDrag() {
        r.beacon = Beacon(false, false, 50)
        down(0, 100f, 100f, 10)
        move(0, 130f, 100f, 60)
        assertTrue(down(1, 500f, 300f, 100).isEmpty())
        assertEquals(listOf(left(false), MoveTo(502f, 301f), left(true)), up(1, 502f, 301f, 180))
        assertTrue(move(0, 150f, 100f, 190).isEmpty())
        assertEquals(listOf(left(false), AfterClick, MoveTo(150f, 100f), left(true)), tick(180 + TouchSpec.CLICK_MS))
        assertEquals(listOf<Out>(MoveBy(10f, 0f)), move(0, 160f, 100f, 300))
        assertEquals(listOf<Out>(left(false)), up(0, 160f, 100f, 400))
    }

    @Test fun slowSecondFingerDoesNotPreempt() {
        r.beacon = Beacon(false, false, 50)
        down(0, 100f, 100f, 10)
        move(0, 130f, 100f, 60)
        down(1, 500f, 300f, 100)
        assertTrue(up(1, 500f, 300f, 100 + TouchSpec.PREEMPT_TAP_MS + 1).isEmpty())
    }

    @Test fun pinchStepsEmitWheel() {
        down(0, 100f, 500f, 0)
        down(1, 200f, 500f, 5)
        assertTrue(move(1, 220f, 500f, 10).isEmpty())
        assertEquals(listOf<Out>(Wheel(1)), move(1, 235f, 500f, 20))
        assertEquals(listOf<Out>(Wheel(1)), move(1, 270f, 500f, 30))
        assertEquals(listOf<Out>(Wheel(-1), Wheel(-1)), move(1, 200f, 500f, 40))
        assertFalse(log.contains(right(true)))
    }

    @Test fun twoFingerDragTurnsWithRightButton() {
        down(0, 100f, 500f, 0)
        down(1, 200f, 500f, 5)
        val outs = move(0, 120f, 505f, 10) + move(1, 220f, 505f, 11)
        assertTrue(outs.contains(right(true)))
        assertTrue(outs.filterIsInstance<MoveBy>().isNotEmpty())
        assertEquals(listOf<Out>(right(false)), up(0, 120f, 505f, 50))
        assertTrue(log.none { it is Wheel })
    }

    @Test fun oneFingerPinchIsNotTurn() {
        down(0, 100f, 500f, 0)
        down(1, 200f, 500f, 5)
        move(1, 230f, 500f, 10)
        assertFalse(log.contains(right(true)))
    }

    @Test fun twoFingerTurnOffIgnoresDrag() {
        r.twoFingerTurn = false
        down(0, 100f, 500f, 0)
        down(1, 200f, 500f, 5)
        move(0, 100f, 560f, 10)
        move(1, 200f, 560f, 11)
        assertFalse(log.contains(right(true)))
    }

    private fun multiTap(n: Int, at: Long = 0, hold: Long = 100): List<Out> {
        (0 until n).forEach { down(it, 100f + it * 100f, 500f, at + it * 5L) }
        return (0 until n).flatMap { up(it, 102f + it * 100f, 503f, at + hold + it) }
    }

    @Test fun threeFingerTapOpensKeyboard() {
        assertEquals(listOf<Out>(Out.Keyboard, Out.Haptic), multiTap(3))
        assertFalse(log.any { it is Button && it.down })
        assertFalse(log.contains(Out.QuickMenu))
    }

    @Test fun fourFingerTapOpensQuickMenuNeverKeyboard() {
        assertEquals(listOf<Out>(Out.QuickMenu, Out.Haptic), multiTap(4))
        assertFalse(log.contains(Out.Keyboard))
    }

    @Test fun fourthFingerAfterAThirdLiftsStillQuickMenu() {
        listOf(0, 1, 2).forEach { down(it, 100f + it * 100f, 500f, it * 5L) }
        up(2, 300f, 500f, 50)
        down(3, 400f, 500f, 60)
        down(2, 300f, 500f, 70)
        val outs = listOf(0, 1, 2, 3).flatMap { up(it, 100f + it * 100f, 500f, 120) }
        assertEquals(listOf<Out>(Out.QuickMenu, Out.Haptic), outs)
        assertFalse(log.contains(Out.Keyboard))
    }

    @Test fun threeFingerSwipeDoesNothing() {
        listOf(0, 1, 2).forEach { down(it, 100f + it * 100f, 500f, it * 5L) }
        listOf(0, 1, 2).forEach { move(it, 100f + it * 100f, 300f, 30) }
        listOf(0, 1, 2).forEach { up(it, 100f + it * 100f, 300f, 60) }
        assertFalse(log.contains(Out.Keyboard))
        assertFalse(log.any { it is Wheel })
    }

    @Test fun slowThreeFingerHoldIsNoTap() {
        multiTap(3, hold = TouchSpec.TAP_MAX_MS + 50)
        assertFalse(log.contains(Out.Keyboard))
    }

    @Test fun kbSwipeOffDisablesThreeFingerTapOnly() {
        r.kbSwipe = false
        assertTrue(multiTap(3).isEmpty())
        assertEquals(listOf<Out>(Out.QuickMenu, Out.Haptic), multiTap(4, at = 5000))
    }

    @Test fun twoFingerVerticalDragScrolls() {
        down(0, 100f, 500f, 0)
        down(1, 200f, 500f, 5)
        move(0, 100f, 480f, 10)
        assertEquals(listOf<Out>(Wheel(-1)), move(1, 200f, 472f, 11))
        assertEquals(listOf<Out>(Wheel(-1), Wheel(-1)), move(0, 100f, 428f, 20) + move(1, 200f, 428f, 21))
        assertEquals(listOf<Out>(Wheel(1)), move(0, 100f, 452f, 30) + move(1, 200f, 452f, 31))
        assertTrue(up(0, 100f, 452f, 40).isEmpty())
        assertFalse(log.contains(right(true)))
    }

    @Test fun twoFingerScrollWorksWithTurnOff() {
        r.twoFingerTurn = false
        down(0, 100f, 500f, 0)
        down(1, 200f, 500f, 5)
        assertTrue((move(0, 100f, 540f, 10) + move(1, 200f, 540f, 11)).contains(Wheel(1)))
    }

    @Test fun parkAfterLastUpUnlessWindowOpen() {
        down(0, 10f, 10f, 0)
        up(0, 10f, 10f, 50)
        tick(50 + TouchSpec.CLICK_MS)
        assertEquals(listOf<Out>(MoveTo(0f, 0f)), tick(50 + TouchSpec.PARK_MS))
        assertNull(r.wakeAt)

        r.beacon = Beacon(false, true, 1)
        down(0, 10f, 10f, 5000)
        up(0, 10f, 10f, 5050)
        tick(5050 + TouchSpec.CLICK_MS)
        assertTrue(tick(5050 + TouchSpec.PARK_MS).isEmpty())
    }

    @Test fun releaseAfterAHoldParksAtOnceSoTheHeldTooltipHides() {
        down(0, 10f, 10f, 0)
        tick(TouchSpec.HOLD_RIGHT_CLICK_MS.toLong())
        tick(TouchSpec.HOLD_RIGHT_CLICK_MS + TouchSpec.CLICK_MS)
        val outs = up(0, 10f, 10f, 2000)
        assertTrue(outs.contains(MoveTo(0f, 0f)))
        assertFalse(outs.any { it is Button && it.down })
    }

    @Test fun heldFingerMovingOverUiDragsWithTheLeftButton() {
        r.beacon = Beacon(uiHover = true, window = false, at = 5)
        down(0, 10f, 10f, 0)
        tick(TouchSpec.HOLD_RIGHT_CLICK_MS.toLong())
        assertEquals(listOf<Out>(right(false), AfterClick, left(true), MoveTo(40f, 10f)), move(0, 40f, 10f, TouchSpec.HOLD_RIGHT_CLICK_MS + 10L))
        assertEquals(listOf<Out>(MoveTo(80f, 10f)), move(0, 80f, 10f, 600))
        assertTrue(up(0, 80f, 10f, 700).contains(left(false)))
    }

    @Test fun heldFingerMovingOverTheWorldStaysStill() {
        r.beacon = Beacon(uiHover = false, window = false, at = 5)
        down(0, 10f, 10f, 0)
        tick(TouchSpec.HOLD_RIGHT_CLICK_MS.toLong())
        tick(TouchSpec.HOLD_RIGHT_CLICK_MS + TouchSpec.CLICK_MS)
        assertEquals(emptyList<Out>(), move(0, 80f, 10f, 600))
    }

    @Test fun tapStillParksAfterTheDelay() {
        down(0, 10f, 10f, 0)
        assertFalse(up(0, 10f, 10f, 100).contains(MoveTo(0f, 0f)))
        tick(100 + TouchSpec.CLICK_MS)
        assertTrue(tick(100 + TouchSpec.PARK_MS).contains(MoveTo(0f, 0f)))
    }

    @Test fun newTouchCancelsPark() {
        down(0, 10f, 10f, 0)
        up(0, 10f, 10f, 50)
        down(0, 20f, 20f, 500)
        assertFalse(tick(50 + TouchSpec.PARK_MS).contains(MoveTo(0f, 0f)))
    }

    @Test fun cancelReleasesEveryButton() {
        r.beacon = Beacon(false, false, 50)
        down(0, 100f, 100f, 10)
        move(0, 130f, 100f, 60)
        assertEquals(listOf<Out>(left(false)), r.cancel())

        down(0, 100f, 500f, 100)
        down(1, 200f, 500f, 105)
        move(0, 115f, 500f, 110)
        move(1, 215f, 500f, 111)
        assertEquals(listOf<Out>(right(false)), r.cancel())
        assertTrue(r.cancel().isEmpty())
    }

    @Test fun mouseIsNotAFinger() {
        assertTrue(isMousePointer(InputDevice.SOURCE_MOUSE, MotionEvent.TOOL_TYPE_FINGER))
        assertTrue(isMousePointer(InputDevice.SOURCE_TOUCHSCREEN, MotionEvent.TOOL_TYPE_MOUSE))
        assertFalse(isMousePointer(InputDevice.SOURCE_TOUCHSCREEN, MotionEvent.TOOL_TYPE_FINGER))
        assertFalse(isMousePointer(InputDevice.SOURCE_STYLUS, MotionEvent.TOOL_TYPE_STYLUS))
    }
}
