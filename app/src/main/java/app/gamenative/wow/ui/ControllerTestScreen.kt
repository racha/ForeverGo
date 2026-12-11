package app.gamenative.wow.ui

import android.content.Intent
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gamenative.PluviaApp
import app.gamenative.R
import app.gamenative.events.AndroidEvent
import app.gamenative.wow.debug.ControllerTestLog
import app.gamenative.wow.debug.InputRouting
import app.gamenative.wow.ui.components.FwButton
import app.gamenative.wow.ui.components.FwButtonKind
import app.gamenative.wow.ui.components.FwTopBar
import app.gamenative.wow.ui.theme.Fw
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HOLD_TO_LEAVE_MS = 2_000L

/**
 * Settings, Controller test: every button press, the device it came from, and what the game would do
 * with it. Takes all button input while open, so B can be tested too; holding B (or tapping Back) leaves.
 */
@Composable
fun ControllerTestScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val leave by rememberUpdatedState(onBack)
    var sticks by remember { mutableStateOf<String?>(null) }
    var devices by remember { mutableStateOf(InputRouting.devices().map(InputRouting::describe)) }
    val presses = ControllerTestLog.presses

    DisposableEffect(Unit) {
        var holdJob: Job? = null
        val onKey: (AndroidEvent.KeyEvent) -> Boolean = { e ->
            val event = e.event
            val isLeaveKey = event.keyCode == KeyEvent.KEYCODE_BUTTON_B || event.keyCode == KeyEvent.KEYCODE_BACK
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                ControllerTestLog.add(event)
                devices = InputRouting.devices().map(InputRouting::describe)
                if (isLeaveKey) {
                    holdJob?.cancel()
                    holdJob = scope.launch {
                        delay(HOLD_TO_LEAVE_MS)
                        leave()
                    }
                }
            } else if (event.action == KeyEvent.ACTION_UP && isLeaveKey) {
                holdJob?.cancel()
            }
            true
        }
        val onMotion: (AndroidEvent.MotionEvent) -> Boolean = { e ->
            e.event?.let { sticks = describeAxes(it) }
            true
        }
        PluviaApp.events.on<AndroidEvent.KeyEvent, Boolean>(onKey)
        PluviaApp.events.on<AndroidEvent.MotionEvent, Boolean>(onMotion)
        onDispose {
            holdJob?.cancel()
            PluviaApp.events.off<AndroidEvent.KeyEvent, Boolean>(onKey)
            PluviaApp.events.off<AndroidEvent.MotionEvent, Boolean>(onMotion)
        }
    }

    Column(Modifier.fillMaxSize().background(Fw.Ground)) {
        FwTopBar(stringResource(R.string.fw_controller_test), onBack) {
            Text(
                stringResource(R.string.fw_hold_b_to_leave),
                style = Fw.Data,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            FwButton(
                stringResource(R.string.fw_clear),
                ControllerTestLog::clear,
                kind = FwButtonKind.Ghost,
                enabled = presses.isNotEmpty(),
            )
            FwButton(
                stringResource(R.string.fw_share_results),
                {
                    val text = ControllerTestLog.report(devices)
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    context.startActivity(Intent.createChooser(send, "Share controller test"))
                },
                kind = FwButtonKind.Ghost,
                enabled = presses.isNotEmpty(),
            )
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.fw_controller_test_explanation), style = Fw.Secondary)
            Text(sticks ?: stringResource(R.string.fw_move_a_stick_or_trigger_to_see), style = Fw.Data)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                DeviceCard(devices, Modifier.width(220.dp))
                PressCard(presses, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DeviceCard(devices: List<String>, modifier: Modifier) {
    Column(modifier.stoneCard(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.fw_input_devices).uppercase(), style = Fw.Label)
        devices.forEach { line ->
            val cut = line.lastIndexOf(": ")
            val name = if (cut >= 0) line.substring(0, cut) else line
            val kind = if (cut >= 0) line.substring(cut + 2) else ""
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = Fw.Heading.copy(fontSize = 13.sp, lineHeight = 16.sp))
                if (kind.isNotEmpty()) Text(kind, style = Fw.Data)
            }
        }
    }
}

@Composable
private fun PressCard(presses: List<ControllerTestLog.Press>, modifier: Modifier) {
    Column(modifier.stoneCard()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.fw_press).uppercase(), style = Fw.Label, modifier = Modifier.weight(1.1f))
            Text(stringResource(R.string.fw_from).uppercase(), style = Fw.Label, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.fw_in_the_game).uppercase(), style = Fw.Label, modifier = Modifier.weight(1.2f))
        }
        if (presses.isEmpty()) {
            Text(stringResource(R.string.fw_no_presses_yet), style = Fw.Secondary, modifier = Modifier.padding(top = 8.dp))
        } else {
            presses.forEach { press ->
                Box(Modifier.fillMaxWidth().height(1.dp).background(Fw.Rule))
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(press.key, style = Fw.Text.copy(fontSize = 13.sp, lineHeight = 18.sp), modifier = Modifier.weight(1.1f))
                    Text(press.device, style = Fw.Data, modifier = Modifier.weight(1f))
                    Text(press.result.detail, style = Fw.Data.copy(color = routeColor(press)), modifier = Modifier.weight(1.2f))
                }
            }
        }
    }
}

private fun routeColor(press: ControllerTestLog.Press): Color = when (press.result.route) {
    InputRouting.Route.CONTROLLER, InputRouting.Route.KEYBOARD -> Fw.Ok
    InputRouting.Route.GAME_MENU -> Fw.Brass
    InputRouting.Route.IGNORED -> Fw.Warn
}

private fun Modifier.stoneCard(): Modifier =
    background(Fw.Stone, Fw.CardShape)
        .border(1.dp, Fw.Rule, Fw.CardShape)
        .padding(horizontal = 14.dp, vertical = 12.dp)

private fun describeAxes(event: MotionEvent): String {
    fun f(axis: Int) = "%.2f".format(event.getAxisValue(axis))
    val lt = maxOf(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE))
    val rt = maxOf(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS))
    return "Left stick ${f(MotionEvent.AXIS_X)}, ${f(MotionEvent.AXIS_Y)} · Right stick ${f(MotionEvent.AXIS_Z)}, ${f(MotionEvent.AXIS_RZ)} · " +
        "L2 ${"%.2f".format(lt)} · R2 ${"%.2f".format(rt)} · D-pad ${f(MotionEvent.AXIS_HAT_X)}, ${f(MotionEvent.AXIS_HAT_Y)}"
}
