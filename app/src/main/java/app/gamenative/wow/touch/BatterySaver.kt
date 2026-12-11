package app.gamenative.wow.touch

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import kotlin.math.abs

/**
 * Automatic frame cap on top of the player's own limiter: low while the app isn't visible, and while nobody is playing
 * (no input, or a loading / login screen). The cap is never written to the limiter's settings. Main thread only.
 */
object BatterySaver {
    const val BACKGROUND_FPS = 8   // the game's own maxFPSBk, which never fires here: the game isn't told it lost focus
    const val IDLE_FPS = 30
    const val DEEP_IDLE_FPS = 15
    private const val DEEP_FACTOR = 5
    private const val LOADING_GRACE_MS = 3000L
    private const val POLL_MS = 500L
    private const val STICK_REST = 0.3f
    private val AXES = intArrayOf(
        MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ, MotionEvent.AXIS_HAT_X,
        MotionEvent.AXIS_HAT_Y, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER,
    )

    /** The automatic cap in FPS; 0 = none. */
    var cap = 0
        private set

    private var visible = true
    private var touching = false
    private var stickHeld = false
    private var inputAt = 0L
    private var startedAt = 0L
    private var context: Context? = null
    private var onCap: (() -> Unit)? = null

    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private val ticker = object : Runnable {
        override fun run() {
            update()
            handler.postDelayed(this, POLL_MS)
        }
    }

    /** Pure, unit tested. [idleMs] is 0 while a finger or a pad stick is held. */
    fun autoCap(enabled: Boolean, visible: Boolean, idleMs: Long, idleAfterMs: Long, loading: Boolean) = when {
        !enabled -> 0
        !visible -> BACKGROUND_FPS
        idleMs >= idleAfterMs * DEEP_FACTOR -> DEEP_IDLE_FPS
        idleMs >= idleAfterMs -> IDLE_FPS
        // A recent input keeps full speed: a stale beacon also means a hidden UI, and the login screen takes taps.
        loading && idleMs >= LOADING_GRACE_MS -> IDLE_FPS
        else -> 0
    }

    /** The lower of two caps, where 0 means uncapped. Pure, unit tested. */
    fun lower(user: Int, auto: Int) = if (user <= 0) auto else if (auto <= 0) user else minOf(user, auto)

    /** [changed] runs whenever [cap] changes. */
    fun start(context: Context, changed: () -> Unit) {
        this.context = context.applicationContext
        onCap = changed
        startedAt = SystemClock.uptimeMillis()
        inputAt = startedAt
        touching = false
        stickHeld = false
        handler.removeCallbacks(ticker)
        ticker.run()
    }

    fun stop() {
        handler.removeCallbacks(ticker)
        context = null
        onCap = null
        cap = 0
    }

    fun onVisible(on: Boolean) {
        visible = on
        if (on) inputAt = SystemClock.uptimeMillis()
        // A finger or stick released while hidden never reports it.
        touching = false
        stickHeld = false
        update()
    }

    fun onTouch(event: MotionEvent) {
        touching = event.actionMasked != MotionEvent.ACTION_UP && event.actionMasked != MotionEvent.ACTION_CANCEL
        onInput()
    }

    /** Pad sticks rest off-centre and keep reporting, so only a real deflection counts; every other source does. */
    fun onMotion(event: MotionEvent) {
        if (event.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
            val was = stickHeld
            stickHeld = AXES.any { abs(event.getAxisValue(it)) > STICK_REST }
            if (!was && !stickHeld) return
        }
        onInput()
    }

    fun onInput() {
        inputAt = SystemClock.uptimeMillis()
        if (cap != 0) update()
    }

    private fun update() {
        val context = context ?: return
        val now = SystemClock.uptimeMillis()
        // Chat typed on the soft keyboard never reaches the activity's input events.
        if (touching || stickHeld || TouchSession.beacon?.typing == true) inputAt = now
        // Only a beacon that was there can go missing: with the addon or beacon off, nothing here means "loading".
        val loading = TouchSession.beaconAt > startedAt && TouchSession.beacon == null && TouchSession.ui?.movie != true
        val idleAfterMs = TouchSettings.idleSeconds(context) * 1000L
        val next = autoCap(TouchSettings.batterySaver(context), visible, now - inputAt, idleAfterMs, loading)
        if (next == cap) return

        cap = next
        onCap?.invoke()
    }
}
