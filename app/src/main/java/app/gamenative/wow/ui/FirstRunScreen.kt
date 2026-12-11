@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.gamenative.wow.ui

import android.content.Context
import android.os.Build
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.gamenative.R
import app.gamenative.ui.screen.wow.GamePath
import app.gamenative.ui.screen.wow.WowClientDownloader
import app.gamenative.utils.StorageUtils
import app.gamenative.wow.install.InstallController
import app.gamenative.wow.install.InstallRequest
import app.gamenative.wow.install.InstallUiState
import app.gamenative.wow.product.GameInstall
import app.gamenative.wow.product.GameLanguage
import app.gamenative.wow.product.GameLanguages
import app.gamenative.wow.product.GameRegion
import app.gamenative.wow.product.GameRegions
import app.gamenative.wow.product.GameVersion
import app.gamenative.wow.product.InstallScanner
import app.gamenative.wow.product.WowProduct
import app.gamenative.wow.ui.components.FwButton
import app.gamenative.wow.ui.components.FwButtonKind
import app.gamenative.wow.ui.components.FwChip
import app.gamenative.wow.ui.components.FwLink
import app.gamenative.wow.ui.components.FwProgress
import app.gamenative.wow.ui.components.fwFocus
import app.gamenative.wow.ui.theme.Fw
import com.winlator.core.GPUInformation
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Step(val label: Int) { WELCOME(R.string.fw_welcome), FIND(R.string.fw_find_game), INSTALL(R.string.fw_install), SIGN_IN(R.string.fw_sign_in) }

private enum class StepMark { Done, Current, Future }

private val ChoiceShape = RoundedCornerShape(6.dp)

/** First launch: Welcome → find an existing copy → install → sign in → home (spec §5.4). */
@Composable
fun FirstRunScreen(
    launcher: LauncherController,
    onEditLogin: () -> Unit,
    onDone: () -> Unit,
    startAtInstall: Boolean = false,
    onOpenSettings: () -> Unit = {},
) {
    var step by remember { mutableStateOf(if (startAtInstall) Step.INSTALL else Step.WELCOME) }
    var installedFresh by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Fw.Ground)) {
        val stepperWidth = if (maxWidth < 720.dp) 168.dp else 200.dp
        Row(Modifier.fillMaxSize()) {
            SetupStepper(step, stepperWidth)
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Column(
                    Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 28.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (step) {
                        Step.WELCOME -> Welcome(launcher.version, onNext = { step = Step.FIND }, onOpenSettings = onOpenSettings)
                        Step.FIND -> FindGame(
                            launcher,
                            onUse = { step = Step.SIGN_IN },
                            onInstall = { step = Step.INSTALL },
                            onBack = { step = Step.WELCOME },
                        )
                        Step.INSTALL -> InstallStep(launcher, onDone = {
                            installedFresh = true
                            step = Step.SIGN_IN
                        }, onBack = { step = Step.FIND })
                        Step.SIGN_IN -> SignIn(launcher, onEditLogin, onDone, installedFresh)
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupStepper(step: Step, width: Dp) {
    val current = step.ordinal
    Column(
        Modifier
            .width(width)
            .fillMaxHeight()
            .background(Fw.Rail)
            .drawBehind {
                val stroke = 1.dp.toPx()
                val x = size.width - stroke / 2f
                drawLine(Color(0xFF1C2B36), Offset(x, 0f), Offset(x, size.height), stroke)
            }
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(R.string.fw_setup).uppercase(), style = Fw.Label)
        Step.entries.forEachIndexed { index, item ->
            val mark = when {
                index < current -> StepMark.Done
                index == current -> StepMark.Current
                else -> StepMark.Future
            }
            StepperEntry(index + 1, stringResource(item.label), mark)
        }
        StepperEntry(Step.entries.size + 1, stringResource(R.string.fw_home), StepMark.Future)
    }
}

@Composable
private fun StepperEntry(number: Int, label: String, mark: StepMark) {
    val color = when (mark) {
        StepMark.Done -> Fw.Ash
        StepMark.Current -> Fw.Bone
        StepMark.Future -> Fw.Muted
    }
    Row(
        Modifier.fillMaxWidth().height(36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StepGlyph(number, mark)
        Text(
            label,
            style = Fw.Heading.copy(fontSize = 13.sp, lineHeight = 16.sp, color = color),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StepGlyph(number: Int, mark: StepMark) {
    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
        when (mark) {
            StepMark.Done -> {
                Box(Modifier.matchParentSize().border(1.5.dp, Fw.Ok, CircleShape))
                Icon(Icons.Filled.Check, contentDescription = null, tint = Fw.Ok, modifier = Modifier.size(14.dp))
            }
            StepMark.Current -> {
                Box(Modifier.matchParentSize().background(Fw.Accent, CircleShape))
                Text("$number", style = Fw.Heading.copy(fontSize = 11.sp, lineHeight = 11.sp, color = Fw.Ground))
            }
            StepMark.Future -> {
                Box(Modifier.matchParentSize().border(1.5.dp, Fw.Control, CircleShape))
                Text("$number", style = Fw.Heading.copy(fontSize = 11.sp, lineHeight = 11.sp, color = Fw.Muted))
            }
        }
    }
}

@Composable
private fun Welcome(version: GameVersion, onNext: () -> Unit, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val check = remember { DeviceCheck.run(context) }
    Text(stringResource(R.string.fw_device_welcome, version.displayName), style = Fw.Hero.copy(fontSize = 22.sp, lineHeight = 28.sp))
    Text(stringResource(R.string.fw_this_app_installs_blizzard_s_wow_forever), style = Fw.Text)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        check.forEach { (label, ok) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (ok) Icons.Filled.Check else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = if (ok) Fw.Ok else Fw.Warn,
                    modifier = Modifier.size(16.dp),
                )
                Text(label, style = Fw.Text.copy(color = if (ok) Fw.Ok else Fw.Warn))
            }
        }
    }
    if (check.any { !it.second }) {
        Text(stringResource(R.string.fw_the_game_may_not_run_well_on), style = Fw.Secondary)
    }
    FwLink(stringResource(R.string.fw_playing_another_version_of_wow), onOpenSettings)
    FwButton(stringResource(R.string.fw_get_started), onNext)
}

object DeviceCheck {
    fun run(context: Context): List<Pair<String, Boolean>> {
        val adreno = runCatching { GPUInformation.isAdrenoGPU(context) }.getOrDefault(false)
        val renderer = runCatching { GPUInformation.getRenderer(context) }.getOrNull().orEmpty()
        val is64 = Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a")
        return listOf(
            (if (adreno) "Adreno GPU ($renderer)" else context.getString(R.string.fw_device_incompatible_gpu)) to adreno,
            context.getString(R.string.fw_64_bit_arm_processor) to is64,
            "Android ${Build.VERSION.RELEASE}" to (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q),
        )
    }
}

@Composable
private fun FindGame(launcher: LauncherController, onUse: () -> Unit, onInstall: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var found by remember { mutableStateOf<List<GameInstall>?>(null) }
    var selectedIndex by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    // Rescans whenever the screen comes back, e.g. after granting "All files access" in Settings.
    LifecycleResumeEffect(Unit) {
        val job = scope.launch { found = withContext(Dispatchers.IO) { InstallScanner.scan(InstallScanner.storageRoots(context)) } }
        onPauseOrDispose { job.cancel() }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val path = StorageUtils.getPathFromTreeUri(context, uri) ?: return@rememberLauncherForActivityResult
        val root = GamePath.findGameRoot(File(path))
        if (root == null) {
            launcher.errorMessage = "No ${launcher.version.displayName} install in $path."
        } else {
            launcher.useGameRoot(root.absolutePath)
            onUse()
        }
    }
    val installs = found
    val picked = installs?.takeIf { it.isNotEmpty() }?.let { it[selectedIndex.coerceIn(it.indices)] }

    Text(stringResource(R.string.fw_where_s_the_game), style = Fw.Title)
    if (!StorageUtils.hasStoragePermission(context, "/storage/emulated/0")) {
        Text(stringResource(R.string.fw_find_game_permission), style = Fw.Text)
        FwButton(stringResource(R.string.fw_allow_file_access), launcher::openStorageSettings)
    }
    when (installs) {
        null -> Text(stringResource(R.string.fw_looking_on_internal_storage_and_sd_cards), style = Fw.Secondary)
        else -> {
            if (installs.isEmpty()) {
                Text(stringResource(R.string.fw_no_copy_of_1_s_found_on, launcher.version.displayName), style = Fw.Text)
            } else {
                Text(stringResource(R.string.fw_found_installs, installs.size), style = Fw.Text)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    installs.forEachIndexed { index, install ->
                        key(install.root) {
                            RadioCard(selected = install == picked, onClick = { selectedIndex = index }, modifier = Modifier.fillMaxWidth()) {
                                RadioDot(install == picked)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "${install.product.displayName} · ${install.version}",
                                        style = Fw.Heading.copy(fontSize = 14.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(install.root, style = Fw.Data, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(storageLocation(install.root), style = Fw.Data, modifier = Modifier.widthIn(max = 140.dp))
                            }
                        }
                    }
                }
            }
        }
    }
    launcher.errorMessage?.let { Text(it, style = Fw.Secondary.copy(color = Fw.Warn)) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (picked != null) {
            FwButton(stringResource(R.string.fw_use), {
                launcher.selectInstall(picked)
                onUse()
            })
        }
        FwButton(stringResource(R.string.fw_choose_folder), { picker.launch(null) }, kind = FwButtonKind.Ghost)
        FwButton(
            stringResource(R.string.fw_install_fresh),
            onInstall,
            kind = if (found.isNullOrEmpty()) FwButtonKind.Primary else FwButtonKind.Ghost,
        )
        FwLink(stringResource(R.string.fw_back_2), onBack)
    }
}

@Composable
private fun storageLocation(path: String): String {
    val internal = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
    val normalized = path.trimEnd('/')
    val onInternal = normalized == internal || normalized.startsWith("$internal/")
    return stringResource(if (onInternal) R.string.fw_internal_storage else R.string.fw_sd_card_external_storage)
}

/** Storage choice, product, language, then live progress from [InstallController]. */
@Composable
fun InstallStep(launcher: LauncherController, onDone: () -> Unit, onBack: () -> Unit, repair: GameInstall? = null) {
    val context = LocalContext.current
    val state by InstallController.state.collectAsState()
    val roots = remember { InstallScanner.storageRoots(context) }
    var rootIndex by remember { mutableStateOf(if (roots.size > 1) 1 else 0) }
    var product by remember { mutableStateOf<WowProduct?>(null) }
    var region by remember { mutableStateOf(GameRegions.effective(null)) }
    val locale = remember { GameLanguages.chosen?.code ?: deviceLocale() }
    // Android 13+ hides the progress notification unless the app may post notifications. The download
    // starts either way; this only asks once per screen visit.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun start(req: InstallRequest) {
        if (Build.VERSION.SDK_INT >= 33) notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        InstallController.start(context, req)
    }

    LaunchedEffect(Unit) {
        // The launch game; the beta only if Blizzard lists no launch build yet.
        product = withContext(Dispatchers.IO) {
            if (runCatching { WowClientDownloader.isProductLive(WowProduct.FOREVER) }.getOrDefault(false)) WowProduct.FOREVER else WowProduct.BETA
        }
    }
    LaunchedEffect(state) {
        // A finished full download belongs to Game files, not to this install.
        (state as? InstallUiState.Done)?.takeIf { !it.full }?.let {
            launcher.selectInstall(it.install)
            InstallController.reset()
            onDone()
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.fw_install_1_s, launcher.version.displayName), style = Fw.Title)
        when (val s = state) {
            is InstallUiState.Running -> {
                val p = s.progress
                Column(
                    Modifier.fillMaxWidth().background(Fw.Stone, ChoiceShape).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(stringResource(R.string.fw_downloading_to, s.request.root), style = Fw.Text, modifier = Modifier.weight(1f))
                        if (p.totalBytes > 0) {
                            val pct = p.fraction?.let { "${(it * 100).toInt()}%" } ?: "0%"
                            Text("$pct · ${p.sizeText}", style = Fw.Data)
                        }
                    }
                    FwProgress(p.fraction)
                    if (p.totalBytes <= 0) Text(stringResource(R.string.fw_reading_the_build_manifest), style = Fw.Data)
                    p.stepText?.let { Text(it, style = Fw.Data) }
                    Text(stringResource(R.string.fw_version_and_language, s.request.product.displayName, s.request.locale), style = Fw.Data)
                }
                Text(stringResource(R.string.fw_streaming_note), style = Fw.Secondary.copy(fontSize = 12.sp, lineHeight = 16.sp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FwButton(stringResource(R.string.fw_pause), { InstallController.pause(context) }, kind = FwButtonKind.Ghost)
                    FwLink(stringResource(R.string.fw_cancel_download), { InstallController.cancel(context) })
                }
            }
            is InstallUiState.Paused -> {
                Text(s.reason ?: stringResource(R.string.fw_download_paused_everything_downloaded_so_far_is), style = Fw.Text)
                s.progress?.let { FwProgress(it.fraction) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FwButton(stringResource(R.string.fw_resume), { InstallController.resume(context) }, kind = FwButtonKind.Ghost)
                    FwLink(stringResource(R.string.fw_cancel_download), { InstallController.cancel(context) })
                    FwLink(stringResource(R.string.fw_back_2), { InstallController.cancel(context); onBack() })
                }
            }
            is InstallUiState.Failed -> {
                Text(stringResource(R.string.fw_the_download_stopped_1_s, s.message), style = Fw.Text.copy(color = Fw.Warn))
                Text(stringResource(R.string.fw_files_already_downloaded_are_kept_and_checked), style = Fw.Secondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FwButton(stringResource(R.string.fw_try_again), { InstallController.resume(context) })
                    FwLink(stringResource(R.string.fw_back_2), { InstallController.cancel(context); onBack() })
                }
            }
            else -> if (repair != null) {
                Text(stringResource(R.string.fw_repair_at, repair.root), style = Fw.Text)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FwButton(stringResource(R.string.fw_check_and_repair), { start(InstallRequest(File(repair.root), repair.product, locale)) })
                    FwLink(stringResource(R.string.fw_back_2), onBack)
                }
            } else {
                Text(stringResource(R.string.fw_choose_where_to_put_the_game_it), style = Fw.Text)
                if (roots.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        roots.forEachIndexed { i, root ->
                            val free = root.usableSpace
                            RadioCard(selected = i == rootIndex, onClick = { rootIndex = i }, modifier = Modifier.weight(1f)) {
                                RadioDot(i == rootIndex)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        if (i == 0) stringResource(R.string.fw_internal_storage) else stringResource(R.string.fw_sd_card_external_storage),
                                        style = Fw.Heading.copy(fontSize = 14.sp),
                                    )
                                    Text("${File(root, launcher.version.defaultFolder)}", style = Fw.Data)
                                    Text(
                                        stringResource(R.string.fw_free_space, free / 1e9),
                                        style = Fw.Data.copy(color = if (free > 80e9) Fw.Ok else Fw.Warn),
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    stringResource(R.string.fw_version_and_language, product?.displayName ?: stringResource(R.string.fw_checking), locale),
                    style = Fw.Data,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.fw_region), style = Fw.Text)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GameRegion.entries.forEach { r -> FwChip("${regionLabel(r)} (${r.portal})", r == region, { region = r }) }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FwButton(
                        stringResource(R.string.fw_download_and_install),
                        {
                            val p = product ?: return@FwButton
                            val root = roots.getOrNull(rootIndex) ?: return@FwButton
                            GameRegions.save(context, region)
                            start(InstallRequest(File(root, launcher.version.defaultFolder), p, locale, region = region.code))
                        },
                        enabled = product != null && roots.isNotEmpty(),
                    )
                    FwLink(stringResource(R.string.fw_back_2), onBack)
                }
            }
        }
    }
}

/** The device language if WoW ships it, else English (spec §6.6). */
private fun deviceLocale(): String {
    val tag = Locale.getDefault().let { it.language + it.country }
    return GameLanguage.fromCode(tag)?.code ?: "enUS"
}

@Composable
private fun SignIn(launcher: LauncherController, onEditLogin: () -> Unit, onDone: () -> Unit, installedFresh: Boolean) {
    Text(stringResource(R.string.fw_save_your_battle_net_email_and_password), style = Fw.Text)
    val portal = remember(launcher.gamePath) { launcher.gamePortal() }
    Row(
        Modifier.fillMaxWidth().background(Fw.Stone, ChoiceShape).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.fw_battle_net_login), style = Fw.Heading)
            Text(regionLabel(GameRegions.shown(null, portal)), style = Fw.Data)
        }
        if (launcher.hasSavedLogin) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = Fw.Ok, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.fw_login_saved), style = Fw.Text.copy(color = Fw.Ok))
                }
                FwButton(stringResource(R.string.fw_change_login), onEditLogin, kind = FwButtonKind.Ghost)
            }
        } else {
            FwButton(stringResource(R.string.fw_save_login), onEditLogin)
        }
    }
    if (installedFresh) {
        Text(stringResource(R.string.fw_first_start_note), style = Fw.Secondary.copy(fontSize = 12.sp, lineHeight = 16.sp))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FwButton(stringResource(R.string.fw_continue), onDone)
        FwLink(stringResource(R.string.fw_skip_for_now), onDone)
    }
}

@Composable
private fun RadioCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .heightIn(min = 44.dp)
            .fwFocus(interaction, ChoiceShape, lift = false)
            .background(if (selected) Fw.Selected else Fw.Stone, ChoiceShape)
            .border(1.dp, if (selected) Fw.Accent else Fw.Rule, ChoiceShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
private fun RadioDot(selected: Boolean) {
    Box(
        Modifier.size(18.dp).border(1.5.dp, if (selected) Fw.Accent else Fw.Control, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(8.dp).background(Fw.Accent, CircleShape))
    }
}
