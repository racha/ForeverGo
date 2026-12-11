package app.gamenative.wow.touch

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View

/** A control's own haptic tick: performHapticFeedback needs no VIBRATE permission. Off with Settings, Touch controls, Haptics. */
fun View.tick(type: Int) {
    lastTickMs = SystemClock.uptimeMillis()
    if (TouchSettings.bool(context, TouchOption.HAPTICS)) performHapticFeedback(type)
}

/** The app's own last tick: a beacon press right after it is the addon mirroring the same press (Jump's face), not a new one. */
@Volatile private var lastTickMs = 0L
private const val ECHO_MS = 150L

enum class Buzz { CLICK, DOUBLE_CLICK, HEAVY_CLICK }

/** Beacon-driven haptics: combat rising = heavy, low HP rising = double, each alert flip = CLICK x (kind + 1). */
class TouchHaptics(private val context: Context) {
    /** Plays the press tap: the same KEYBOARD_TAP as the Jump button. */
    var view: View? = null
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var previous: BeaconState? = null
    private var unsubscribe: (() -> Unit)? = null

    fun start() {
        previous = TouchSession.beacon
        unsubscribe = TouchSession.listen { onBeacon() }
    }

    fun stop() {
        unsubscribe?.invoke()
        unsubscribe = null
        handler.removeCallbacksAndMessages(null)
    }

    private fun onBeacon() {
        val next = TouchSession.beacon
        val buzzes = buzzesFor(previous, next)
        val pressed = flipped(previous, next) { it.press }
        val failed = flipped(previous, next) { it.error }
        previous = next
        view?.let { v ->
            if (pressed && SystemClock.uptimeMillis() - lastTickMs > ECHO_MS) v.post { v.tick(HapticFeedbackConstants.KEYBOARD_TAP) }
            if (failed) repeat(2) { i -> v.postDelayed({ v.tick(HapticFeedbackConstants.KEYBOARD_TAP) }, i * ERROR_GAP_MS) }
        }
        if (buzzes.isEmpty() || !TouchSettings.bool(context, TouchOption.HAPTICS)) return

        buzzes.forEachIndexed { i, buzz -> handler.postDelayed({ play(buzz) }, i * GAP_MS) }
    }

    private fun play(buzz: Buzz) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return

        v.vibrate(
            if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(when (buzz) {
                Buzz.CLICK -> VibrationEffect.EFFECT_CLICK
                Buzz.DOUBLE_CLICK -> VibrationEffect.EFFECT_DOUBLE_CLICK
                Buzz.HEAVY_CLICK -> VibrationEffect.EFFECT_HEAVY_CLICK
            }) else VibrationEffect.createOneShot(when (buzz) { Buzz.HEAVY_CLICK -> 40L; else -> 20L }, VibrationEffect.DEFAULT_AMPLITUDE),
        )
    }

    companion object {
        private const val GAP_MS = 140L

        private const val ERROR_GAP_MS = 90L

        /** Bit 22 flips on a touch press of one of the addon's buttons, bit 23 on a failed cast or a red error. */
        fun flipped(prev: BeaconState?, next: BeaconState?, bit: (BeaconState) -> Boolean) = prev != null && next != null && next.session && bit(next) != bit(prev)

        /** No haptics on the first sample or outside a session: there is nothing to compare against. */
        fun buzzesFor(prev: BeaconState?, next: BeaconState?): List<Buzz> {
            if (prev == null || next == null || !next.session) return emptyList()

            val out = mutableListOf<Buzz>()
            if (next.combat && !prev.combat) out.add(Buzz.HEAVY_CLICK)
            if (next.lowHp && !prev.lowHp) out.add(Buzz.DOUBLE_CLICK)
            if (next.alert != prev.alert) repeat(next.kind + 1) { out.add(Buzz.CLICK) }

            return out
        }
    }
}
