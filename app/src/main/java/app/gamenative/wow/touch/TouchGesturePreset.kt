package app.gamenative.wow.touch

import android.content.Context
import app.gamenative.data.TouchGestureConfig

object TouchGesturePreset {
    /** The preset with the three-finger swipe up (keyboard) on or off. */
    fun json(kbSwipe: Boolean) = TouchGestureConfig(
        tapEnabled = true,
        tapAction = TouchGestureConfig.ACTION_LEFT_CLICK,
        dragEnabled = true,
        dragAction = TouchGestureConfig.PAN_RIGHT_CLICK_DRAG,
        mouseDragMovementMode = TouchGestureConfig.MOUSE_DRAG_MOVEMENT_RELATIVE,
        longPressEnabled = true,
        longPressAction = TouchGestureConfig.ACTION_RIGHT_CLICK,
        longPressMouseBehavior = TouchGestureConfig.MOUSE_BEHAVIOR_CLICK,
        longPressDelay = TouchSpec.HOLD_RIGHT_CLICK_MS,
        doubleTapEnabled = false,
        twoFingerDragEnabled = false,
        pinchEnabled = true,
        pinchAction = TouchGestureConfig.ZOOM_SCROLL_WHEEL,
        twoFingerTapEnabled = true,
        twoFingerTapAction = TouchGestureConfig.ACTION_RIGHT_CLICK,
        twoFingerHoldEnabled = false,
        threeFingerTapEnabled = kbSwipe,
        threeFingerTapAction = TouchGestureConfig.ACTION_SHOW_KEYBOARD,
        threeFingerDragEnabled = kbSwipe,
        threeFingerDragAction = TouchGestureConfig.SWIPE_UP_KEYBOARD,
        threeFingerHoldEnabled = true,
        threeFingerHoldAction = TouchGestureConfig.ACTION_KEY_ESC,
    ).toJson()

    fun json(context: Context) = json(TouchSettings.bool(context, TouchOption.KB_SWIPE))

    /** True for either variant, so a config the player customised in-game is left alone. */
    fun isPreset(config: String) = config == json(true) || config == json(false)
}
