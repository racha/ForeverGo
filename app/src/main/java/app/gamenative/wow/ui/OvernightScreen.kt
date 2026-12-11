package app.gamenative.wow.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import app.gamenative.PluviaApp
import app.gamenative.R
import app.gamenative.events.AndroidEvent
import app.gamenative.wow.install.DownloadSpeed
import app.gamenative.wow.install.InstallController
import app.gamenative.wow.install.InstallProgress
import app.gamenative.wow.install.InstallUiState
import app.gamenative.wow.ui.components.rememberDownloadSpeed
import app.gamenative.wow.ui.theme.Fw
import kotlin.random.Random
import kotlinx.coroutines.delay

private const val MOVE_EVERY_MS = 60_000L
private const val DIM_BRIGHTNESS = 0.01f
private val OvernightInk = Color(0xFF5E6B73)
private val OvernightPercent = Color(0xFF6F7A80)
private val OvernightTrack = Color(0xFF0B151C)
private val OvernightFill = Color(0xFF016787)
private val OvernightHint = Color(0xFF4E6271)

/**
 * Game files, Overnight mode: keeps the app on screen during a long download, so Android doesn't pause it
 * after hours in the background, with the screen at its dimmest and nearly all black. The few lines of
 * progress move every minute so nothing stays lit in one place. A tap or any button leaves.
 */
@Composable
fun OvernightScreen(onBack: () -> Unit) {
    val activity = LocalContext.current.findActivity()
    val state by InstallController.state.collectAsState()
    val leave by rememberUpdatedState(onBack)
    val running = state as? InstallUiState.Running
    val speed = rememberDownloadSpeed(running?.progress, windowMs = 15_000)
    var x by remember { mutableFloatStateOf(0f) }
    var y by remember { mutableFloatStateOf(0f) }

    DisposableEffect(activity) {
        val window = activity?.window
        val brightness = window?.attributes?.screenBrightness
        window?.let { it.attributes = it.attributes.apply { screenBrightness = DIM_BRIGHTNESS } }
        onDispose {
            window?.let { w ->
                w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (brightness != null) w.attributes = w.attributes.apply { screenBrightness = brightness }
            }
        }
    }
    // The screen stays on only while there's something to wait for; once it's done or stopped it may sleep.
    LaunchedEffect(running != null) {
        val window = activity?.window ?: return@LaunchedEffect
        if (running != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(MOVE_EVERY_MS)
            x = Random.nextFloat() * 1.6f - 0.8f
            y = Random.nextFloat() * 1.6f - 0.8f
        }
    }
    DisposableEffect(Unit) {
        val onKey: (AndroidEvent.KeyEvent) -> Boolean = { e ->
            if (e.event.action == KeyEvent.ACTION_UP) leave()
            true
        }
        PluviaApp.events.on<AndroidEvent.KeyEvent, Boolean>(onKey)
        onDispose { PluviaApp.events.off<AndroidEvent.KeyEvent, Boolean>(onKey) }
    }
    BackHandler(onBack = onBack)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .pointerInput(Unit) { detectTapGestures { leave() } },
    ) {
        Box(Modifier.fillMaxSize().padding(bottom = 52.dp)) {
            Column(
                Modifier.align(BiasAlignment(x, y)).padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (val s = state) {
                    is InstallUiState.Running -> RunningOvernight(s, speed)
                    is InstallUiState.Done -> {
                        OvernightTitle(stringResource(R.string.fw_download_complete))
                        OvernightPercentText("100%")
                        OvernightBar(1f)
                    }
                    is InstallUiState.Paused -> {
                        OvernightTitle(s.reason ?: stringResource(R.string.fw_download_paused))
                        val fraction = s.progress?.fraction
                        if (fraction != null) {
                            OvernightPercentText("${(fraction * 100).toInt()}%")
                            OvernightBar(fraction)
                        }
                        s.progress?.takeIf { it.totalBytes > 0 }?.let { OvernightDetail(it.sizeText) }
                    }
                    is InstallUiState.Failed -> OvernightTitle(stringResource(R.string.fw_the_download_stopped_1_s_3, s.message))
                    InstallUiState.Idle -> OvernightTitle(stringResource(R.string.fw_nothing_is_downloading))
                }
            }
        }
        Text(
            stringResource(R.string.fw_tap_or_press_any_button_to_wake),
            modifier = Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = 18.dp),
            style = Fw.Data.copy(color = OvernightHint),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RunningOvernight(state: InstallUiState.Running, speed: Long?) {
    val progress = state.progress
    val fraction = progress.fraction
    val downloading = stringResource(
        if (state.request.full) R.string.fw_downloading_all_game_data else R.string.fw_downloading_the_game,
    )
    if (fraction == null) {
        OvernightTitle(stringResource(R.string.fw_preparing))
        OvernightBar(null)
        OvernightDetail(downloading)
    } else {
        OvernightTitle(downloading)
        OvernightPercentText("${(fraction * 100).toInt()}%")
        OvernightBar(fraction)
        OvernightDetail(overnightSizes(progress, speed))
    }
}

private fun overnightSizes(progress: InstallProgress, speed: Long?): String {
    val parts = mutableListOf<String>()
    if (progress.totalBytes > 0) parts += DownloadSpeed.summary(progress, speed)
    progress.stepText?.let { parts += it }
    return parts.joinToString("  ·  ")
}

@Composable
private fun OvernightTitle(text: String) {
    Text(
        text.uppercase(),
        style = Fw.Label.copy(color = OvernightInk),
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = 420.dp),
    )
}

@Composable
private fun OvernightPercentText(text: String) {
    Text(
        text,
        style = Fw.Hero.copy(
            fontWeight = FontWeight(300),
            fontSize = 64.sp,
            lineHeight = 68.sp,
            color = OvernightPercent,
            fontFeatureSettings = "tnum",
        ),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun OvernightBar(fraction: Float?) {
    Box(Modifier.width(280.dp).height(4.dp).background(OvernightTrack)) {
        if (fraction != null && fraction > 0f) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(OvernightFill))
        }
    }
}

@Composable
private fun OvernightDetail(text: String) {
    if (text.isEmpty()) return
    Text(
        text,
        style = Fw.Data.copy(color = OvernightInk),
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = 420.dp),
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
