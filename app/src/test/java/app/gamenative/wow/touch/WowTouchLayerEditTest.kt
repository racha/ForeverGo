package app.gamenative.wow.touch

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WowTouchLayerEditTest {
    @Test fun jumpStepsAsideInEditMode() {
        assertTrue(WowTouchLayer.shown("key:JUMP", SessionMode.TOUCH, BeaconState(0), padVoice = false))
        assertFalse(WowTouchLayer.shown("key:JUMP", SessionMode.TOUCH, BeaconState(1 shl 4), padVoice = false))
    }
}
