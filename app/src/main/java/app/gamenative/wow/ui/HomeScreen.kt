package app.gamenative.wow.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.FirstBaseline
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.width
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight

import app.gamenative.R
import androidx.compose.ui.platform.LocalContext
import app.gamenative.ui.screen.wow.auth.BattleNetBrowserLogin
import app.gamenative.BuildConfig
import app.gamenative.ui.util.rememberControllerConnected
import app.gamenative.wow.ui.theme.Fw
import app.gamenative.wow.ui.components.FwTone
import app.gamenative.wow.ui.components.FwBadge
import app.gamenative.wow.ui.components.fwFocus
import app.gamenative.wow.ui.components.ArtImage
import app.gamenative.wow.ui.components.FwButton
import app.gamenative.wow.ui.components.ForeverArt
import app.gamenative.wow.ui.components.FwProgress
import app.gamenative.wow.ui.components.FwButtonKind
import app.gamenative.wow.ui.components.FwStatusPill
import app.gamenative.GameSessionService
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

@Composable
fun HomeScreen(
    launcher: LauncherController,
    addonUpdates: Int?,
    addonCount: Int?,
    onOpenAddons: () -> Unit,
    onOpenGame: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenOvernight: () -> Unit = {},
) {
    val playFocus = remember { FocusRequester() }
    val gearFocus = remember { FocusRequester() }
    val addonsFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { playFocus.requestFocus() } }

    Box(Modifier.fillMaxSize()) {
        val (bleedLeft, bleedRight) = LocalHeroBleed.current
        Box(Modifier.fillMaxSize().background(Fw.Stone))
        ArtImage(ForeverArt.KEY_ART, Modifier.fillMaxSize())
        // The header's scrim lives here, full-bleed like the art; inside the padded content it stopped at the cutout inset.
        var headerHeight by remember { mutableIntStateOf(0) }
        Box(
            Modifier
                .fillMaxWidth()
                .height(with(LocalDensity.current) { headerHeight.toDp() })
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent))),
        )
        BoxWithConstraints(Modifier.fillMaxSize().absolutePadding(left = bleedLeft, right = bleedRight)) {
            val narrow = maxWidth < 720.dp
            val version = launcher.versionStatus
            val showStatus = launcher.busy || launcher.filesMissing || version?.isOutdated == true || !launcher.hasSavedLogin
            val tileCount = 3 + if (launcher.canConvertToLaunch) 1 else 0
            val tilesBottom = 64.dp + 62.dp * tileCount + 8.dp * (tileCount - 1)
            val controls = 20.dp + 36.dp + 10.dp + 52.dp + if (narrow && showStatus) 80.dp else 0.dp
            val needed = if (narrow) tilesBottom + 12.dp + controls else maxOf(tilesBottom, controls)
            val viewport = maxHeight
            Box(
                Modifier
                    .fillMaxSize()
                    .focusGroup()
                    .focusRestorer(playFocus)
                    .verticalScroll(rememberScrollState()),
            ) {
                Box(Modifier.fillMaxWidth().height(maxOf(viewport, needed))) {
                    HomeHeader(launcher, Modifier.onSizeChanged { headerHeight = it.height })
                    StatusTiles(
                        launcher = launcher,
                        addonUpdates = addonUpdates,
                        addonCount = addonCount,
                        tileWidth = if (narrow) 200.dp else 232.dp,
                        addonsFocus = addonsFocus,
                        onOpenAddons = onOpenAddons,
                        onOpenGame = onOpenGame,
                        onOpenAccount = onOpenAccount,
                        onOpenSettings = onOpenSettings,
                    )
                    BottomCluster(
                        launcher = launcher,
                        narrow = narrow,
                        playFocus = playFocus,
                        gearFocus = gearFocus,
                        addonsFocus = addonsFocus,
                        onOpenGame = onOpenGame,
                        onOpenOvernight = onOpenOvernight,
                    )
                    CornerHint()
                }
            }
        }
    }
}

private val HeroTextShadow = Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, 3f), 10f)

/**
 * Cuts a one-line Text's box down to its capitals plus [pad]. Manrope's caps are 0.72 em, under an ascent of 1.07 em and over a
 * descent of 0.3 em, and Compose ignores a single line's lineHeight below that. The glyphs still draw in full: nothing clips.
 */
private fun Modifier.capBox(fontSize: TextUnit, pad: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val baseline = placeable[FirstBaseline]
    val top = (baseline - (fontSize.toPx() * 0.72f).roundToInt() - pad.roundToPx()).coerceAtLeast(0)
    layout(placeable.width, baseline + pad.roundToPx() - top) { placeable.place(0, -top) }
}

@Composable
private fun HomeHeader(launcher: LauncherController, modifier: Modifier = Modifier) {
    val version = launcher.versionStatus
    val (text, tone) = when {
        launcher.filesMissing -> stringResource(R.string.fw_game_not_installed) to FwTone.Neutral
        launcher.canConvertToLaunch -> stringResource(R.string.fw_wow_forever_is_out_switch_in_game) to FwTone.Warn
        launcher.isCheckingVersion || !launcher.versionChecked -> stringResource(R.string.fw_checking_for_game_updates) to FwTone.Neutral
        version == null -> stringResource(R.string.fw_game_version_unknown_offline) to FwTone.Neutral
        version.isOutdated -> stringResource(R.string.fw_game_update_1_s_available, version.remoteVersion) to FwTone.Warn
        else -> stringResource(R.string.fw_game_up_to_date) to FwTone.Ok
    }
    Row(
        modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Image(painterResource(R.drawable.fg_emblem), contentDescription = stringResource(R.string.app_name), modifier = Modifier.size(72.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.fw_home_franchise).uppercase(),
                    style = Fw.Label.copy(color = Fw.Bone, shadow = HeroTextShadow),
                    maxLines = 1,
                    modifier = Modifier.capBox(Fw.Label.fontSize, 0.5.dp),
                )
                Text(stringResource(R.string.fw_home_title), style = Fw.Hero.copy(shadow = HeroTextShadow), maxLines = 1, modifier = Modifier.capBox(Fw.Hero.fontSize, 0.5.dp))
                launcher.errorMessage?.let { Text(it, style = Fw.Secondary.copy(color = Fw.Warn), modifier = Modifier.padding(top = 8.dp)) }
            }
        }
        FwStatusPill(text, tone, Modifier.widthIn(max = 260.dp))
    }
}

@Composable
private fun BoxScope.StatusTiles(
    launcher: LauncherController,
    addonUpdates: Int?,
    addonCount: Int?,
    tileWidth: Dp,
    addonsFocus: FocusRequester,
    onOpenAddons: () -> Unit,
    onOpenGame: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val update = launcher.appUpdate
    Column(
        Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 20.dp).width(tileWidth),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatusTile(
            title = stringResource(R.string.fw_addons),
            detail = when {
                addonCount == null -> stringResource(R.string.fw_browse_and_install_addons)
                addonUpdates != null && addonUpdates > 0 -> stringResource(R.string.fw_1_s_installed_2_s_updates, addonCount, addonUpdates)
                else -> stringResource(R.string.fw_1_s_installed, addonCount)
            },
            badge = addonUpdates?.takeIf { it > 0 }?.toString(),
            onClick = onOpenAddons,
            modifier = Modifier.focusRequester(addonsFocus),
        )
        StatusTile(
            title = stringResource(R.string.fw_battle_net_login),
            detail = stringResource(loginTileRes(BattleNetBrowserLogin.enabled(LocalContext.current), launcher.hasSavedLogin)),
            onClick = onOpenAccount,
        )
        StatusTile(
            title = if (update != null) stringResource(R.string.fw_app_update) else stringResource(R.string.fw_app),
            detail = when {
                launcher.isDownloadingAppUpdate -> stringResource(
                    R.string.fw_app_update_progress,
                    (launcher.appUpdateProgress * 100).toInt(),
                )
                update != null -> stringResource(R.string.fw_app_1_s_available, update.version)
                else -> stringResource(R.string.fw_app_v_1_s, BuildConfig.VERSION_NAME)
            },
            detailColor = if (launcher.isDownloadingAppUpdate || update != null) Fw.Link else Fw.Ash,
            onClick = onOpenSettings,
            below = if (launcher.isDownloadingAppUpdate) {
                { FwProgress(launcher.appUpdateProgress, Modifier.padding(top = 6.dp)) }
            } else {
                null
            },
        )
        if (launcher.canConvertToLaunch) {
            StatusTile(
                title = stringResource(R.string.fw_game_files),
                detail = stringResource(R.string.fw_launch_version_available),
                detailColor = Fw.Link,
                onClick = onOpenGame,
            )
        }
    }
}

/** The Battle.net browser login wins at launch over a saved email login. */
internal fun loginTileRes(browserLogin: Boolean, hasSavedLogin: Boolean) = when {
    browserLogin -> R.string.fw_browser_sign_in_on_play
    hasSavedLogin -> R.string.fw_login_saved_on_this_device
    else -> R.string.fw_no_login_saved
}

@Composable
private fun StatusTile(
    title: String,
    detail: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detailColor: Color = Fw.Ash,
    badge: String? = null,
    below: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .fwFocus(interaction, Fw.CardShape, lift = false)
            .border(1.dp, Fw.Rule, Fw.CardShape)
            .background(Fw.Ground.copy(alpha = 0.82f), Fw.CardShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = Fw.Heading.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = Fw.Data.copy(color = detailColor), maxLines = 2, overflow = TextOverflow.Ellipsis)
            below?.invoke()
        }
        if (badge != null) FwBadge(badge)
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Fw.Muted,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun BoxScope.BottomCluster(
    launcher: LauncherController,
    narrow: Boolean,
    playFocus: FocusRequester,
    gearFocus: FocusRequester,
    addonsFocus: FocusRequester,
    onOpenGame: () -> Unit,
    onOpenOvernight: () -> Unit,
) {
    Column(
        Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 24.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        VersionLabel(launcher)
        if (narrow) {
            PlayRow(launcher, playFocus, gearFocus, addonsFocus, onOpenGame, onOpenOvernight)
            PlayStatus(launcher)
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayRow(launcher, playFocus, gearFocus, addonsFocus, onOpenGame, onOpenOvernight)
                PlayStatus(launcher, Modifier.weight(1f, fill = false))
            }
        }
    }
}

@Composable
private fun VersionLabel(launcher: LauncherController) {
    val label = listOfNotNull(
        launcher.files.product?.displayName ?: launcher.version.displayName,
        launcher.versionStatus?.localVersion,
    ).joinToString(" · ")
    Row(
        Modifier
            .height(36.dp)
            .widthIn(max = 420.dp)
            .border(1.dp, Color(0xFF2E4351), Fw.Shape)
            .background(Fw.Ground.copy(alpha = 0.82f), Fw.Shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = Fw.Text.copy(fontSize = 13.sp, fontWeight = FontWeight(500)), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PlayRow(
    launcher: LauncherController,
    playFocus: FocusRequester,
    gearFocus: FocusRequester,
    addonsFocus: FocusRequester,
    onOpenGame: () -> Unit,
    onOpenOvernight: () -> Unit,
) {
    val version = launcher.versionStatus
    val context = LocalContext.current
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { launcher.launchGame() }
    val play = { if (GameSessionService.claimNotificationPrompt(context)) notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS) else launcher.launchGame() }
    val (label, enabled, onClick) = when {
        launcher.busy -> Triple(stringResource(R.string.fw_working), false, {})
        launcher.filesMissing -> Triple(stringResource(R.string.fw_install), true, onOpenGame)
        version?.isOutdated == true -> Triple(stringResource(R.string.fw_update), true, { launcher.performUpdate() })
        else -> Triple(stringResource(R.string.fw_play), launcher.canPlay, play)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        PlayButton(
            label,
            enabled,
            onClick,
            Modifier
                .focusRequester(playFocus)
                .focusProperties { right = if (launcher.filesMissing) addonsFocus else gearFocus },
        )
        if (!launcher.filesMissing) {
            GearButton(gearFocus, playFocus, onOpenGame, onOpenOvernight)
        }
        if (version?.isOutdated == true && !launcher.busy && !launcher.filesMissing) {
            FwButton(
                stringResource(R.string.fw_launch_anyway),
                launcher::launchGame,
                modifier = Modifier.height(52.dp),
                kind = FwButtonKind.Ghost,
            )
        }
    }
}

@Composable
private fun PlayButton(label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val activate = if (enabled) {
        Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
    } else {
        Modifier.focusable(interactionSource = interaction)
    }
    Box(
        modifier
            .height(52.dp)
            .widthIn(min = 184.dp)
            .fwFocus(interaction, Fw.Shape, lift = false)
            .background(if (enabled) Fw.Action else Fw.Raised, Fw.Shape)
            .then(activate)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = Fw.Heading.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight(700),
                color = if (enabled) Fw.OnAction else Fw.Disabled,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun GearButton(
    gearFocus: FocusRequester,
    playFocus: FocusRequester,
    onOpenGame: () -> Unit,
    onOpenOvernight: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    Box {
        Box(
            Modifier
                .size(52.dp)
                .focusRequester(gearFocus)
                .focusProperties { left = playFocus }
                .fwFocus(interaction, Fw.Shape, lift = false)
                .background(Color(0xFF243744), Fw.Shape)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button) { open = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Settings,
                contentDescription = stringResource(R.string.fw_game_options),
                tint = Color(0xFFE6DCCB),
                modifier = Modifier.size(20.dp),
            )
        }
        HomeMenu(open, { open = false }) {
            GearItem(stringResource(R.string.fw_install_or_repair), Icons.Filled.Refresh) {
                open = false
                onOpenGame()
            }
            GearItem(stringResource(R.string.fw_find_an_existing_copy), Icons.Filled.Search) {
                open = false
                onOpenGame()
            }
            GearItem(stringResource(R.string.fw_download_all_game_data), Icons.Filled.Download) {
                open = false
                onOpenGame()
            }
            GearItem(stringResource(R.string.fw_overnight_mode), Icons.Filled.DarkMode) {
                open = false
                onOpenOvernight()
            }
            GearItem(stringResource(R.string.fw_game_files), Icons.Filled.Folder) {
                open = false
                onOpenGame()
            }
            HorizontalDivider(color = Fw.Rule)
            GearItem(stringResource(R.string.fw_clear_game_data), Icons.Filled.Delete, danger = true) {
                open = false
                onOpenGame()
            }
        }
    }
}

@Composable
private fun PlayStatus(launcher: LauncherController, modifier: Modifier = Modifier) {
    val version = launcher.versionStatus
    if (!launcher.busy && !launcher.filesMissing && version?.isOutdated != true) return
    Column(
        modifier
            .widthIn(max = 360.dp)
            .background(Fw.Ground.copy(alpha = 0.82f), Fw.Shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when {
            launcher.busy -> {
                Text(if (launcher.isUpdating) launcher.updateStatusText else launcher.statusText, style = Fw.Text)
                // LauncherController stores the status line, not a 0..1 fraction.
                FwProgress(null)
            }
            launcher.filesMissing -> Text(stringResource(R.string.fw_download_the_game_or_find_the_copy), style = Fw.Secondary)
            version?.isOutdated == true -> Text(
                stringResource(if (rememberControllerConnected()) R.string.fw_live_servers_need_1_s_press_a else R.string.fw_live_servers_need_1_s_tap_to_update, version.remoteVersion),
                style = Fw.Secondary.copy(color = Fw.Warn),
            )
        }
    }
}

@Composable
private fun BoxScope.CornerHint() {
    if (!rememberControllerConnected()) return
    Text(
        stringResource(R.string.fw_a_select_b_back),
        style = Fw.Data,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 20.dp, bottom = 16.dp)
            .background(Fw.Ground.copy(alpha = 0.82f), Fw.Shape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun HomeMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = Fw.CardShape,
        containerColor = Fw.Dialog,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, Fw.DialogLine),
        content = content,
    )
}

@Composable
private fun GearItem(label: String, icon: ImageVector, danger: Boolean = false, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val color = if (danger) Fw.Danger else Fw.Bone
    DropdownMenuItem(
        text = { Text(label, style = Fw.Text.copy(color = color), maxLines = 1) },
        onClick = onClick,
        modifier = Modifier.heightIn(min = 44.dp).fwFocus(interaction, Fw.Shape, lift = false),
        leadingIcon = { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp)) },
        colors = menuColors(color),
        interactionSource = interaction,
    )
}

@Composable
private fun menuColors(color: Color) = MenuDefaults.itemColors(
    textColor = color,
    leadingIconColor = color,
    trailingIconColor = Fw.Ash,
    disabledTextColor = Fw.Disabled,
    disabledLeadingIconColor = Fw.Disabled,
    disabledTrailingIconColor = Fw.Disabled,
)
