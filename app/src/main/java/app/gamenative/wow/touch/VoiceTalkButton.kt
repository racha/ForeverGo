package app.gamenative.wow.touch

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.winlator.xserver.XKeycode

/**
 * Hold-to-talk voice typing: opens WoW chat, dictates into it, leaves the message unsent. The view is the button's touch
 * area only: the addon draws the button (Buttons.lua key MIC, the slot look) and its Edit Mode moves it. The transcript
 * bubble draws outside it (the touch layer does not clip), above the button or below it near the top edge, growing toward
 * the screen centre.
 */
class VoiceTalkButton(context: Context, private val sink: TouchSink, private val typeText: (String) -> Unit, scale: Float = 1f) : View(context) {
    private val dp = resources.displayMetrics.density * scale
    private val radius get() = minOf(width, height) / 2f
    private val bubbleH = 40f * dp
    private val handler = Handler(Looper.getMainLooper())
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC101018.toInt() }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 15f * dp }
    private val rect = RectF()

    private var recognizer: SpeechRecognizer? = null
    private var pointerId = -1
    private var listening = false
    private var pending = false
    private var bubbleText = ""
    private val clearBubble = Runnable { bubbleText = ""; invalidate() }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!text.isNullOrBlank()) showBubble(text, 0L)
        }
        override fun onResults(results: Bundle?) {
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!pending) return
            pending = false
            if (text.isNullOrBlank()) return fail("No speech heard")
            showBubble(text, 1500L)
            typeText(text)
        }
        override fun onError(error: Int) {
            if (!pending) return
            pending = false
            fail("No speech heard")
        }
    }

    private fun cx() = width / 2f
    private fun cy() = height / 2f

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (pointerId != -1) return false
                val i = event.actionIndex
                if (Math.hypot((event.getX(i) - cx()).toDouble(), (event.getY(i) - cy()).toDouble()) > radius) return false
                pointerId = event.getPointerId(i)
                startTalking()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                if (pointerId == -1) return false
                val id = event.getPointerId(event.actionIndex)
                if (event.actionMasked != MotionEvent.ACTION_CANCEL && id != pointerId) return false
                pointerId = -1
                stopTalking()
                return true
            }
        }
        return pointerId != -1
    }

    private fun activity(): Activity? {
        var c: Context? = context
        while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
        return null
    }

    private fun startTalking() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            activity()?.let { ActivityCompat.requestPermissions(it, arrayOf(Manifest.permission.RECORD_AUDIO), 4711) }
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return showBubble("Voice typing unavailable", 1500L)
        sink.tap(Chord(emptyList(), XKeycode.KEY_ENTER))
        val sr = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { it.setRecognitionListener(listener); recognizer = it }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        listening = true
        pending = true
        tick(HapticFeedbackConstants.KEYBOARD_TAP)
        showBubble("Listening...", 0L)
        sr.startListening(intent)
    }

    private fun stopTalking() {
        if (!listening) return
        listening = false
        recognizer?.stopListening()
    }

    private fun fail(message: String) {
        sink.tap(Chord(emptyList(), XKeycode.KEY_ESC))
        showBubble(message, 1500L)
    }

    private fun showBubble(text: String, clearAfterMs: Long) {
        bubbleText = text
        handler.removeCallbacks(clearBubble)
        if (clearAfterMs > 0) handler.postDelayed(clearBubble, clearAfterMs)
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
        listening = false
        pending = false
        recognizer?.destroy()
        recognizer = null
    }

    override fun onDraw(canvas: Canvas) {
        if (bubbleText.isNotEmpty()) {
            val maxW = 232f * dp
            val shown = textPaint.breakText(bubbleText, false, maxW - 20f * dp, null).let { n -> if (n < bubbleText.length) "…" + bubbleText.takeLast(n - 1) else bubbleText }
            val w = textPaint.measureText(shown) + 20f * dp
            val parentW = (parent as? View)?.width ?: 0
            val left = if (x + width / 2f < parentW / 2f) 0f else width - w
            val top = if (y > bubbleH) -bubbleH else height + 6f * dp
            rect.set(left, top, left + w, top + bubbleH - 6f * dp)
            canvas.drawRoundRect(rect, 10f * dp, 10f * dp, bubblePaint)
            canvas.drawText(shown, rect.left + 10f * dp, rect.centerY() + textPaint.textSize * 0.35f, textPaint)
        }
    }
}
