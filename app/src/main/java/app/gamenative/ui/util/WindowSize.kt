package app.gamenative.ui.util

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gamenative.PrefManager
import com.winlator.inputcontrols.ExternalController

@Composable
fun rememberScreenWidthDp(): Int {
    val configuration = LocalConfiguration.current
    return configuration.screenWidthDp
}

fun anyGameController(deviceIds: IntArray, isController: (Int) -> Boolean) = deviceIds.any(isController)

@Composable
fun rememberControllerConnected(): Boolean {
    val context = LocalContext.current
    val inputManager = remember { context.getSystemService(Context.INPUT_SERVICE) as InputManager }
    val isController = { id: Int -> ExternalController.isGameController(InputDevice.getDevice(id)) }
    var connected by remember { mutableStateOf(anyGameController(inputManager.inputDeviceIds, isController)) }
    DisposableEffect(inputManager) {
        val refresh = { connected = anyGameController(inputManager.inputDeviceIds, isController) }
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) = refresh()
            override fun onInputDeviceRemoved(deviceId: Int) = refresh()
            override fun onInputDeviceChanged(deviceId: Int) = refresh()
        }
        inputManager.registerInputDeviceListener(listener, null)
        onDispose { inputManager.unregisterInputDeviceListener(listener) }
    }
    return connected
}

@Composable
fun adaptivePanelWidth(preferredWidth: Dp, maxWidthPercent: Float = 0.85f): Dp {
    val screenWidthDp = rememberScreenWidthDp()
    val maxWidth = (screenWidthDp * maxWidthPercent).dp
    return minOf(preferredWidth, maxWidth)
}

