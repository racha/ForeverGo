package app.gamenative.ui.component

import timber.log.Timber
import android.view.KeyEvent
import android.os.SystemClock
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.min
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import com.winlator.container.Container
import com.winlator.renderer.GLRenderer
import androidx.compose.animation.fadeIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.fadeOut
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.border
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import com.winlator.winhandler.ProcessInfo
import com.winlator.renderer.VulkanRenderer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Speed
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.BugReport
import app.gamenative.wow.debug.DebugReport
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource

import app.gamenative.R
import app.gamenative.PluviaApp
import app.gamenative.PrefManager
import app.gamenative.wow.ui.theme.Fw
import app.gamenative.wow.touch.SessionMode
import app.gamenative.wow.touch.TouchOption
import app.gamenative.wow.touch.TouchSession
import app.gamenative.wow.touch.TouchSettings
import app.gamenative.wow.touch.UiMode
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.platform.LocalContext
import app.gamenative.ui.theme.PluviaTheme
import app.gamenative.wow.ui.BackPressGuard
import app.gamenative.ui.data.PerformanceHudSize
import app.gamenative.ui.util.adaptivePanelWidth
import app.gamenative.ui.data.PerformanceHudConfig
import app.gamenative.utils.MathUtils.normalizedProgress

object QuickMenuAction {
    const val KEYBOARD = 1
    const val EXIT_GAME = 3
    const val PERFORMANCE_HUD = 6
    const val PASTE = 12
    const val OPEN_HUB = 13
    const val RELOAD = 14
    const val REPORT_ISSUE = 15
}

private object QuickMenuTab {
    const val HUD = 0
    const val LSFG = 1
    const val EFFECTS = 2
    const val CONTROLLER = 3
    const val TOOLS = 4
}

data class QuickMenuItem(
    val id: Int,
    val icon: ImageVector,
    val labelResId: Int,
    val accentColor: Color = Color.Unspecified,
    val enabled: Boolean = true,
)

private enum class PerformanceHudPreset(val labelResId: Int) {
    FPS_ONLY(R.string.performance_hud_preset_fps_only),
    ESSENTIAL(R.string.performance_hud_preset_essential),
    BATTERY(R.string.performance_hud_preset_battery),
    FULL(R.string.performance_hud_preset_full),
}

private fun applyPerformanceHudPreset(
    currentConfig: PerformanceHudConfig,
    preset: PerformanceHudPreset,
): PerformanceHudConfig {
    return when (preset) {
        PerformanceHudPreset.FPS_ONLY -> currentConfig.copy(
            showFrameRate = true,
            showCpuUsage = false,
            showGpuUsage = false,
            showRamUsage = false,
            showBatteryLevel = false,
            showPowerDraw = false,
            showBatteryRuntime = false,
            showBatteryTemperature = false,
            showClockTime = false,
            showCpuTemperature = false,
            showGpuTemperature = false,
            showFrameRateGraph = false,
            showCpuUsageGraph = false,
            showGpuUsageGraph = false,
        )

        PerformanceHudPreset.ESSENTIAL -> currentConfig.copy(
            showFrameRate = true,
            showCpuUsage = true,
            showGpuUsage = true,
            showRamUsage = true,
            showBatteryLevel = false,
            showPowerDraw = false,
            showBatteryRuntime = false,
            showBatteryTemperature = false,
            showClockTime = false,
            showCpuTemperature = false,
            showGpuTemperature = false,
            showFrameRateGraph = false,
            showCpuUsageGraph = false,
            showGpuUsageGraph = false,
        )

        PerformanceHudPreset.BATTERY -> currentConfig.copy(
            showFrameRate = true,
            showCpuUsage = true,
            showGpuUsage = true,
            showRamUsage = true,
            showBatteryLevel = true,
            showPowerDraw = false,
            showBatteryRuntime = true,
            showBatteryTemperature = true,
            showClockTime = false,
            showCpuTemperature = false,
            showGpuTemperature = false,
            showFrameRateGraph = true,
            showCpuUsageGraph = false,
            showGpuUsageGraph = false,
        )

        PerformanceHudPreset.FULL -> currentConfig.copy(
            showFrameRate = true,
            showCpuUsage = true,
            showGpuUsage = true,
            showRamUsage = true,
            showBatteryLevel = true,
            showPowerDraw = true,
            showBatteryRuntime = true,
            showBatteryTemperature = true,
            showClockTime = true,
            showCpuTemperature = true,
            showGpuTemperature = true,
            showFrameRateGraph = true,
            showCpuUsageGraph = true,
            showGpuUsageGraph = true,
        )
    }
}

private fun matchesPerformanceHudPreset(
    currentConfig: PerformanceHudConfig,
    preset: PerformanceHudPreset,
): Boolean {
    val presetConfig = applyPerformanceHudPreset(currentConfig, preset)
    return currentConfig.showFrameRate == presetConfig.showFrameRate &&
        currentConfig.showCpuUsage == presetConfig.showCpuUsage &&
        currentConfig.showGpuUsage == presetConfig.showGpuUsage &&
        currentConfig.showRamUsage == presetConfig.showRamUsage &&
        currentConfig.showBatteryLevel == presetConfig.showBatteryLevel &&
        currentConfig.showPowerDraw == presetConfig.showPowerDraw &&
        currentConfig.showBatteryRuntime == presetConfig.showBatteryRuntime &&
        currentConfig.showBatteryTemperature == presetConfig.showBatteryTemperature &&
        currentConfig.showClockTime == presetConfig.showClockTime &&
        currentConfig.showCpuTemperature == presetConfig.showCpuTemperature &&
        currentConfig.showGpuTemperature == presetConfig.showGpuTemperature &&
        currentConfig.showFrameRateGraph == presetConfig.showFrameRateGraph &&
        currentConfig.showCpuUsageGraph == presetConfig.showCpuUsageGraph &&
        currentConfig.showGpuUsageGraph == presetConfig.showGpuUsageGraph
}

// fpsLimiterSteps / fpsLimiterCurrentIndex / fpsLimiterProgress /
// nextFpsLimiterValue / previousFpsLimiterValue live in FpsLimiterUtils.kt

/** Performance HUD + FPS limiter state/callbacks as one QuickMenu parameter instead of eight —
 * XServerScreen's call site sits at the dex verifier's 255-register limit, and every argument
 * of that call costs a register there (a runtime VerifyError from exactly that was reproduced
 * on device). */
class PerformanceQuickMenuState(
    val hudEnabled: Boolean = false,
    val hudConfig: PerformanceHudConfig = PerformanceHudConfig(),
    val fpsLimiterEnabled: Boolean = true,
    val fpsLimiterTarget: Int = 60,
    val fpsLimiterMax: Int = 60,
    val onHudConfigChanged: (PerformanceHudConfig) -> Unit = {},
    val onFpsLimiterEnabledChanged: (Boolean) -> Unit = {},
    val onFpsLimiterChanged: (Int) -> Unit = {},
)

/** LSFG hot-reload state/callbacks as one QuickMenu parameter instead of seven — same
 * register-limit reason as [PerformanceQuickMenuState]. Tab only visible when [isAvailable]. */
class LsfgQuickMenuState(
    val isAvailable: Boolean = false,
    val multiplier: Int = 2,
    val flowScale: Float = 0.80f,
    val performanceMode: Boolean = true,
    val onMultiplierChanged: (Int) -> Unit = {},
    val onFlowScaleChanged: (Float) -> Unit = {},
    val onPerformanceModeChanged: (Boolean) -> Unit = {},
)

@Composable
fun QuickMenu(
    isVisible: Boolean,
    onDismiss: () -> Unit,
    onItemSelected: (Int) -> Boolean,
    renderer: VulkanRenderer? = null,
    glRenderer: GLRenderer? = null,
    container: Container? = null,
    wineProcesses: List<ProcessInfo> = emptyList(),
    isWineProcessesLoading: Boolean = false,
    onToolsVisibilityChanged: (Boolean) -> Unit = {},
    onEndWineProcess: (ProcessInfo) -> Unit = {},
    performance: PerformanceQuickMenuState = PerformanceQuickMenuState(),
    lsfg: LsfgQuickMenuState = LsfgQuickMenuState(),
    onAnimationComplete: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isPerformanceHudEnabled = performance.hudEnabled
    val performanceHudConfig = performance.hudConfig
    val fpsLimiterEnabled = performance.fpsLimiterEnabled
    val fpsLimiterTarget = performance.fpsLimiterTarget
    val fpsLimiterMax = performance.fpsLimiterMax
    val onPerformanceHudConfigChanged = performance.onHudConfigChanged
    val onFpsLimiterEnabledChanged = performance.onFpsLimiterEnabledChanged
    val onFpsLimiterChanged = performance.onFpsLimiterChanged
    val isLsfgAvailable = lsfg.isAvailable
    val lsfgMultiplier = lsfg.multiplier
    val lsfgFlowScale = lsfg.flowScale
    val lsfgPerformanceMode = lsfg.performanceMode
    val onLsfgMultiplierChanged = lsfg.onMultiplierChanged
    val onLsfgFlowScaleChanged = lsfg.onFlowScaleChanged
    val onLsfgPerformanceModeChanged = lsfg.onPerformanceModeChanged
    val exitGameItem = QuickMenuItem(
        id = QuickMenuAction.EXIT_GAME,
        icon = Icons.AutoMirrored.Filled.ExitToApp,
        labelResId = R.string.exit_game,
        accentColor = PluviaTheme.colors.accentDanger,
    )

    // Kept here rather than plumbed through XServerScreen: that composable sits at the
    // dex verifier's register limit and extra locals can produce invalid bytecode.

    val controllerItems = buildList {
        add(
            QuickMenuItem(
                id = QuickMenuAction.KEYBOARD,
                icon = Icons.Default.Keyboard,
                labelResId = R.string.keyboard,
            )
        )
        add(
            QuickMenuItem(
                id = QuickMenuAction.PASTE,
                icon = Icons.Default.ContentPaste,
                labelResId = R.string.fw_paste,
            )
        )
    }

    var lsfgPresentMode by remember(container?.id) {
        mutableStateOf(container?.let { app.gamenative.utils.LsfgQuickMenuHelper.presentMode(it) } ?: "mailbox")
    }
    var lsfgBackend by remember(container?.id) {
        mutableStateOf(container?.let { app.gamenative.utils.LsfgVkManager.backend(it) } ?: "native")
    }

    var selectedTab by rememberSaveable {
        mutableIntStateOf(
            when {
                PrefManager.quickMenuLastTab == QuickMenuTab.LSFG && !isLsfgAvailable -> QuickMenuTab.HUD
                else -> PrefManager.quickMenuLastTab
            }
        )
    }
    val hudScrollState = rememberScrollState()
    val effectsScrollState = rememberScrollState()
    val lsfgScrollState = rememberScrollState()
    val effectsTabFocusRequester = remember { FocusRequester() }
    val controllerScrollState = rememberScrollState()
    val lsfgTabFocusRequester = remember { FocusRequester() }
    val hudTabFocusRequester = remember { FocusRequester() }
    val controllerTabFocusRequester = remember { FocusRequester() }
    val toolsTabFocusRequester = remember { FocusRequester() }
    val hudItemFocusRequester = remember { FocusRequester() }
    val effectsItemFocusRequester = remember { FocusRequester() }
    val controllerItemFocusRequester = remember { FocusRequester() }
    val toolsItemFocusRequester = remember { FocusRequester() }
    val lsfgItemFocusRequester = remember { FocusRequester() }
    val exitFocusRequester = remember { FocusRequester() }

    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = isVisible

    LaunchedEffect(visibleState.currentState, visibleState.isIdle) {
        if (visibleState.isIdle) {
            onAnimationComplete(visibleState.currentState)
        }
    }

    BackHandler(enabled = isVisible) {
        if (BackPressGuard.onCallback(SystemClock.uptimeMillis())) onDismiss()
    }

    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(150)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF050608).copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visibleState = visibleState,
            enter = slideInHorizontally(
                initialOffsetX = { it },
                animationSpec = tween(200),
            ),
            exit = slideOutHorizontally(
                targetOffsetX = { it },
                animationSpec = tween(150),
            ),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            val panelWidth = min(356.dp, adaptivePanelWidth(400.dp))

            Surface(
                modifier = Modifier
                    .width(panelWidth)
                    .fillMaxHeight(),
                shape = RectangleShape,
                color = Fw.Rail,
                tonalElevation = 0.dp,
                shadowElevation = 24.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            drawContent()
                            val stroke = 1.dp.toPx()
                            drawLine(
                                color = Fw.DialogLine,
                                start = Offset(stroke / 2f, 0f),
                                end = Offset(stroke / 2f, size.height),
                                strokeWidth = stroke,
                            )
                        }
                        .statusBarsPadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.quick_menu_title),
                            style = Fw.Heading.copy(fontSize = 16.sp),
                            modifier = Modifier.weight(1f),
                        )
                        QuickMenuCloseButton(onClick = onDismiss)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        QuickMenuTabButton(
                            icon = Icons.Default.Gamepad,
                            labelResId = R.string.fw_qm_tab_controller,
                            selected = selectedTab == QuickMenuTab.CONTROLLER,
                            onSelected = {
                                selectedTab = QuickMenuTab.CONTROLLER
                                PrefManager.quickMenuLastTab = selectedTab
                            },
                            modifier = Modifier.weight(1f),
                            focusRequester = controllerTabFocusRequester,
                        )
                        QuickMenuTabButton(
                            icon = Icons.Default.QueryStats,
                            labelResId = R.string.fw_qm_tab_hud,
                            selected = selectedTab == QuickMenuTab.HUD,
                            onSelected = {
                                selectedTab = QuickMenuTab.HUD
                                PrefManager.quickMenuLastTab = selectedTab
                            },
                            modifier = Modifier.weight(1f),
                            focusRequester = hudTabFocusRequester,
                        )
                        if (isLsfgAvailable) {
                            QuickMenuTabButton(
                                icon = Icons.Default.Speed,
                                labelResId = R.string.fw_qm_tab_lsfg,
                                selected = selectedTab == QuickMenuTab.LSFG,
                                onSelected = {
                                    selectedTab = QuickMenuTab.LSFG
                                    PrefManager.quickMenuLastTab = selectedTab
                                },
                                modifier = Modifier.weight(1f),
                                focusRequester = lsfgTabFocusRequester,
                            )
                        }
                        if (renderer != null || glRenderer != null) {
                            QuickMenuTabButton(
                                icon = Icons.Default.AutoFixHigh,
                                labelResId = R.string.fw_qm_tab_effects,
                                selected = selectedTab == QuickMenuTab.EFFECTS,
                                onSelected = {
                                    selectedTab = QuickMenuTab.EFFECTS
                                    PrefManager.quickMenuLastTab = selectedTab
                                },
                                modifier = Modifier.weight(1f),
                                focusRequester = effectsTabFocusRequester,
                            )
                        }
                        QuickMenuTabButton(
                            icon = Icons.Default.BarChart,
                            labelResId = R.string.fw_qm_tab_tools,
                            selected = selectedTab == QuickMenuTab.TOOLS,
                            onSelected = { selectedTab = QuickMenuTab.TOOLS },
                            modifier = Modifier.weight(1f),
                            focusRequester = toolsTabFocusRequester,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0xFF1C2B36)),
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 8.dp, top = 6.dp),
                    ) {
                        when (selectedTab) {
                            QuickMenuTab.HUD -> {
                                PerformanceHudQuickMenuTab(
                                    isPerformanceHudEnabled = isPerformanceHudEnabled,
                                    performanceHudConfig = performanceHudConfig,
                                    fpsLimiterEnabled = fpsLimiterEnabled,
                                    fpsLimiterTarget = fpsLimiterTarget,
                                    fpsLimiterMax = fpsLimiterMax,
                                    lsfgMultiplier = if (isLsfgAvailable) lsfgMultiplier else 0,
                                    onTogglePerformanceHud = {
                                        onItemSelected(QuickMenuAction.PERFORMANCE_HUD)
                                    },
                                    onPerformanceHudConfigChanged = onPerformanceHudConfigChanged,
                                    onFpsLimiterEnabledChanged = onFpsLimiterEnabledChanged,
                                    onFpsLimiterChanged = onFpsLimiterChanged,
                                    scrollState = hudScrollState,
                                    focusRequester = hudItemFocusRequester,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            QuickMenuTab.LSFG -> {
                                LsfgQuickMenuTab(
                                    multiplier = lsfgMultiplier,
                                    flowScale = lsfgFlowScale,
                                    performanceMode = lsfgPerformanceMode,
                                    onMultiplierChanged = onLsfgMultiplierChanged,
                                    onFlowScaleChanged = onLsfgFlowScaleChanged,
                                    onPerformanceModeChanged = onLsfgPerformanceModeChanged,
                                    backend = lsfgBackend,
                                    onBackendChanged = { backend ->
                                        lsfgBackend = backend
                                        container?.let {
                                            app.gamenative.utils.LsfgQuickMenuHelper.applyBackend(it, backend)
                                        }
                                    },
                                    presentMode = lsfgPresentMode,
                                    onPresentModeChanged = { mode ->
                                        lsfgPresentMode = mode
                                        container?.let {
                                            app.gamenative.utils.LsfgQuickMenuHelper.applyPresentMode(it, mode)
                                        }
                                    },
                                    scrollState = lsfgScrollState,
                                    focusRequester = lsfgItemFocusRequester,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            QuickMenuTab.EFFECTS -> {
                                if (renderer != null) {
                                    ScreenEffectsTabContent(
                                        renderer = renderer,
                                        container = container,
                                        modifier = Modifier.fillMaxSize(),
                                        firstItemFocusRequester = effectsItemFocusRequester,
                                        scrollState = effectsScrollState,
                                    )
                                } else if (glRenderer != null) {
                                    GLScreenEffectsTabContent(
                                        renderer = glRenderer,
                                        container = container,
                                        modifier = Modifier.fillMaxSize(),
                                        firstItemFocusRequester = effectsItemFocusRequester,
                                        scrollState = effectsScrollState,
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 8.dp, vertical = 16.dp),
                                        contentAlignment = Alignment.TopStart,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.main_loading),
                                            style = Fw.Secondary,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            QuickMenuTab.TOOLS -> {
                                ToolsQuickMenuTab(
                                    processes = wineProcesses,
                                    isLoadingProcesses = isWineProcessesLoading,
                                    onEndProcess = onEndWineProcess,
                                    firstItemFocusRequester = toolsItemFocusRequester,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            QuickMenuTab.CONTROLLER -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(controllerScrollState)
                                        .focusGroup(),
                                    verticalArrangement = Arrangement.spacedBy(0.dp),
                                ) {
                                    controllerItems.forEachIndexed { index, item ->
                                        QuickMenuItemRow(
                                            item = item,
                                            onClick = { if (onItemSelected(item.id)) onDismiss() },
                                            focusRequester = if (index == 0) controllerItemFocusRequester else null,
                                        )
                                    }

                                    if (TouchSession.attached) {
                                        QuickMenuItemRow(
                                            item = QuickMenuItem(id = QuickMenuAction.OPEN_HUB, icon = Icons.Default.Settings, labelResId = R.string.fw_qm_open_hub),
                                            onClick = { TouchSession.openHub(); onDismiss() },
                                        )

                                        QuickMenuItemRow(
                                            item = QuickMenuItem(id = QuickMenuAction.RELOAD, icon = Icons.Default.Refresh, labelResId = R.string.fw_qm_reload),
                                            onClick = { TouchSession.reload(); onDismiss() },
                                        )

                                        val context = LocalContext.current
                                        QuickMenuItemRow(
                                            item = QuickMenuItem(id = QuickMenuAction.REPORT_ISSUE, icon = Icons.Default.BugReport, labelResId = R.string.fw_qm_report_issue),
                                            onClick = {
                                                onDismiss()
                                                kotlin.concurrent.thread { runCatching { DebugReport.reportIssue(context) }.onFailure { Timber.w(it, "Report issue failed") } }
                                            },
                                        )

                                        WowUiModeSection()
                                    }
                                }
                            }

                            else -> Unit
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0xFF1C2B36)),
                    )
                    Box(modifier = Modifier.padding(8.dp)) {
                        QuickMenuExitButton(
                            item = exitGameItem,
                            // Unsaved ForeverGo hub edits are saved by a UI reload first; the game keeps running behind this menu.
                            onClick = { TouchSession.saveThenStop { if (onItemSelected(QuickMenuAction.EXIT_GAME)) onDismiss() } },
                            modifier = Modifier.fillMaxWidth(),
                            focusRequester = exitFocusRequester,
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(isVisible, selectedTab) {
        onToolsVisibilityChanged(isVisible && selectedTab == QuickMenuTab.TOOLS)
    }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            repeat(3) { attempt ->
                try {
                    when (selectedTab) {
                        QuickMenuTab.HUD -> hudItemFocusRequester.requestFocus()
                        QuickMenuTab.LSFG -> lsfgItemFocusRequester.requestFocus()
                        QuickMenuTab.EFFECTS -> effectsItemFocusRequester.requestFocus()
                        QuickMenuTab.TOOLS -> toolsItemFocusRequester.requestFocus()
                        else -> controllerItemFocusRequester.requestFocus()
                    }
                    Timber.i("QuickMenu: requestFocus succeeded for tab=%d on attempt=%d", selectedTab, attempt)
                    return@LaunchedEffect
                } catch (t: Exception) {
                    Timber.w(t, "QuickMenu: requestFocus threw for tab=%d on attempt=%d", selectedTab, attempt)
                    delay(80)
                }
            }
            Timber.w("QuickMenu: requestFocus never succeeded for tab=%d after 3 attempts", selectedTab)
        }
    }
}

/** Also Settings › Controls, so both places offer the same UI mode choice. */
internal val UiModeLabels = mapOf(
    UiMode.AUTO to R.string.fw_qm_ui_mode_auto, UiMode.TOUCH to R.string.fw_qm_ui_mode_touch,
    UiMode.PAD to R.string.fw_qm_ui_mode_pad, UiMode.DESKTOP to R.string.fw_qm_ui_mode_desktop,
)

/** ForeverGo touch session: UI mode, Spellwheel and the Controller-mode overlay buttons. The session ticker picks the mode up. */
@Composable
private fun WowUiModeSection() {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(TouchSettings.uiMode(context)) }
    val values = remember { mutableStateMapOf<TouchOption, Boolean>().apply { listOf(TouchOption.WHEEL, TouchOption.PAD_KEYBOARD, TouchOption.PAD_VOICE).forEach { put(it, TouchSettings.bool(context, it)) } } }
    fun toggle(option: TouchOption) {
        val on = values[option] != true
        TouchSettings.set(context, option, on)
        values[option] = on
        if (option == TouchOption.WHEEL) TouchSession.wheel(on)
    }

    Spacer(modifier = Modifier.height(8.dp))

    QuickMenuSectionHeader(title = stringResource(R.string.fw_qm_ui_mode))

    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        UiMode.entries.forEach { choice ->
            QuickMenuChoiceChip(
                text = stringResource(UiModeLabels.getValue(choice)),
                selected = mode == choice,
                onClick = { TouchSettings.setUiMode(context, choice); mode = choice },
                modifier = Modifier.weight(1f),
            )
        }
    }

    QuickMenuToggleRow(title = stringResource(R.string.fw_touch_wheel), enabled = values[TouchOption.WHEEL] == true, onToggle = { toggle(TouchOption.WHEEL) }, accentColor = Fw.Accent)

    if (mode == UiMode.PAD || (mode == UiMode.AUTO && TouchSession.mode == SessionMode.PAD)) {
        QuickMenuToggleRow(
            title = stringResource(R.string.fw_qm_pad_keyboard),
            enabled = values[TouchOption.PAD_KEYBOARD] == true,
            onToggle = { toggle(TouchOption.PAD_KEYBOARD) },
            accentColor = Fw.Accent,
        )

        QuickMenuToggleRow(title = stringResource(R.string.fw_qm_pad_voice), enabled = values[TouchOption.PAD_VOICE] == true, onToggle = { toggle(TouchOption.PAD_VOICE) }, accentColor = Fw.Accent)
    }
}

@Composable
private fun ToolsQuickMenuTab(
    processes: List<ProcessInfo>,
    isLoadingProcesses: Boolean,
    onEndProcess: (ProcessInfo) -> Unit,
    firstItemFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .verticalScroll(scrollState)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        QuickMenuSectionHeader(
            title = if (isLoadingProcesses) {
                stringResource(R.string.main_loading)
            } else {
                stringResource(R.string.tools_wine_processes_running_hint, processes.size)
            },
        )

        if (!isLoadingProcesses && processes.isEmpty()) {
            Text(
                text = stringResource(R.string.tools_wine_processes_empty),
                style = Fw.Secondary,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        } else {
            processes.forEachIndexed { index, process ->
                QuickMenuDetailRow(
                    title = process.name + if (process.wow64Process) " *32" else "",
                    subtitle = process.formattedMemoryUsage,
                    onActivate = {
                        onEndProcess(process)
                    },
                    focusRequester = if (index == 0) firstItemFocusRequester else null,
                )
            }
        }
    }
}

@Composable
private fun PerformanceHudQuickMenuTab(
    isPerformanceHudEnabled: Boolean,
    performanceHudConfig: PerformanceHudConfig,
    fpsLimiterEnabled: Boolean,
    fpsLimiterTarget: Int,
    fpsLimiterMax: Int,
    lsfgMultiplier: Int,
    onTogglePerformanceHud: () -> Unit,
    onPerformanceHudConfigChanged: (PerformanceHudConfig) -> Unit,
    onFpsLimiterEnabledChanged: (Boolean) -> Unit,
    onFpsLimiterChanged: (Int) -> Unit,
    scrollState: ScrollState,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val accentColor = Fw.Accent

    Column(
        modifier = modifier
            .verticalScroll(scrollState)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // ── FPS Limiter (topmost) ────────────────────────────────────────
        val lsfgActive = lsfgMultiplier >= 2
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_fps_limiter),
            subtitle = if (lsfgActive) {
                stringResource(R.string.performance_hud_fps_limiter_lsfg_base)
            } else null,
            enabled = fpsLimiterEnabled,
            onToggle = { onFpsLimiterEnabledChanged(!fpsLimiterEnabled) },
            accentColor = accentColor,
            focusRequester = focusRequester,
        )

        AnimatedVisibility(
            visible = fpsLimiterEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column {
                Spacer(modifier = Modifier.height(4.dp))
                QuickMenuAdjustmentRow(
                    title = stringResource(R.string.performance_hud_fps_limiter_target),
                    valueText = stringResource(
                        R.string.performance_hud_fps_limiter_value,
                        fpsLimiterTarget,
                    ),
                    progress = fpsLimiterProgress(fpsLimiterTarget, fpsLimiterMax),
                    onDecrease = {
                        onFpsLimiterChanged(previousFpsLimiterValue(fpsLimiterTarget, fpsLimiterMax))
                    },
                    onIncrease = {
                        onFpsLimiterChanged(nextFpsLimiterValue(fpsLimiterTarget, fpsLimiterMax))
                    },
                    accentColor = accentColor,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // ── Performance HUD ──────────────────────────────────────────────
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud),
            subtitle = stringResource(R.string.performance_hud_description),
            enabled = isPerformanceHudEnabled,
            onToggle = onTogglePerformanceHud,
            accentColor = accentColor,
        )

        Spacer(modifier = Modifier.height(8.dp))

        QuickMenuSectionHeader(
            title = stringResource(R.string.performance_hud_presets),
        )

        Row(
            modifier = Modifier
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PerformanceHudPreset.values().forEach { preset ->
                QuickMenuChoiceChip(
                    text = stringResource(preset.labelResId),
                    selected = matchesPerformanceHudPreset(performanceHudConfig, preset),
                    onClick = {
                        onPerformanceHudConfigChanged(applyPerformanceHudPreset(performanceHudConfig, preset))
                        if (!isPerformanceHudEnabled) {
                            onTogglePerformanceHud()
                        }
                    },
                    modifier = Modifier.width(56.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        QuickMenuSectionHeader(
            title = stringResource(R.string.performance_hud_appearance),
        )

        Text(
            text = stringResource(R.string.performance_hud_size).uppercase(),
            style = Fw.Label,
            color = Color(0xFF938A7B),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )

        Row(
            modifier = Modifier
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                PerformanceHudSize.SMALL to R.string.performance_hud_size_small,
                PerformanceHudSize.MEDIUM to R.string.performance_hud_size_medium,
                PerformanceHudSize.LARGE to R.string.performance_hud_size_large,
            ).forEach { (size, labelResId) ->
                QuickMenuChoiceChip(
                    text = stringResource(labelResId),
                    selected = performanceHudConfig.size == size,
                    onClick = {
                        onPerformanceHudConfigChanged(performanceHudConfig.copy(size = size))
                    },
                    modifier = Modifier.width(56.dp),
                )
            }
        }

        QuickMenuAdjustmentRow(
            title = stringResource(R.string.performance_hud_background_opacity),
            valueText = stringResource(
                R.string.performance_hud_percentage_value,
                (performanceHudConfig.backgroundOpacity * 100f).roundToInt(),
            ),
            progress = normalizedProgress(performanceHudConfig.backgroundOpacity, 0f, 1f),
            onDecrease = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(
                        backgroundOpacity = (performanceHudConfig.backgroundOpacity - 0.05f).coerceIn(0f, 1f),
                    ),
                )
            },
            onIncrease = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(
                        backgroundOpacity = (performanceHudConfig.backgroundOpacity + 0.05f).coerceIn(0f, 1f),
                    ),
                )
            },
            accentColor = accentColor,
        )

        QuickMenuAdjustmentRow(
            title = stringResource(R.string.performance_hud_color_intensity),
            valueText = stringResource(
                R.string.performance_hud_percentage_value,
                (performanceHudConfig.colorIntensity * 100f).roundToInt(),
            ),
            progress = normalizedProgress(performanceHudConfig.colorIntensity, 0f, 1f),
            onDecrease = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(
                        colorIntensity = (performanceHudConfig.colorIntensity - 0.05f).coerceIn(0f, 1f),
                    ),
                )
            },
            onIncrease = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(
                        colorIntensity = (performanceHudConfig.colorIntensity + 0.05f).coerceIn(0f, 1f),
                    ),
                )
            },
            accentColor = accentColor,
        )

        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_text_outline),
            enabled = performanceHudConfig.showTextOutline,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showTextOutline = !performanceHudConfig.showTextOutline),
                )
            },
            accentColor = accentColor,
        )

        Spacer(modifier = Modifier.height(8.dp))

        QuickMenuSectionHeader(
            title = stringResource(R.string.performance_hud_metrics),
        )

        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_frame_rate),
            enabled = performanceHudConfig.showFrameRate,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showFrameRate = !performanceHudConfig.showFrameRate),
                )
            },
            accentColor = accentColor,
        )
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_frame_rate_graph),
            enabled = performanceHudConfig.showFrameRateGraph,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showFrameRateGraph = !performanceHudConfig.showFrameRateGraph),
                )
            },
            accentColor = accentColor,
        )
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_cpu_usage),
            enabled = performanceHudConfig.showCpuUsage,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showCpuUsage = !performanceHudConfig.showCpuUsage),
                )
            },
            accentColor = accentColor,
        )
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_cpu_usage_graph),
            enabled = performanceHudConfig.showCpuUsageGraph,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showCpuUsageGraph = !performanceHudConfig.showCpuUsageGraph),
                )
            },
            accentColor = accentColor,
        )
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_gpu_usage),
            enabled = performanceHudConfig.showGpuUsage,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showGpuUsage = !performanceHudConfig.showGpuUsage),
                )
            },
            accentColor = accentColor,
        )
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_gpu_usage_graph),
            enabled = performanceHudConfig.showGpuUsageGraph,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showGpuUsageGraph = !performanceHudConfig.showGpuUsageGraph),
                )
            },
            accentColor = accentColor,
        )
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_ram_usage),
            enabled = performanceHudConfig.showRamUsage,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showRamUsage = !performanceHudConfig.showRamUsage),
                )
            },
            accentColor = accentColor,
        )
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_battery_level),
            enabled = performanceHudConfig.showBatteryLevel,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showBatteryLevel = !performanceHudConfig.showBatteryLevel),
                )
            },
            accentColor = accentColor,
        )
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_power_draw),
            enabled = performanceHudConfig.showPowerDraw,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showPowerDraw = !performanceHudConfig.showPowerDraw),
                )
            },
            accentColor = accentColor,
        )
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_runtime_left),
            enabled = performanceHudConfig.showBatteryRuntime,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showBatteryRuntime = !performanceHudConfig.showBatteryRuntime),
                )
            },
            accentColor = accentColor,
        )
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_battery_temperature),
            enabled = performanceHudConfig.showBatteryTemperature,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showBatteryTemperature = !performanceHudConfig.showBatteryTemperature),
                )
            },
            accentColor = accentColor,
        )
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_clock_time),
            enabled = performanceHudConfig.showClockTime,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showClockTime = !performanceHudConfig.showClockTime),
                )
            },
            accentColor = accentColor,
        )
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_cpu_temperature),
            enabled = performanceHudConfig.showCpuTemperature,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showCpuTemperature = !performanceHudConfig.showCpuTemperature),
                )
            },
            accentColor = accentColor,
        )
        QuickMenuToggleRow(
            title = stringResource(R.string.performance_hud_gpu_temperature),
            enabled = performanceHudConfig.showGpuTemperature,
            onToggle = {
                onPerformanceHudConfigChanged(
                    performanceHudConfig.copy(showGpuTemperature = !performanceHudConfig.showGpuTemperature),
                )
            },
            accentColor = accentColor,
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun LsfgQuickMenuTab(
    multiplier: Int,
    flowScale: Float,
    performanceMode: Boolean,
    onMultiplierChanged: (Int) -> Unit,
    onFlowScaleChanged: (Float) -> Unit,
    onPerformanceModeChanged: (Boolean) -> Unit,
    backend: String,
    onBackendChanged: (String) -> Unit,
    presentMode: String,
    onPresentModeChanged: (String) -> Unit,
    scrollState: ScrollState,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val accentColor = Fw.Accent
    val isEnabled = multiplier >= 2

    Column(
        modifier = modifier
            .verticalScroll(scrollState)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // ── Multiplier (Off / 2x / 3x / 4x) ───────────────────────────────
        QuickMenuSectionHeader(
            title = stringResource(R.string.lsfg_multiplier),
        )
        Row(
            modifier = Modifier
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(0, 2, 3, 4).forEach { value ->
                QuickMenuChoiceChip(
                    text = if (value == 0) "Off" else "${value}x",
                    selected = multiplier == value || (value == 0 && multiplier < 2),
                    onClick = { onMultiplierChanged(value) },
                    modifier = Modifier.width(56.dp),
                    focusRequester = if (value == 0) focusRequester else null,
                )
            }
        }

        AnimatedVisibility(
            visible = isEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Spacer(modifier = Modifier.height(4.dp))

                // ── Flow Scale ────────────────────────────────────────────
                QuickMenuAdjustmentRow(
                    title = stringResource(R.string.lsfg_flow_scale),
                    subtitle = stringResource(R.string.lsfg_flow_scale_desc),
                    valueText = String.format(java.util.Locale.US, "%.2f", flowScale),
                    progress = (flowScale - 0.25f) / 0.75f, // 0.25..1.0 → 0..1
                    onDecrease = {
                        val next = (flowScale - 0.05f).coerceIn(0.25f, 1.0f)
                        onFlowScaleChanged(String.format(java.util.Locale.US, "%.2f", next).toFloat())
                    },
                    onIncrease = {
                        val next = (flowScale + 0.05f).coerceIn(0.25f, 1.0f)
                        onFlowScaleChanged(String.format(java.util.Locale.US, "%.2f", next).toFloat())
                    },
                    accentColor = accentColor,
                )

                Spacer(modifier = Modifier.height(4.dp))

                // ── Performance Mode ──────────────────────────────────────
                QuickMenuToggleRow(
                    title = stringResource(R.string.lsfg_performance_mode),
                    subtitle = stringResource(R.string.lsfg_performance_mode_desc),
                    enabled = performanceMode,
                    onToggle = { onPerformanceModeChanged(!performanceMode) },
                    accentColor = accentColor,
                )

                Spacer(modifier = Modifier.height(4.dp))

                // ── Present Mode (Mailbox / FIFO) ─────────────────────────
                QuickMenuSectionHeader(
                    title = stringResource(R.string.lsfg_present_mode),
                    subtitle = stringResource(R.string.lsfg_present_mode_desc),
                )
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("mailbox" to "Mailbox", "fifo" to "FIFO").forEach { (value, label) ->
                        QuickMenuChoiceChip(
                            text = label,
                            selected = presentMode == value,
                            onClick = { onPresentModeChanged(value) },
                            modifier = Modifier.width(96.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // ── Backend (Legacy layer / Native renderer) ──────────────
                QuickMenuSectionHeader(
                    title = stringResource(R.string.lsfg_backend),
                    subtitle = stringResource(R.string.lsfg_backend_desc),
                )
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "native" to stringResource(R.string.lsfg_backend_native),
                        "legacy" to stringResource(R.string.lsfg_backend_legacy),
                    ).forEach { (value, label) ->
                        QuickMenuChoiceChip(
                            text = label,
                            selected = backend == value,
                            onClick = { onBackendChanged(value) },
                            modifier = Modifier.width(120.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun QuickMenuSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = title.uppercase(),
            style = Fw.Label,
            color = Color(0xFF938A7B),
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = Fw.Secondary,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QuickMenuCloseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(6.dp)

    Box(
        modifier = modifier
            .size(40.dp)
            .menuFocusRing(isFocused, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .focusable(interactionSource = interactionSource),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = stringResource(R.string.quick_menu_back),
            tint = Color(0xFFE6DCCB),
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun QuickMenuTabButton(
    icon: ImageVector,
    labelResId: Int,
    selected: Boolean,
    onSelected: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(6.dp)
    val tint = if (selected) Fw.Bone else Color(0xFF9A8F7E)

    Column(
        modifier = modifier
            .height(44.dp)
            .menuFocusRing(isFocused, shape)
            .background(if (selected) Color(0xFF213441) else Color.Transparent, shape)
            .then(
                if (focusRequester != null) {
                    Modifier.focusRequester(focusRequester)
                } else {
                    Modifier
                }
            )
            .onFocusChanged {
                if (it.isFocused && !selected) {
                    onSelected()
                }
            }
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                onClick = onSelected,
            )
            .focusable(interactionSource = interactionSource),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(labelResId),
            style = TextStyle(
                fontFamily = Fw.Body,
                fontWeight = FontWeight(600),
                fontSize = 10.sp,
                lineHeight = 12.sp,
            ),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickMenuExitButton(
    item: QuickMenuItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(4.dp)
    val accentColor = PluviaTheme.colors.accentDanger

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .menuFocusRing(isFocused, shape)
            .background(Color(0xFF2A1A1C), shape)
            .then(
                if (focusRequester != null) {
                    Modifier.focusRequester(focusRequester)
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .focusable(interactionSource = interactionSource),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.exit_game),
                style = TextStyle(
                    fontFamily = Fw.Body,
                    fontWeight = FontWeight(600),
                    fontSize = 14.sp,
                ),
                color = accentColor,
            )
        }
    }
}

@Composable
private fun QuickMenuChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = Fw.Pill

    Box(
        modifier = modifier
            .height(32.dp)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = when {
                    isFocused -> Fw.Link
                    selected -> Fw.Accent
                    else -> Color(0xFF2E4351)
                },
                shape = shape,
            )
            .background(if (selected) Fw.Selected else Fw.Raised, shape)
            .then(
                if (focusRequester != null) {
                    Modifier.focusRequester(focusRequester)
                } else {
                    Modifier
                }
            )
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .focusable(interactionSource = interactionSource)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = Fw.Text.copy(fontSize = 12.sp, fontWeight = FontWeight(500)),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun QuickMenuAdjustmentRow(
    title: String,
    valueText: String,
    progress: Float,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    subtitle: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = QuickMenuRowShape
    var isAdjustmentLocked by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .heightIn(min = 44.dp)
            .then(
                when {
                    isAdjustmentLocked -> Modifier.border(1.dp, Fw.Accent, shape)
                    isFocused -> Modifier.border(2.dp, Fw.Link, shape)
                    else -> Modifier
                },
            )
            .background(if (isFocused) QuickMenuFocusFill else Color.Transparent, shape)
            .then(
                if (focusRequester != null) {
                    Modifier.focusRequester(focusRequester)
                } else {
                    Modifier
                }
            )
            .onFocusChanged {
                if (!it.isFocused) {
                    if (isAdjustmentLocked) {
                        Timber.i("QuickMenu: row '%s' lost focus while locked — force-unlocking", title)
                    }
                    isAdjustmentLocked = false
                }
            }
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && isFocused) {
                    when {
                        keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BUTTON_A -> {
                            isAdjustmentLocked = !isAdjustmentLocked
                            Timber.i("QuickMenu: row '%s' lock now %b", title, isAdjustmentLocked)
                            true
                        }

                        isAdjustmentLocked &&
                            keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BUTTON_B -> {
                            isAdjustmentLocked = false
                            true
                        }

                        isAdjustmentLocked && keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> {
                            onDecrease()
                            true
                        }

                        isAdjustmentLocked && keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            onIncrease()
                            true
                        }

                        else -> false
                    }
                } else {
                    false
                }
            }
            .selectable(
                selected = isFocused,
                interactionSource = interactionSource,
                indication = null,
                onClick = {},
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = Fw.Text.copy(fontWeight = FontWeight(500)),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = valueText,
                    style = Fw.Data,
                )
                if (isAdjustmentLocked) {
                    Text(
                        text = "●",
                        style = Fw.Label,
                        color = Fw.Accent,
                    )
                }
            }
        }

        if (subtitle != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = Fw.Secondary,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            QuickMenuAdjustmentButton(
                text = "-",
                onClick = onDecrease,
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = accentColor,
                    trackColor = Fw.Rule,
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDecrease,
                            ),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onIncrease,
                            ),
                    )
                }
            }

            QuickMenuAdjustmentButton(
                text = "+",
                onClick = onIncrease,
            )
        }
    }
}

@Composable
private fun QuickMenuAdjustmentButton(
    text: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(Fw.Shape)
            .background(Fw.Raised)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = Fw.Text.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun QuickMenuToggleRow(
    title: String,
    enabled: Boolean,
    selectable: Boolean = true,
    onToggle: () -> Unit,
    @Suppress("UNUSED_PARAMETER") accentColor: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    focusRequester: FocusRequester? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = QuickMenuRowShape

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .heightIn(min = 44.dp)
            .menuFocusRing(isFocused, shape)
            .background(if (isFocused) QuickMenuFocusFill else Color.Transparent, shape)
            .then(
                if (focusRequester != null) {
                    Modifier.focusRequester(focusRequester)
                } else {
                    Modifier
                }
            )
            .selectable(
                selected = isFocused,
                interactionSource = interactionSource,
                indication = null,
                onClick = { if (selectable) onToggle() },
            )
            .focusable(interactionSource = interactionSource)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .then(if (!selectable) Modifier.alpha(0.5f) else Modifier)
        ) {
            Text(
                text = title,
                style = Fw.Text.copy(fontWeight = FontWeight(500)),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = Fw.Secondary,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Box(
            modifier = if (!selectable) Modifier.alpha(0.5f) else Modifier
        ) {
            QuickMenuSwitch(enabled = enabled)
        }
    }
}

@Composable
private fun QuickMenuSwitch(
    enabled: Boolean,
) {
    val track = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(width = 40.dp, height = 24.dp)
            .background(if (enabled) Fw.Action else Fw.Control, track),
    ) {
        Box(
            modifier = Modifier
                .offset(x = if (enabled) 19.dp else 3.dp, y = 3.dp)
                .size(18.dp)
                .background(if (enabled) Fw.OnAction else Color(0xFFE6DCCB), CircleShape),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickMenuDetailRow(
    title: String,
    subtitle: String,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = QuickMenuRowShape

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .menuFocusRing(isFocused, shape)
                .background(if (isFocused) QuickMenuFocusFill else Color.Transparent, shape)
                .then(
                    if (focusRequester != null) {
                        Modifier.focusRequester(focusRequester)
                    } else {
                        Modifier
                    }
                )
                .focusable(interactionSource = interactionSource)
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && isFocused) {
                        when (keyEvent.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_BUTTON_A,
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER -> {
                                onActivate()
                                true
                            }

                            else -> false
                        }
                    } else {
                        false
                    }
                }
                .selectable(
                    selected = isFocused,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onActivate,
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(
                text = title,
                style = Fw.Text.copy(fontWeight = FontWeight(500)),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(iterations = Int.MAX_VALUE),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = Fw.Data,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        QuickMenuEndProcessButton(onClick = onActivate)
    }
}

@Composable
private fun QuickMenuEndProcessButton(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(4.dp)
    val accentColor = PluviaTheme.colors.accentDanger

    Box(
        modifier = Modifier
            .height(32.dp)
            .menuFocusRing(isFocused, shape)
            .background(Color.Transparent, shape)
            .border(1.dp, Color(0xFF5A2A2C), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .focusable(interactionSource = interactionSource)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.fw_qm_end),
            style = TextStyle(
                fontFamily = Fw.Body,
                fontWeight = FontWeight(600),
                fontSize = 12.sp,
            ),
            color = accentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun QuickMenuItemRow(
    item: QuickMenuItem,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val fallbackFocusRequester = remember { FocusRequester() }
    val rowFocusRequester = focusRequester ?: fallbackFocusRequester
    val isEnabled = item.enabled
    val disabledAlpha = 0.4f
    val shape = QuickMenuRowShape

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .menuFocusRing(isFocused && isEnabled, shape)
                .background(if (isFocused && isEnabled) QuickMenuFocusFill else Color.Transparent, shape)
                .focusRequester(rowFocusRequester)
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.nativeKeyEvent.action != KeyEvent.ACTION_DOWN || !isFocused) {
                        return@onPreviewKeyEvent false
                    }
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_BUTTON_A,
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        -> {
                            onClick()
                            true
                        }
                        else -> false
                    }
                }
                .selectable(
                    selected = isFocused,
                    enabled = isEnabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .focusable(enabled = isEnabled, interactionSource = interactionSource)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (isEnabled) 1f else disabledAlpha,
                ),
                modifier = Modifier.size(20.dp),
            )

            Text(
                text = stringResource(item.labelResId),
                style = Fw.Text.copy(fontWeight = FontWeight(500)),
                color = MaterialTheme.colorScheme.onSurface.copy(
                    alpha = if (isEnabled) 1f else disabledAlpha,
                ),
                modifier = Modifier.weight(1f),
            )

        }
    }
}

private val QuickMenuRowShape = RoundedCornerShape(6.dp)
private val QuickMenuFocusFill = Color(0xFF1F3240)

private fun Modifier.menuFocusRing(focused: Boolean, shape: Shape): Modifier = if (!focused) {
    this
} else {
    drawWithContent {
        drawContent()
        val stroke = 2.dp.toPx()
        if (size.width <= stroke || size.height <= stroke) return@drawWithContent
        val inset = stroke / 2f
        translate(inset, inset) {
            drawOutline(
                shape.createOutline(Size(size.width - stroke, size.height - stroke), layoutDirection, this),
                Fw.Link,
                style = Stroke(stroke),
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun Preview_QuickMenu() {
    PluviaTheme {
        Box(modifier = Modifier.fillMaxSize()) {
            QuickMenu(
                isVisible = true,
                onDismiss = {},
                onItemSelected = { false },
            )
        }
    }
}
