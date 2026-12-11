package app.gamenative.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import app.gamenative.PluviaApp
import app.gamenative.R

/** Timing of the splash (design canvas "ForeverGo splash concepts": Portal, inscribed monogram), in ms from start. */
internal object SplashTimeline {
    data class Phase(val start: Int, val duration: Int)

    // Phases are laid out on the canvas's 1750 ms timeline and played in PLAY_MS: 1.5 s with the fade (user, 2026-12-11).
    const val TOTAL_MS = 1750
    const val PLAY_MS = 1250
    const val FADE_MS = 250
    // Remove-animations mode: the finished crest, held briefly, then the same fade.
    const val STATIC_HOLD_MS = 300

    val PORTAL = Phase(0, 510)
    val FRAME = Phase(340, 395)
    val RINGS = Phase(620, 225)
    val PHONE = Phase(1015, 285)
    val MONO_W = Phase(1240, 340)
    val MONO_INFINITY = Phase(1355, 395)
    const val RUNE_COUNT = 24
    private const val RUNES_START = 620
    private const val RUNE_STEP = 23
    private const val RUNE_MS = 295

    fun progress(phase: Phase, t: Float) = ((t - phase.start) / phase.duration).coerceIn(0f, 1f)

    fun rune(index: Int, t: Float) = progress(Phase(RUNES_START + index * RUNE_STEP, RUNE_MS), t)

    fun fadeStart(reducedMotion: Boolean) = if (reducedMotion) STATIC_HOLD_MS else PLAY_MS

    /** A tap skips straight to the finished crest and starts the fade now (never later than planned). */
    fun skippedFadeStart(elapsed: Long, plannedFadeStart: Int) = minOf(elapsed, plannedFadeStart.toLong()).toInt()

    /** The animation time to draw: the finished crest once the fade has begun or motion is off. */
    fun drawTime(elapsed: Long, fadeStart: Int, reducedMotion: Boolean) = if (reducedMotion || elapsed >= fadeStart) TOTAL_MS.toFloat() else minOf(TOTAL_MS.toFloat(), elapsed * TOTAL_MS.toFloat() / PLAY_MS)

    fun alpha(elapsed: Long, fadeStart: Int) = 1f - ((elapsed - fadeStart).toFloat() / FADE_MS).coerceIn(0f, 1f)

    fun isDone(elapsed: Long, fadeStart: Int) = elapsed >= fadeStart + FADE_MS

    fun shouldShow(alreadyShown: Boolean, gameRunning: Boolean) = !alreadyShown && !gameRunning
}

// Once per process: an activity re-created later (back, rotation, relaunch) goes straight to the app.
private var shownThisProcess = false

private val Gold = Color(0xFFC6AF8D)
private val Blue = Color(0xFF016787)
private val Cream = Color(0xFFFFF2DF)
private val Dark = Color(0xFF101C25)
private val RingBrown = Color(0xFF765D40)
private val RuneBrown = Color(0xFF674F36)

private val EaseStandard = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val EaseSnap = CubicBezierEasing(0.3f, 1.4f, 0.5f, 1f)
private val EaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

private const val STAR = "M90 8 L115 33 H147 V147 H115 L90 172 L65 147 H33 V33 H65Z"
private val RUNE_SHAPES = listOf("M-3 -4 L3 0 L-3 4 M0 -3 V3", "M-3 -4 V4 M-3 -2 L3 -4 L1 0 L3 4", "M-4 0 L0 -4 L4 0 L0 4 Z M0 -4 V4", "M-4 -3 L0 1 L4 -3 M0 1 V5", "M-3 4 L0 -4 L3 4 M-2 1 H2", "M-3 -4 L3 -1 L-3 2 L3 5")
// The phone's monogram, from the master icon: the W first, then the cream infinity pieces.
private val MONOGRAM = listOf(
    "M103.42,95.11l22.79,98.03c.58,4.28-2.71,8.35-5.97,12.01h36.48c-1.37-3.53-2.58-6.73-2.57-10.81l7.86-35.78c2.29,10.71,4.45,21.28,6.77,32,1.35,4.86.5,10.28-1.53,14.59h36.29c-1.9-3.37-4.8-8.22-4.11-13.37l14.23-86.5c2.45-7.86,6.64-15.04,11.39-21.82-11.67.15-23.87-.28-35.12.28,4.47,4.19,1.36,10.97.95,15.99l-10.72,65.07c-.14-.13-.39-.27-.26-.68l-18.58-73.22c-6.63,24.17-11.38,48.96-18.57,72.96l-.27-.42-13.69-65.62.67-14.35h-34.58c4.49,2.3,6.91,7.34,8.55,11.65Z",
    "M139.72,135.63l3.08,14.77c1.65-6.18,3.19-12.41,4.68-18.59-2.61,1.28-5.21,2.57-7.76,3.83Z",
    "M176.06,136.96c.64-.32,1.12-.55,1.36-.67,1.33-.61,2.7-1.24,4.06-1.87l3.32-20.18c-1.36.6-2.69,1.2-3.98,1.78-2.51,1.11-5.06,2.26-7.63,3.46-.45.2-.93.42-1.4.63l4.27,16.84Z",
    "M112.18,148.57c-4.4,1.69-8.82,3.16-13.22,4.3-6.14,1.55-12.37,2.52-18.07,2.52-10.81,0-15.41-7.36-15.41-13.34s5.98-14.03,20.01-14.03c10.33,0,19.03,5.1,23.19,7.79l-1.13-3.75c-4.26-6.05-12.34-15.08-27.81-15.08-22.3,0-29.2,17.48-29.2,26.9,0,13.11,10.58,28.05,31.96,28.05,5.43,0,10.5.25,26.66-5.34,2.17-.73,4.39-1.54,6.65-2.4l-3.64-15.64Z",
    "M242.23,99.55c-6.19-.3-13.19.51-20.84,2.23-1.23.25-2.45.53-3.66.82-.46,1.16-.88,2.31-1.24,3.45l-2.52,15.34c9.63-3.1,16.54-4.47,21.18-5.03,2.67-.23,5.3-.32,7.89-.2,10.79.52,15.03,8.1,14.74,14.07-.29,5.97-6.65,13.72-20.66,13.04-14.01-.68-22.92-9.28-22.92-9.28,0,0,4.24,19.42,28.13,20.58,22.28,1.08,30.02-16.04,30.47-25.45.64-13.09-9.2-28.53-30.56-29.57Z"
)

private class CrestPaths {
    private fun parse(d: String) = PathParser().parsePathString(d).toPath()
    private fun circle(r: Float) = Path().apply { addOval(Rect(Offset(90f, 90f), r)) }

    val halo = circle(67f)
    val star = parse(STAR)
    val runes = RUNE_SHAPES.map(::parse)
    val monogram = MONOGRAM.map(::parse)
}

@Composable
fun ForeverGoSplash() {
    val show = remember { SplashTimeline.shouldShow(shownThisProcess, PluviaApp.xEnvironment != null).also { shownThisProcess = true } }
    if (!show) return

    val reducedMotion = remember { !ValueAnimator.areAnimatorsEnabled() }
    var elapsed by remember { mutableLongStateOf(0L) }
    var fadeStart by remember { mutableStateOf(SplashTimeline.fadeStart(reducedMotion)) }
    var done by remember { mutableStateOf(false) }
    val paths = remember { CrestPaths() }

    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (!SplashTimeline.isDone(elapsed, fadeStart)) elapsed = withFrameMillis { it } - start
        done = true
    }
    if (done) return

    val t = SplashTimeline.drawTime(elapsed, fadeStart, reducedMotion)
    val alpha = SplashTimeline.alpha(elapsed, fadeStart)
    Box(
        Modifier
            .fillMaxSize()
            .background(colorResource(R.color.splash_background).copy(alpha = alpha))
            .pointerInput(Unit) { detectTapGestures { fadeStart = SplashTimeline.skippedFadeStart(elapsed, fadeStart) } },
        Alignment.Center,
    ) {
        Canvas(Modifier.size(160.dp)) {
            val unit = size.minDimension / 180f
            scale(unit, unit, pivot = Offset.Zero) { drawCrest(paths, t, alpha) }
        }
    }
}

private fun ease(easing: Easing, phase: SplashTimeline.Phase, t: Float) = easing.transform(SplashTimeline.progress(phase, t))

private fun DrawScope.drawStrokeSegment(path: Path, fraction: Float, color: Color, width: Float) {
    if (fraction <= 0f || color.alpha <= 0f) return

    val segment = Path()
    val measure = PathMeasure().apply { setPath(path, false) }
    measure.getSegment(0f, measure.length * fraction, segment, true)
    drawPath(segment, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawCrest(paths: CrestPaths, t: Float, alpha: Float) {
    val center = Offset(90f, 90f)

    // The gold frame snaps in from 115 % with a slight overshoot as the portal finishes opening.
    val frame = ease(EaseSnap, SplashTimeline.FRAME, t)
    if (frame > 0f) scale(1.15f - 0.15f * frame, center) {
        val gold = Gold.copy(alpha = frame.coerceIn(0f, 1f) * alpha)
        drawPath(paths.halo, gold)
        drawPath(paths.star, gold)
    }

    val portal = ease(EaseStandard, SplashTimeline.PORTAL, t)
    drawCircle(Blue.copy(alpha = alpha), radius = 54f * portal, center = center)

    val rings = ease(EaseStandard, SplashTimeline.RINGS, t) * alpha
    drawCircle(RingBrown.copy(alpha = 0.65f * rings), 65f, center, style = Stroke(1f))
    drawCircle(Cream.copy(alpha = 0.65f * rings), 56.5f, center, style = Stroke(1f))

    val runeStroke = Stroke(1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    for (i in 0 until SplashTimeline.RUNE_COUNT) {
        val p = EaseOut.transform(SplashTimeline.rune(i, t))
        if (p <= 0f) continue

        // Each rune flares cream as it lights, then settles to the crest's brown.
        val color = lerp(Cream, RuneBrown, ((p - 0.6f) / 0.4f).coerceIn(0f, 1f)).copy(alpha = (p / 0.6f).coerceIn(0f, 1f) * alpha)
        rotate(i * 15f, center) { translate(90f, 29f) { drawPath(paths.runes[i % paths.runes.size], color, style = runeStroke) } }
    }

    val phone = ease(EaseStandard, SplashTimeline.PHONE, t)
    if (phone > 0f) translate(0f, -10f * (1f - phone)) {
        val a = phone * alpha
        drawRoundRect(Dark.copy(alpha = a), Offset(12f, 49f), Size(156f, 82f), CornerRadius(17f))
        drawRoundRect(Gold.copy(alpha = a), Offset(12f, 49f), Size(156f, 82f), CornerRadius(17f), style = Stroke(3f))
        drawRoundRect(Blue.copy(alpha = a), Offset(17f, 55f), Size(146f, 70f), CornerRadius(11f))
        drawRoundRect(Dark.copy(alpha = a), Offset(16f, 80f), Size(3f, 20f), CornerRadius(1.5f))
    }

    withTransform({ translate(21.458f, 27.951f); scale(0.43f, 0.43f, Offset.Zero) }) {
        paths.monogram.forEachIndexed { i, path ->
            val color = if (i == 0) Gold else Cream
            val p = ease(EaseInOut, if (i == 0) SplashTimeline.MONO_W else SplashTimeline.MONO_INFINITY, t)
            // The pen traces the outline first, then the fill comes up as the stroke lifts, ending exactly on the icon.
            val filled = ((p - 0.65f) / 0.35f).coerceIn(0f, 1f)
            drawStrokeSegment(path, (p / 0.65f).coerceIn(0f, 1f), color.copy(alpha = (1f - filled) * alpha), 2.5f)
            drawPath(path, color.copy(alpha = filled * alpha))
        }
    }
}
