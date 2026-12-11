package app.gamenative.wow.product

import android.content.Context
import app.gamenative.wow.touch.TouchSettings
import app.gamenative.wow.touch.UiMode

/** Remembers whether the last launch used touch, so a launch without it can switch the container's touchscreen mode off. */
object TouchModes {
    private const val PREFS = "wow_settings"
    private const val KEY_OLD_MODE = "touch_mode"
    private const val KEY_LAST_LAUNCH = "touch_last_launch"

    /**
     * Settings › Controls used to save Touch or Controller under [KEY_OLD_MODE]; the UI mode replaced it.
     * Controller had no touch layer, so its quick-menu UI mode was never set and still reads Auto.
     */
    fun migrate(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_OLD_MODE)) return

        if (!prefs.getBoolean(KEY_OLD_MODE, true) && TouchSettings.uiMode(context) == UiMode.AUTO) TouchSettings.setUiMode(context, UiMode.PAD)
        prefs.edit().remove(KEY_OLD_MODE).apply()
    }

    fun lastLaunchWasTouch(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_LAST_LAUNCH, false)

    fun markLaunch(context: Context, touch: Boolean) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_LAST_LAUNCH, touch).apply()
}
