package app.gamenative.wow.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.gamenative.R
import app.gamenative.ui.screen.wow.GpuProfile
import app.gamenative.wow.DriverKind
import app.gamenative.wow.GraphicsDrivers
import app.gamenative.wow.GraphicsOption
import app.gamenative.wow.GraphicsPlan
import app.gamenative.wow.GraphicsTuning
import app.gamenative.wow.GraphicsWrapper
import app.gamenative.wow.resolveGraphics
import app.gamenative.wow.ui.components.FwChevron
import app.gamenative.wow.ui.components.FwChoiceRow
import app.gamenative.wow.ui.components.FwGroup
import app.gamenative.wow.ui.components.FwIcons
import app.gamenative.wow.ui.components.FwSettingRow
import app.gamenative.wow.ui.theme.Fw
import com.winlator.core.envvars.EnvVars

/**
 * Settings, Graphics, Driver, Fine tuning: what the next launch will use, and overrides for this driver and wrapper.
 * It reads the same plan as the launch, and lists only the options that plan accepts. [before] are the rows above its own.
 */
@Composable
internal fun AdvancedGraphicsSection(gpu: GpuProfile, driver: String?, wrapper: GraphicsWrapper, before: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    val saved = GraphicsTuning.load(context)
    val plan = remember(gpu, driver, wrapper, saved) { resolveGraphics(context, gpu, driver, wrapper) }
    val overrides = plan.overrides
    FwGroup {
        before()

        FwSettingRow(
            title = stringResource(R.string.fw_fine_tuning),
            onClick = { open = !open },
            icon = FwIcons.Tune,
            value = if (overrides.isEmpty()) stringResource(R.string.fw_wrapper_automatic) else stringResource(R.string.fw_fine_tuning_changed, overrides.size),
        ) {
            Box(Modifier.rotate(if (open) 90f else 0f)) { FwChevron() }
        }
    }
    if (!open) return

    FwGroup {
        PlanFacts(gpu, plan)

        GraphicsOption.entries.forEach { option ->
            val values = plan.choices[option].orEmpty()
            if (values.isEmpty()) return@forEach

            val choices = listOf<String?>(null) + values
            TuningRow(
                icon = option.icon,
                title = option.title,
                detail = option.detail,
                labels = choices.map { stringResource(valueLabel(option, it)) },
                selected = choices.indexOf(overrides[option]),
                onSelect = {
                    GraphicsTuning.choose(context, option, choices[it])
                    NextPlay.pending = true
                },
            )
        }
    }
}

@Composable
private fun PlanFacts(gpu: GpuProfile, plan: GraphicsPlan) {
    val driverName = if (plan.driver == GraphicsDrivers.SYSTEM) driverTitle(plan.driver) else plan.driver
    val flags = remember(plan) { EnvVars(plan.env).get("TU_DEBUG") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(stringResource(R.string.fw_tuning_gpu, gpu.label), style = Fw.Data)
        Text(stringResource(R.string.fw_tuning_driver, driverName, wrapperTitle(plan.wrapper)), style = Fw.Data)
        Text(stringResource(R.string.fw_tuning_dxvk, plan.dxvk), style = Fw.Data)
        if (flags.isNotEmpty()) Text(stringResource(R.string.fw_tuning_flags, flags), style = Fw.Data)

        if (plan.kind == DriverKind.PANVK) Text(stringResource(R.string.fw_tuning_panvk), style = Fw.Secondary, modifier = Modifier.padding(top = 8.dp))
        Text(stringResource(R.string.fw_tuning_explanation), style = Fw.Secondary, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun TuningRow(icon: ImageVector, @StringRes title: Int, @StringRes detail: Int, labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column {
        FwChoiceRow(stringResource(title), labels, selected, onSelect, icon = icon)

        Text(stringResource(detail), style = Fw.Data, modifier = Modifier.padding(start = 46.dp, end = 14.dp, bottom = 10.dp))
    }
}

private val GraphicsOption.icon: ImageVector
    get() = when (this) {
        GraphicsOption.RENDER -> FwIcons.FrameGen
        GraphicsOption.LRZ -> FwIcons.Detailed
        GraphicsOption.UBWC -> FwIcons.Phone
        GraphicsOption.BCN -> FwIcons.Picture
        GraphicsOption.TEXTURE_CACHE, GraphicsOption.SHADER_CACHE -> FwIcons.Storage
        GraphicsOption.MEMORY -> FwIcons.Chip
        GraphicsOption.SHADER_HUD -> FwIcons.Stats
        GraphicsOption.SYNC -> FwIcons.FrameGen
        GraphicsOption.DXVK -> FwIcons.Addons
    }

private val GraphicsOption.title: Int
    get() = when (this) {
        GraphicsOption.RENDER -> R.string.fw_tuning_render
        GraphicsOption.LRZ -> R.string.fw_tuning_lrz
        GraphicsOption.UBWC -> R.string.fw_tuning_ubwc
        GraphicsOption.BCN -> R.string.fw_tuning_bcn
        GraphicsOption.TEXTURE_CACHE -> R.string.fw_tuning_texture_cache
        GraphicsOption.MEMORY -> R.string.fw_tuning_memory
        GraphicsOption.SHADER_CACHE -> R.string.fw_tuning_shader_cache
        GraphicsOption.SHADER_HUD -> R.string.fw_tuning_shader_hud
        GraphicsOption.SYNC -> R.string.fw_tuning_sync
        GraphicsOption.DXVK -> R.string.fw_tuning_dxvk_choice
    }

private val GraphicsOption.detail: Int
    get() = when (this) {
        GraphicsOption.RENDER -> R.string.fw_tuning_render_detail
        GraphicsOption.LRZ -> R.string.fw_tuning_lrz_detail
        GraphicsOption.UBWC -> R.string.fw_tuning_ubwc_detail
        GraphicsOption.BCN -> R.string.fw_tuning_bcn_detail
        GraphicsOption.TEXTURE_CACHE -> R.string.fw_tuning_texture_cache_detail
        GraphicsOption.MEMORY -> R.string.fw_tuning_memory_detail
        GraphicsOption.SHADER_CACHE -> R.string.fw_tuning_shader_cache_detail
        GraphicsOption.SHADER_HUD -> R.string.fw_tuning_shader_hud_detail
        GraphicsOption.SYNC -> R.string.fw_tuning_sync_detail
        GraphicsOption.DXVK -> R.string.fw_tuning_dxvk_choice_detail
    }

@StringRes
private fun valueLabel(option: GraphicsOption, value: String?): Int = when (value) {
    null -> if (option == GraphicsOption.SHADER_HUD || option == GraphicsOption.SYNC) R.string.fw_off else R.string.fw_wrapper_automatic
    "on" -> R.string.fw_on
    "sysmem" -> R.string.fw_tuning_sysmem
    "gmem" -> R.string.fw_tuning_gmem
    "full" -> R.string.fw_tuning_always
    "standard" -> R.string.fw_wrapper_standard
    "patched" -> R.string.fw_tuning_dxvk_patched
    "1024" -> R.string.fw_tuning_memory_1024
    "1536" -> R.string.fw_tuning_memory_1536
    "2048" -> R.string.fw_tuning_memory_2048
    "3072" -> R.string.fw_tuning_memory_3072
    "4096" -> R.string.fw_tuning_memory_4096
    else -> R.string.fw_off
}
