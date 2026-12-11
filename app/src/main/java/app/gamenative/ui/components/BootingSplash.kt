package app.gamenative.ui.components

import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.fadeIn
import androidx.compose.runtime.remember
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.interaction.MutableInteractionSource

import app.gamenative.R
import app.gamenative.PluviaApp
import app.gamenative.ui.util.rememberControllerConnected
import app.gamenative.wow.ui.theme.Fw
import app.gamenative.events.AndroidEvent
import app.gamenative.wow.ui.components.fwFocus
import app.gamenative.wow.ui.components.ArtImage
import app.gamenative.wow.ui.components.ForeverArt
import app.gamenative.wow.ui.components.FwProgress

@Composable
fun BootingSplash(
    visible: Boolean = true,
    text: String = "Initializing...",
    progress: Float = -1f,
    onAbort: (() -> Unit)? = null,
) {
    if (visible && onAbort != null) {
        DisposableEffect(visible) {
            var start = false
            var select = false
            var l2 = false
            var r2 = false
            var aborted = false

            fun check(): Boolean = (!aborted && start && select && l2 && r2).also {
                if (it) {
                    aborted = true
                    onAbort()
                }
            }

            val keyHandler: (AndroidEvent.KeyEvent) -> Boolean = keyHandler@ { event ->
                val down = event.event.action == KeyEvent.ACTION_DOWN
                when (event.event.keyCode) {
                    KeyEvent.KEYCODE_BUTTON_START -> start = down
                    KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BACK -> select = down
                    KeyEvent.KEYCODE_BUTTON_L2 -> l2 = down
                    KeyEvent.KEYCODE_BUTTON_R2 -> r2 = down
                    else -> return@keyHandler false
                }
                check() || (down && (start || select || l2 || r2))
            }

            val motionHandler: (AndroidEvent.MotionEvent) -> Boolean = { event ->
                event.event?.let { me ->
                    l2 = maxOf(me.getAxisValue(MotionEvent.AXIS_LTRIGGER), me.getAxisValue(MotionEvent.AXIS_BRAKE)) >= 0.3f
                    r2 = maxOf(me.getAxisValue(MotionEvent.AXIS_RTRIGGER), me.getAxisValue(MotionEvent.AXIS_GAS)) >= 0.3f
                    check()
                } ?: false
            }

            PluviaApp.events.on<AndroidEvent.KeyEvent, Boolean>(keyHandler)
            PluviaApp.events.on<AndroidEvent.MotionEvent, Boolean>(motionHandler)
            onDispose {
                PluviaApp.events.off<AndroidEvent.KeyEvent, Boolean>(keyHandler)
                PluviaApp.events.off<AndroidEvent.MotionEvent, Boolean>(motionHandler)
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 400)),
        exit = fadeOut(animationSpec = tween(durationMillis = 300)),
    ) {
        val back = remember { MutableInteractionSource() }
        Box(modifier = Modifier.fillMaxSize().background(Fw.Ground)) {
            ArtImage(ForeverArt.KEY_ART, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Fw.Ground.copy(alpha = 0.6f)))
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 28.dp, bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.fw_starting_wow),
                    style = Fw.Hero.copy(fontSize = 26.sp, lineHeight = 30.sp),
                )
                FwProgress(
                    fraction = progress.takeIf { it >= 0f },
                    modifier = Modifier.widthIn(max = 420.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = text,
                        style = Fw.Text.copy(fontSize = 14.sp, fontWeight = FontWeight(500)),
                        modifier = Modifier.weight(1f),
                    )
                    if (rememberControllerConnected()) Text(text = stringResource(R.string.fw_return_to_setup), style = Fw.Secondary, textAlign = TextAlign.End)
                }
            }
            if (onAbort != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp)
                        .size(40.dp)
                        .fwFocus(back, Fw.Shape, lift = false)
                        .background(Fw.Ground.copy(alpha = .82f), Fw.Shape)
                        .clickable(interactionSource = back, indication = null, onClick = onAbort),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = Fw.Bone,
                    )
                }
            }
        }
    }
}
