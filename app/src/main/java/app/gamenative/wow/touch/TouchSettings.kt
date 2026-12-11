package app.gamenative.wow.touch

import android.content.Context

enum class TouchSide { OVERLAY, ADDON }

/** Who edits a setting, as ns.OWNER in Core.lua: APP the app only, ADDON the in-game hub only, SHARED both (the later change wins). */
enum class TouchOwner { APP, ADDON, SHARED }

/** Every touch function the player can switch. key = prefs key suffix and, for ADDON, the Lua key in Core.lua DEFAULTS. */
enum class TouchOption(val key: String, val side: TouchSide, val default: Any, val min: Float = 0f, val max: Float = 0f, val step: Float = 0f) {
    STICK("stick", TouchSide.OVERLAY, true), STICK_AUTORUN("stickAutoRun", TouchSide.OVERLAY, true),
    STICK_LOCK("stickLock", TouchSide.OVERLAY, false),
    MIC("mic", TouchSide.OVERLAY, true), KB_SWIPE("kbSwipe", TouchSide.OVERLAY, true),
    WHEEL("wheel", TouchSide.ADDON, true),

    ADDON_UI("addonUi", TouchSide.ADDON, true),
    DOCK_LEFT("dockLeft", TouchSide.ADDON, true), ONE_WINDOW("oneWindow", TouchSide.ADDON, true),
    WINDOW_SCALE("windowScale", TouchSide.ADDON, 1.15f, 1.0f, 2.4f, 0.05f),
    DIM("dim", TouchSide.ADDON, true), DIM_ALPHA("dimAlpha", TouchSide.ADDON, 0.35f, 0.1f, 0.8f, 0.05f), BIG_CLOSE("bigClose", TouchSide.ADDON, true),
    WIN_CHARACTER("winCharacter", TouchSide.ADDON, true), WIN_SPELLS("winSpells", TouchSide.ADDON, true), WIN_MAP("winMap", TouchSide.ADDON, true),
    WIN_SOCIAL("winSocial", TouchSide.ADDON, true), WIN_GROUP("winGroup", TouchSide.ADDON, true), WIN_COLLECTIONS("winCollections", TouchSide.ADDON, true),
    WIN_NPC("winNpc", TouchSide.ADDON, true), WIN_BANK("winBank", TouchSide.ADDON, true), WIN_MENUS("winMenus", TouchSide.ADDON, true), WIN_OTHER("winOther", TouchSide.ADDON, true),
    BAGS("bags", TouchSide.ADDON, true), COMBINED_BAGS("combinedBags", TouchSide.ADDON, true), BAG_SCALE("bagScale", TouchSide.ADDON, 1.5f, 1.0f, 2.6f, 0.05f),
    HUD("hud", TouchSide.ADDON, true), HUD_TRACKER("hudTracker", TouchSide.ADDON, true), QUEST_BOX("questBox", TouchSide.ADDON, true), HUD_MINIMAP("hudMinimap", TouchSide.ADDON, true),
    HUD_BUFFS("hudBuffs", TouchSide.ADDON, true), HUD_CHAT("hudChat", TouchSide.ADDON, true), HUD_MICRO_MENU("hudMicroMenu", TouchSide.ADDON, true),
    CHAT_PREVIEW("chatPreview", TouchSide.ADDON, true), CHAT_PREVIEW_LINES("chatPreviewLines", TouchSide.ADDON, 3f, 1f, 8f, 1f),
    BEACON("beacon", TouchSide.ADDON, true),

    WHEEL_FOLD("wheelFold", TouchSide.ADDON, false), WHEEL_ROW3_HIDE("wheelRow3Hide", TouchSide.ADDON, true),
    WHEEL_EMPTY_FADE("wheelEmptyFade", TouchSide.ADDON, true), QUICK_BUTTONS("quickButtons", TouchSide.ADDON, true),
    PET_CLUSTER("petCluster", TouchSide.ADDON, true), HUD_HIDE_BARS("hudHideBars", TouchSide.ADDON, true),
    HUD_UNIT_FRAMES("hudUnitFrames", TouchSide.ADDON, true), WIN_SIDE_FIT("winSideFit", TouchSide.ADDON, true),
    ITEM_MENU("itemMenu", TouchSide.ADDON, true), TOUCH_STYLE("touchStyle", TouchSide.ADDON, true), PAD_STYLE("padStyle", TouchSide.ADDON, true),
    FEEL_TARGETING("feelTargeting", TouchSide.ADDON, true), FEEL_CAMERA("feelCamera", TouchSide.ADDON, true), AUTO_LOOT("autoLoot", TouchSide.ADDON, true),
    BIG_NAMEPLATES("bigNameplates", TouchSide.ADDON, false), HIDE_TUTORIALS("hideTutorials", TouchSide.ADDON, true),
    CAST_ON_DOWN("castOnDown", TouchSide.ADDON, false),

    KEY_BUTTONS("keyButtons", TouchSide.OVERLAY, true), MOD_LATCH("modLatch", TouchSide.OVERLAY, true), TWO_FINGER_TURN("twoFingerTurn", TouchSide.OVERLAY, true),
    PAD_HANDOFF("padHandoff", TouchSide.OVERLAY, true), HAPTICS("haptics", TouchSide.OVERLAY, true),
    PAD_KEYBOARD("padKeyboard", TouchSide.OVERLAY, true), PAD_VOICE("padVoice", TouchSide.OVERLAY, true);

    // addonUi is applied by the addon but stays app-only, so the app can always switch the addon off.
    val owner: TouchOwner get() = when (this) {
        ADDON_UI -> TouchOwner.APP
        WHEEL, STICK_LOCK, FEEL_TARGETING, FEEL_CAMERA, AUTO_LOOT, CAST_ON_DOWN, BIG_NAMEPLATES, HIDE_TUTORIALS, COMBINED_BAGS -> TouchOwner.SHARED
        else -> if (side == TouchSide.OVERLAY) TouchOwner.APP else TouchOwner.ADDON
    }
}

/** Quick menu UI mode. AUTO = TOUCH, or PAD while a controller is connected; the others ignore pad hotplug. */
enum class UiMode(val key: String) { AUTO("auto"), TOUCH("touch"), PAD("pad"), DESKTOP("desktop") }

/**
 * Settings, Touch controls. Same prefs file as TouchModes. An APP write bumps the stamp (an "app wrote" counter); a SHARED write
 * stamps its own change time `touch_<key>_at` (epoch seconds, the game's time() clock). ADDON values here only mirror the game's.
 */
object TouchSettings {
    private const val PREFS = "wow_settings"
    private const val KEY_STAMP = "touch_stamp"
    private const val KEY_UI_MODE = "touch_uiMode"
    private const val KEY_STICK_DEADZONE = "touch_stickDeadzone"
    private const val KEY_IMPORTED = "touch_imported_v4"
    private const val KEY_BATTERY_SAVER = "batterySaver"
    private const val KEY_IDLE_SECONDS = "batterySaverIdleSeconds"
    const val IDLE_SECONDS = 60
    const val IDLE_SECONDS_STEP = 30
    const val IDLE_SECONDS_MAX = 600

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isSet(context: Context, option: TouchOption) = prefs(context).contains("touch_${option.key}")

    fun bool(context: Context, option: TouchOption) = prefs(context).getBoolean("touch_${option.key}", option.default as Boolean)

    fun float(context: Context, option: TouchOption) = prefs(context).getFloat("touch_${option.key}", option.default as Float)

    fun at(context: Context, option: TouchOption) = prefs(context).getLong("touch_${option.key}_at", 0L)

    fun set(context: Context, option: TouchOption, value: Any) {
        val editor = prefs(context).edit()
        if (value is Boolean) editor.putBoolean("touch_${option.key}", value) else editor.putFloat("touch_${option.key}", (value as Number).toFloat())
        if (option.owner == TouchOwner.APP) editor.putInt(KEY_STAMP, stamp(context) + 1)
        if (option.owner == TouchOwner.SHARED) editor.putLong("touch_${option.key}_at", System.currentTimeMillis() / 1000)
        editor.apply()
    }

    /** The game's value read back from SavedVariables, with its change time; null clears it back to the default. Never bumps the stamp. */
    fun mirror(context: Context, option: TouchOption, value: Any?, at: Long) {
        val editor = prefs(context).edit()
        val key = "touch_${option.key}"
        when (value) {
            null -> editor.remove(key).remove("${key}_at")
            is Boolean -> editor.putBoolean(key, value)
            else -> editor.putFloat(key, (value as Number).toFloat())
        }
        if (value != null && option.owner == TouchOwner.SHARED) editor.putLong("${key}_at", at)
        editor.apply()
    }

    /** True once the addon reported that it took the one-time `import` of the app's old addon prefs. */
    fun imported(context: Context) = prefs(context).getBoolean(KEY_IMPORTED, false)

    fun setImported(context: Context) = prefs(context).edit().putBoolean(KEY_IMPORTED, true).apply()

    // Overlay-only and a string, so it stays out of TouchOption (whose values are Boolean/Float) and does not bump the stamp.
    fun uiMode(context: Context) = prefs(context).getString(KEY_UI_MODE, null).let { key -> UiMode.entries.firstOrNull { it.key == key } } ?: UiMode.AUTO

    fun setUiMode(context: Context, mode: UiMode) = prefs(context).edit().putString(KEY_UI_MODE, mode.key).apply()

    // Overlay-only like uiMode: the addon never reads it, so it stays out of TouchOption and the generated Settings.lua.
    fun stickDeadzone(context: Context) = prefs(context).getFloat(KEY_STICK_DEADZONE, TouchSpec.STICK_DEADZONE)

    fun setStickDeadzone(context: Context, value: Float) = prefs(context).edit().putFloat(KEY_STICK_DEADZONE, value).apply()

    // App only, like uiMode: the frame cap is applied on the Android side.
    fun batterySaver(context: Context) = prefs(context).getBoolean(KEY_BATTERY_SAVER, true)

    fun setBatterySaver(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_BATTERY_SAVER, on).apply()

    fun idleSeconds(context: Context) = prefs(context).getInt(KEY_IDLE_SECONDS, IDLE_SECONDS)

    fun setIdleSeconds(context: Context, seconds: Int) = prefs(context).edit().putInt(KEY_IDLE_SECONDS, seconds).apply()

    fun stamp(context: Context) = prefs(context).getInt(KEY_STAMP, 0)
}
