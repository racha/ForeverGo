package app.gamenative.wow.product

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.gamenative.wow.touch.TouchSettings
import app.gamenative.wow.touch.UiMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TouchModesTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = context.getSharedPreferences("wow_settings", Context.MODE_PRIVATE)

    @Test
    fun controllerBecomesPadModeOnce() {
        prefs.edit().putBoolean("touch_mode", false).commit()
        TouchModes.migrate(context)
        assertEquals(UiMode.PAD, TouchSettings.uiMode(context))
        assertFalse(prefs.contains("touch_mode"))
        TouchSettings.setUiMode(context, UiMode.AUTO)
        TouchModes.migrate(context)
        assertEquals(UiMode.AUTO, TouchSettings.uiMode(context))
    }

    @Test
    fun touchKeepsAuto() {
        prefs.edit().putBoolean("touch_mode", true).commit()
        TouchModes.migrate(context)
        assertEquals(UiMode.AUTO, TouchSettings.uiMode(context))
        assertFalse(prefs.contains("touch_mode"))
    }

    @Test
    fun explicitUiModeWins() {
        TouchSettings.setUiMode(context, UiMode.DESKTOP)
        prefs.edit().putBoolean("touch_mode", false).commit()
        TouchModes.migrate(context)
        assertEquals(UiMode.DESKTOP, TouchSettings.uiMode(context))
    }
}
