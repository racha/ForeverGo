package app.gamenative.wow.touch

/**
 * Turns the addon's "typing" bit into show/hide calls. A change must hold for [DEBOUNCE_MS] before it acts, so a one-frame
 * beacon blip never pops the keyboard; a controller hand-off ([forceHide]) hides at once and cancels anything pending.
 * [schedule] runs a task after a delay and returns its canceller (a Handler in the app, a fake in tests).
 */
class KeyboardFollower(
    private val show: () -> Unit,
    private val hide: () -> Unit,
    private val schedule: (Long, () -> Unit) -> () -> Unit,
) {
    private var shown = false
    private var wanted = false
    private var cancel: (() -> Unit)? = null

    fun update(typing: Boolean) {
        if (typing == wanted) return
        wanted = typing
        cancel?.invoke()
        cancel = null
        if (typing == shown) return
        cancel = schedule(DEBOUNCE_MS) {
            cancel = null
            shown = typing
            if (typing) show() else hide()
        }
    }

    /** Hides regardless of what we think is showing: a keyboard opened elsewhere must close too. */
    fun forceHide() {
        cancel?.invoke()
        cancel = null
        wanted = false
        shown = false
        hide()
    }

    companion object {
        const val DEBOUNCE_MS = 150L
    }
}

/** How far the game lifts so the focused edit box clears the soft keyboard. Pure, unit tested. */
object KeyboardPan {
    /**
     * [box] in screen fractions (BeaconUi), [covered] = px of the view's bottom under the keyboard. Lifts just enough for the
     * box's bottom plus [margin] to clear it, never more than [covered], and never so far that the box's top leaves the screen.
     */
    fun shift(box: BeaconUi.Box?, viewHeight: Float, covered: Float, margin: Float): Float {
        if (box == null || covered <= 0f) return 0f

        val need = box.bottom * viewHeight + margin - (viewHeight - covered)
        return need.coerceIn(0f, minOf(covered, box.top * viewHeight).coerceAtLeast(0f))
    }
}
