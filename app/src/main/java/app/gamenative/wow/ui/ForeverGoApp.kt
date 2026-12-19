package app.gamenative.wow.ui

import androidx.compose.ui.res.stringResource
import app.gamenative.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import android.content.Context
import app.gamenative.PluviaApp
import app.gamenative.events.AndroidEvent
import app.gamenative.ui.screen.wow.BattleNetCredentialDialog
import app.gamenative.wow.ui.addons.AddonsRoute
import app.gamenative.wow.ui.addons.addonsControllerFor
import app.gamenative.wow.ui.components.FwDialog
import app.gamenative.wow.ui.components.FwProgress
import app.gamenative.wow.ui.components.FwRail
import app.gamenative.wow.ui.components.FwRailItem
import app.gamenative.wow.ui.components.FwSwitch
import app.gamenative.wow.ui.components.Links
import androidx.compose.material3.Text
import app.gamenative.wow.ui.theme.Fw
import app.gamenative.wow.ui.theme.ForeverGoTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object Routes {
    const val HOME = "home"
    const val ADDONS = "addons"
    const val GAME = "game"
    const val ACCOUNT = "account"
    const val SETTINGS = "settings"
    const val GUIDES = "guides"
    const val FIRST_RUN = "firstrun"
    const val INSTALL = "install"
    const val CONTROLLER_TEST = "controllertest"
    const val OVERNIGHT = "overnight"
}

/** The app's own screens. Hosted by upstream's NavHost in place of `WoWForeverScreen`. */
@Composable
fun ForeverGoApp(
    onPreparation: (String?, Float) -> Unit,
    onLaunch: (appId: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = remember { LauncherController(context, scope, onPreparation, onLaunch) }
    val nav = rememberNavController()
    var showLoginDialog by remember { mutableStateOf(false) }
    val addonsNow = remember(launcher.gamePath, launcher.files.product) { addonsControllerFor(launcher.gamePath, launcher.files.product, scope, context) }
    LaunchedEffect(addonsNow) { addonsNow?.refreshInstalled() }
    // The nav graph is built once, so destinations read this state instead of capturing a stale value.
    val addonsState = rememberUpdatedState(addonsNow)

    // Decided once: recomputing it would rebuild the graph and drop first-run mid-way when an install appears.
    val startRoute = remember { if (launcher.registry.active() == null && launcher.filesMissing) Routes.FIRST_RUN else Routes.HOME }
    var appUpdateDismissed by remember { mutableStateOf(false) }
    // The download dialog hides on request; the download carries on and the Settings tile shows it.
    var appUpdateHidden by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Addon manager mode is gone: a device that had it on starts as the launcher. Only its prefs go, never that install's files.
        context.getSharedPreferences("wow_settings", Context.MODE_PRIVATE).edit().remove("addon_mode").remove("addon_mode_folder").remove("addon_mode_version").apply()
        launcher.start()
    }
    LifecycleResumeEffect(launcher.gamePath) {
        launcher.onResume()
        onPauseOrDispose { launcher.onPause() }
    }
    DisposableEffect(Unit) {
        val reset: (Any) -> Unit = { launcher.onGameEnded() }
        PluviaApp.events.on<AndroidEvent.ForceCloseApp, Unit>(reset)
        PluviaApp.events.on<AndroidEvent.GuestProgramTerminated, Unit>(reset)
        onDispose {
            PluviaApp.events.off<AndroidEvent.ForceCloseApp, Unit>(reset)
            PluviaApp.events.off<AndroidEvent.GuestProgramTerminated, Unit>(reset)
        }
    }

    ForeverGoTheme {
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route
        val railRoutes = setOf(Routes.HOME, Routes.ADDONS, Routes.GAME, Routes.ACCOUNT, Routes.SETTINGS)
        val showRail = route != null && route in railRoutes
        val insets = WindowInsets.displayCutout.union(WindowInsets.systemBars)
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        // The rail sits on the edge away from the camera cutout.
        val onRight = railOnRight(WindowInsets.displayCutout.getLeft(density, direction), WindowInsets.displayCutout.getRight(density, direction))
        val railSide = if (onRight) WindowInsetsSides.Right else WindowInsetsSides.Left
        val contentSide = if (onRight) WindowInsetsSides.Left else WindowInsetsSides.Right
        // Rail background bleeds under its outer-edge inset; its items and all content stay clear of it.
        // The game itself isn't in this NavHost and still uses the whole screen.
        val contentInsets = insets.only(contentSide)
        val bleed = with(density) { Pair(contentInsets.getLeft(density, direction).toDp(), contentInsets.getRight(density, direction).toDp()) }
        Row(Modifier.fillMaxSize().background(Fw.Ground)) {
            val rail = @Composable {
                if (onRight) Box(Modifier.fillMaxHeight().width(1.dp).background(Color(0xFF1C2B36)))
                val addonBadge = addonsState.value?.updates?.takeIf { it > 0 }?.toString()
                Box(
                    Modifier
                        .fillMaxHeight()
                        .background(Fw.Rail)
                        .windowInsetsPadding(insets.only(railSide + WindowInsetsSides.Vertical)),
                ) {
                    FwRail(
                        items = listOf(
                            FwRailItem(Routes.HOME, stringResource(R.string.fw_home), Icons.Filled.Home),
                            FwRailItem(Routes.ADDONS, stringResource(R.string.fw_addons), Icons.Filled.Extension, badge = addonBadge),
                            FwRailItem(Routes.GAME, stringResource(R.string.fw_files), Icons.Filled.Folder),
                            FwRailItem(Routes.ACCOUNT, stringResource(R.string.fw_account), Icons.Filled.Person),
                            FwRailItem(
                                Routes.SETTINGS,
                                stringResource(R.string.fw_settings),
                                Icons.Filled.Settings,
                                dot = launcher.appUpdate != null,
                            ),
                            FwRailItem(Routes.GUIDES, stringResource(R.string.fw_help), Icons.AutoMirrored.Filled.Help),
                        ),
                        selected = route,
                        onSelect = { r ->
                            // Guides is a link to the website, not a launcher page, so the selected route stays.
                            if (r == Routes.GUIDES) {
                                Links.open(context, Links.GUIDES)
                                return@FwRail
                            }
                            if (r != route) {
                                if (r == Routes.HOME) nav.popBackStack(Routes.HOME, inclusive = false)
                                else nav.navigate(r) {
                                    popUpTo(Routes.HOME) { saveState = false }
                                    launchSingleTop = true
                                }
                            }
                        },
                    )
                }
                if (!onRight) Box(Modifier.fillMaxHeight().width(1.dp).background(Color(0xFF1C2B36)))
            }
            if (showRail && !onRight) rail()
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .windowInsetsPadding(if (showRail) insets.only(WindowInsetsSides.Vertical) else insets),
            ) {
            CompositionLocalProvider(LocalHeroBleed provides if (showRail) bleed else Pair(0.dp, 0.dp)) {
            NavHost(nav, startDestination = startRoute) {
                composable(Routes.HOME) {
                    HomeScreen(
                        launcher = launcher,
                        addonUpdates = addonsState.value?.updates,
                        addonCount = addonsState.value?.installed?.size,
                        onOpenAddons = { nav.navigate(Routes.ADDONS) },
                        onOpenGame = { nav.navigate(Routes.GAME) },
                        onOpenAccount = { nav.navigate(Routes.ACCOUNT) },
                        onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                        onOpenOvernight = { nav.navigate(Routes.OVERNIGHT) },
                    )
                }
                composable(Routes.GAME) {
                    CutoutInset {
                        GameFilesScreen(
                            launcher,
                            onBack = { nav.popBackStack() },
                            onInstall = { nav.navigate(Routes.INSTALL) },
                            onOpenOvernight = { nav.navigate(Routes.OVERNIGHT) },
                        )
                    }
                }
                composable(Routes.OVERNIGHT) { OvernightScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.ACCOUNT) {
                    CutoutInset { AccountScreen(launcher, onBack = { nav.popBackStack() }, onEditLogin = { showLoginDialog = true }) }
                }
                composable(Routes.SETTINGS) {
                    CutoutInset {
                        SettingsScreen(
                            launcher,
                            onBack = { nav.popBackStack() },
                            onOpenControllerTest = { nav.navigate(Routes.CONTROLLER_TEST) },
                            onShowTour = {
                                TouchTourState.setDone(context, false)
                                nav.popBackStack(Routes.HOME, inclusive = false)
                            },
                        )
                    }
                }
                composable(Routes.CONTROLLER_TEST) { ControllerTestScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.ADDONS) { CutoutInset { AddonsRoute(launcher, addonsState.value, onBack = { nav.popBackStack() }) } }
                composable(Routes.INSTALL) {
                    val back = { nav.popBackStack(); Unit }
                    FwPage(stringResource(R.string.fw_install_or_repair), back) {
                        val repair = launcher.files.product?.takeIf { !launcher.filesMissing }?.let {
                            app.gamenative.wow.product.GameInstall(launcher.gamePath, it, launcher.versionStatus?.localVersion.orEmpty())
                        }
                        InstallStep(launcher, onDone = back, onBack = back, repair = repair)
                    }
                }
                composable(Routes.FIRST_RUN) {
                    FirstRunScreen(
                        launcher = launcher,
                        onEditLogin = { showLoginDialog = true },
                        onDone = { nav.navigate(Routes.HOME) { popUpTo(Routes.FIRST_RUN) { inclusive = true } } },
                        onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    )
                }
            }
            }
            }
            if (showRail && onRight) rail()
        }

        if (showLoginDialog) {
            BattleNetCredentialDialog(
                onDismiss = { showLoginDialog = false },
                onConfirm = {
                    showLoginDialog = false
                    launcher.onLoginSaved(it)
                },
            )
        }
        if (launcher.needsStoragePermission) {
            FwDialog(
                title = stringResource(R.string.fw_allow_file_access),
                message = stringResource(R.string.fw_storage_permission_message),
                confirm = stringResource(R.string.fw_open_settings),
                onConfirm = launcher::openStorageSettings,
                onDismiss = { launcher.needsStoragePermission = false },
            )
        }
        launcher.appUpdate?.takeIf { !appUpdateDismissed && !launcher.isDownloadingAppUpdate }?.let { update ->
            FwDialog(
                title = stringResource(R.string.fw_app_update_1_s, update.version),
                message = stringResource(R.string.fw_new_version_available),
                confirm = stringResource(R.string.fw_update_now),
                onConfirm = {
                    appUpdateDismissed = true
                    appUpdateHidden = false
                    launcher.performAppUpdate()
                },
                onDismiss = { appUpdateDismissed = true },
                dismiss = stringResource(R.string.fw_later),
            )
        }
        if (launcher.isDownloadingAppUpdate && !appUpdateHidden) {
            val update = launcher.appUpdate
            FwDialog(
                title = stringResource(R.string.fw_app_update_downloading_title, update?.version.orEmpty()),
                message = stringResource(R.string.fw_app_update_downloading_message),
                confirm = stringResource(R.string.fw_hide),
                onConfirm = { appUpdateHidden = true },
                onDismiss = { appUpdateHidden = true },
                dismiss = null,
            ) {
                FwProgress(launcher.appUpdateProgress)
                val size = update?.sizeBytes?.takeIf { it > 0 }
                Text(
                    if (size != null) {
                        stringResource(R.string.fw_app_update_megabytes, (launcher.appUpdateProgress * size / 1_048_576).toInt(), (size / 1_048_576).toInt())
                    } else {
                        stringResource(R.string.fw_app_update_progress, (launcher.appUpdateProgress * 100).toInt())
                    },
                    style = Fw.Data,
                )
            }
        }
        launcher.appUpdateError?.let { error ->
            FwDialog(
                title = stringResource(R.string.fw_app_update_download_failed),
                message = error,
                confirm = stringResource(R.string.fw_retry),
                onConfirm = {
                    appUpdateHidden = false
                    launcher.performAppUpdate()
                },
                onDismiss = { launcher.appUpdateError = null },
                dismiss = stringResource(R.string.fw_close),
            )
        }
        // A beta install once WoW Forever is out: asked on every app start until it's switched.
        val updatePromptShowing = launcher.appUpdate != null && !appUpdateDismissed && !launcher.isDownloadingAppUpdate
        if (launcher.canConvertToLaunch && !launcher.switchPromptDismissed && !launcher.isConverting && !updatePromptShowing) {
            FwDialog(
                title = stringResource(R.string.fw_wow_forever_is_out),
                message = stringResource(R.string.fw_this_install_is_still_on_the_beta),
                confirm = stringResource(R.string.fw_switch_now),
                onConfirm = {
                    launcher.switchPromptDismissed = true
                    nav.navigate(Routes.GAME) { launchSingleTop = true }
                    launcher.convertToLaunch()
                },
                onDismiss = { launcher.switchPromptDismissed = true },
                dismiss = stringResource(R.string.fw_later),
            )
        }
        launcher.graphicsRecovery?.let { GraphicsRecoveryDialog(it, launcher::recoverGraphics) }
        launcher.restartWarningDays?.let { days ->
            FwDialog(
                title = stringResource(R.string.fw_restart_your_device_first),
                message = stringResource(R.string.fw_restart_device_message, days),
                confirm = stringResource(R.string.fw_play_anyway),
                onConfirm = {
                    launcher.restartWarningDays = null
                    launcher.launchGame(confirmedUnsupported = true, confirmedLowRam = true, confirmedRestart = true)
                },
                onDismiss = { launcher.restartWarningDays = null },
                dismiss = stringResource(R.string.fw_not_now),
            )
        }
        launcher.lowRamWarningGb?.let { ramGb ->
            var dontShowAgain by remember(ramGb) { mutableStateOf(false) }
            FwDialog(
                title = stringResource(R.string.fw_low_ram_warning_title),
                message = stringResource(R.string.fw_low_ram_warning_message, ramGb),
                confirm = stringResource(R.string.fw_try_anyway),
                onConfirm = {
                    if (dontShowAgain) launcher.dismissLowRamWarning()
                    launcher.lowRamWarningGb = null
                    launcher.launchGame(confirmedUnsupported = true, confirmedLowRam = true)
                },
                onDismiss = { launcher.lowRamWarningGb = null },
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { dontShowAgain = !dontShowAgain }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.fw_dont_show_again), style = Fw.Text, modifier = Modifier.weight(1f))
                    FwSwitch(checked = dontShowAgain, onCheckedChange = { dontShowAgain = it })
                }
            }
        }
        if (launcher.unsupportedDeviceWarning) {
            FwDialog(
                title = stringResource(R.string.fw_gpu_warning_title),
                message = stringResource(R.string.fw_gpu_unverified, launcher.gpu.edition),
                confirm = stringResource(R.string.fw_try_anyway),
                onConfirm = {
                    launcher.unsupportedDeviceWarning = false
                    launcher.launchGame(confirmedUnsupported = true)
                },
                onDismiss = { launcher.unsupportedDeviceWarning = false },
            )
        }
        if (launcher.needsInstallPermission) {
            FwDialog(
                title = stringResource(R.string.fw_allow_app_installs),
                message = stringResource(R.string.fw_install_permission_message),
                confirm = stringResource(R.string.fw_open_settings),
                onConfirm = launcher::openInstallPermissionSettings,
                onDismiss = { launcher.needsInstallPermission = false },
            )
        }
    }
}

/** The rail goes opposite the camera cutout; no cutout or equal insets keep it on the left. */
internal fun railOnRight(cutoutLeftPx: Int, cutoutRightPx: Int) = cutoutLeftPx > cutoutRightPx

/**
 * Content's cutout padding as (left, right). Each rail page applies it itself, so Home's art fills the cutout side inside the
 * page's own bounds: NavHost's fade draws a page through an alpha layer clipped to those bounds, which cut off anything
 * drawn outside them until the fade ended.
 */
internal val LocalHeroBleed = compositionLocalOf { Pair(0.dp, 0.dp) }

@Composable
private fun CutoutInset(content: @Composable () -> Unit) {
    val (left, right) = LocalHeroBleed.current
    Box(Modifier.absolutePadding(left = left, right = right)) { content() }
}
