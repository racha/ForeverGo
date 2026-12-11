package app.gamenative.wow.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.gamenative.wow.install.DownloadSpeed
import app.gamenative.wow.install.InstallProgress

/** Download speed in bytes per second for a stream of [progress] updates, averaged over [windowMs]. */
@Composable
fun rememberDownloadSpeed(progress: InstallProgress?, windowMs: Long = 3_000): Long? {
    val speed = remember { DownloadSpeed(windowMs) }
    var bytesPerSecond by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(progress) {
        progress?.let { p -> speed.add(p.fetchedBytes, System.nanoTime() / 1_000_000)?.let { bytesPerSecond = it } }
    }
    return bytesPerSecond
}
