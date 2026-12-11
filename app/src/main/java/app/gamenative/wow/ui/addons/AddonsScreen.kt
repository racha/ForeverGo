package app.gamenative.wow.ui.addons

import java.io.File
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Extension
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import android.icu.text.CompactDecimalFormat
import java.util.Locale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.interaction.MutableInteractionSource

import app.gamenative.R
import app.gamenative.wow.ui.FwPage
import app.gamenative.wow.ui.theme.Fw
import app.gamenative.wow.addons.AddonFlavor
import app.gamenative.wow.addons.AddonListing
import app.gamenative.wow.addons.ProviderIds
import app.gamenative.wow.product.GameVersion
import app.gamenative.wow.ui.components.Links
import app.gamenative.wow.addons.AddonCategory
import app.gamenative.wow.ui.components.FwChip
import app.gamenative.wow.ui.components.FwLink
import app.gamenative.wow.ui.LauncherController
import app.gamenative.wow.ui.components.fwFocus
import app.gamenative.wow.ui.components.ArtImage
import app.gamenative.wow.ui.components.FwButton
import app.gamenative.wow.ui.components.FwDialog
import app.gamenative.wow.ui.components.FwProgress
import app.gamenative.wow.ui.components.FwSegmented
import app.gamenative.wow.ui.components.FwButtonKind
import app.gamenative.wow.addons.provider.RemoteAddon

@Composable
fun AddonsRoute(launcher: LauncherController, addons: AddonsController?, onBack: () -> Unit) {
    if (addons == null) {
        FwPage(stringResource(R.string.fw_addons), onBack) {
            Text(stringResource(R.string.fw_addons_require_game, launcher.version.displayName), style = Fw.Text)
        }
        return
    }
    AddonsScreen(addons, onBack)
}

/** The addon browser. On the rail, hardware Back pops and this screen draws no back button. */
@Composable
fun AddonsScreen(c: AddonsController, onBack: () -> Unit) {
    var showUrlDialog by remember { mutableStateOf(false) }
    // One bar needs room for the buttons and a usable search box; a 4:3 handheld (about 620dp) doesn't have it.
    val wideBar = LocalConfiguration.current.screenWidthDp >= 760
    LaunchedEffect(c) { if (c.installed == null) c.refreshInstalled() }
    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) c.installFromFile(uri)
    }
    // Some file managers label zips as generic binary files, so that type is offered too.
    val pickZip = { zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
    var stripHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val stripClearance = if (c.jobs.isNotEmpty()) with(density) { stripHeightPx.toDp() } + 12.dp else 0.dp

    Box(Modifier.fillMaxSize().background(Fw.Ground)) {
        Column(Modifier.fillMaxSize()) {
            AddonsBar(c, wideBar) { showUrlDialog = true }
            FilterRow(c)
            if (c.recommendedMissing) RecommendedCard(c)
            (c.working ?: c.message)?.let {
                Text(
                    it,
                    style = Fw.Secondary.copy(color = if (c.working != null) Fw.Link else Fw.Ash),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(bottom = stripClearance)) {
                val wide = maxWidth >= 600.dp
                var detailOpen by remember { mutableStateOf(false) }
                if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        AddonList(c, Modifier.width(400.dp).fillMaxHeight().padding(6.dp), onOpen = {})
                        Box(Modifier.width(1.dp).fillMaxHeight().background(Fw.Rule))
                        c.selected?.let { Detail(c, it, Modifier.weight(1f).fillMaxHeight().padding(horizontal = 18.dp, vertical = 14.dp)) }
                            ?: Box(Modifier.weight(1f))
                    }
                } else {
                    AddonList(c, Modifier.fillMaxSize().padding(6.dp), onOpen = { detailOpen = true })
                    val sel = c.selected
                    if (detailOpen && sel != null) {
                        Column(Modifier.fillMaxSize().background(Fw.Ground)) {
                            FwButton(
                                stringResource(R.string.fw_back_to_list),
                                { detailOpen = false },
                                kind = FwButtonKind.Ghost,
                                modifier = Modifier.padding(start = 18.dp, top = 8.dp, bottom = 4.dp),
                            )
                            Detail(c, sel, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp))
                        }
                    }
                }
            }
        }
        if (c.jobs.isNotEmpty()) {
            JobStrip(
                c,
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                    .onSizeChanged { stripHeightPx = it.height },
            )
        }
    }

    if (showUrlDialog) {
        var url by remember { mutableStateOf("") }
        FwDialog(
            title = stringResource(R.string.fw_add_an_addon),
            message = stringResource(R.string.fw_add_addon_explanation),
            confirm = stringResource(R.string.fw_install),
            onConfirm = {
                showUrlDialog = false
                if (url.isNotBlank()) c.installFromUrl(url)
            },
            onDismiss = { showUrlDialog = false },
        ) {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                singleLine = true,
                label = { Text(stringResource(R.string.fw_link)) },
                textStyle = Fw.Text,
                shape = Fw.Shape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Fw.Bone,
                    unfocusedTextColor = Fw.Bone,
                    focusedContainerColor = Fw.Ground,
                    unfocusedContainerColor = Fw.Ground,
                    disabledContainerColor = Fw.Ground,
                    cursorColor = Fw.Accent,
                    focusedBorderColor = Fw.Accent,
                    unfocusedBorderColor = Color(0xFF2E4351),
                    focusedLabelColor = Fw.Ash,
                    unfocusedLabelColor = Fw.Ash,
                ),
            )
            FwButton(stringResource(R.string.fw_choose_a_zip_file), {
                showUrlDialog = false
                pickZip()
            }, kind = FwButtonKind.Ghost, enabled = c.working == null)
        }
    }
}

@Composable
private fun AddonsBar(c: AddonsController, wideBar: Boolean, onAdd: () -> Unit) {
    val installedLabel = stringResource(R.string.fw_addons_installed_count, c.installed?.size?.toString() ?: "…")
    val browseLabel = stringResource(R.string.fw_browse)
    val modes: @Composable (Modifier) -> Unit = { modifier ->
        FwSegmented(
            listOf(installedLabel, browseLabel),
            selected = if (c.mode == AddonsController.Mode.INSTALLED) 0 else 1,
            onSelect = { c.switchMode(if (it == 0) AddonsController.Mode.INSTALLED else AddonsController.Mode.BROWSE) },
            modifier = modifier,
        )
    }
    val search: @Composable (Modifier) -> Unit = { modifier ->
        SearchField(c.query, c::search, searchHint(c.version), modifier)
    }
    val title: @Composable () -> Unit = {
        Text(stringResource(R.string.fw_addons), style = Fw.Title.copy(fontSize = 18.sp, lineHeight = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Column(Modifier.fillMaxWidth()) {
        if (wideBar) {
            Row(
                Modifier.fillMaxWidth().height(52.dp).padding(start = 20.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                title()
                modes(Modifier.width(230.dp))
                search(Modifier.weight(1f))
                UpdateAllButton(c)
                AddAddonButton(onAdd)
            }
        } else {
            Row(
                Modifier.fillMaxWidth().height(52.dp).padding(start = 20.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                title()
                modes(Modifier.weight(1f))
                UpdateAllButton(c)
            }
            Row(
                Modifier.fillMaxWidth().height(52.dp).padding(start = 20.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                search(Modifier.weight(1f))
                AddAddonButton(onAdd)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Fw.Rule))
    }
}

@Composable
private fun UpdateAllButton(c: AddonsController) {
    val count = c.updates?.takeIf { it > 0 } ?: return
    FwButton(stringResource(R.string.fw_update_all_count, count), c::updateAll, enabled = c.jobs.values.none { it.active && it.update })
}

@Composable
private fun AddAddonButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(44.dp)
            .fwFocus(interaction, Fw.Shape, lift = false)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(40.dp).border(1.dp, Fw.Control, Fw.Shape), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.fw_add_addon), tint = Fw.Bone, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun FilterRow(c: AddonsController) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { FwChip(stringResource(R.string.fw_all_categories), c.category == null, { c.selectCategory(null) }) }
        items(AddonCategory.entries) { cat -> FwChip(categoryLabel(cat), c.category == cat, { c.selectCategory(cat) }) }
    }
}

/** One card for Forever Smart Graphics while it isn't installed; installs through the same job strip as a list row. */
@Composable
private fun RecommendedCard(c: AddonsController) {
    val job = c.recommendedJob
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .background(Color(0xFF1F3240), RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.fw_recommended).uppercase(),
                style = Fw.Heading.copy(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight(700), color = Fw.Link),
                maxLines = 1,
            )
            Text(stringResource(R.string.fw_smart_graphics_title), style = Fw.Heading.copy(fontSize = 13.sp, lineHeight = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.fw_smart_graphics_summary), style = Fw.Secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        if (job != null && job.state != AddonJob.State.DONE) {
            Text(jobLabel(job), style = Fw.Data.copy(color = if (job.state == AddonJob.State.FAILED) Fw.Warn else Fw.Link), maxLines = 1)
        }

        FwButton(stringResource(R.string.fw_install), { c.installRecommended() }, kind = FwButtonKind.Ghost, enabled = c.working == null && job?.active != true)
    }
}

@Composable
private fun AddonList(c: AddonsController, modifier: Modifier, onOpen: () -> Unit) {
    Box(modifier) {
        when {
            c.loading -> Text(stringResource(R.string.fw_searching), style = Fw.Secondary, modifier = Modifier.padding(20.dp))
            c.listings.isEmpty() -> Text(
                when (c.mode) {
                    AddonsController.Mode.INSTALLED -> if (c.installed == null) stringResource(R.string.fw_reading_your_addons_folder) else stringResource(R.string.fw_no_addons_installed_yet_switch_to_browse)
                    AddonsController.Mode.BROWSE -> stringResource(R.string.fw_nothing_found_try_another_name)
                },
                style = Fw.Secondary,
                modifier = Modifier.padding(20.dp),
            )
            else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(c.listings, key = { "${it.remote.provider}:${it.remote.projectId}" }) { listing ->
                    AddonRow(c, listing, onOpen)
                }
            }
        }
    }
}

/** One store row: logo, name, author and, in Browse, the summary and download count; Installed shows installed vs latest. */
@Composable
private fun AddonRow(c: AddonsController, listing: AddonListing, onOpen: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val (remote, _, installed) = listing
    val file = remote.latest[listing.bestFlavor] ?: remote.latest.values.firstOrNull()
    val installedVersion = installed?.version?.takeIf { it.isNotBlank() }
    val latestVersion = file?.version?.takeIf { it.isNotBlank() }
    val version = if (listing.updateAvailable && installedVersion != null && latestVersion != null) "$installedVersion → $latestVersion" else installedVersion ?: latestVersion
    val browse = c.mode == AddonsController.Mode.BROWSE
    val meta = listOfNotNull(
        remote.author.takeIf { it.isNotBlank() }?.let { stringResource(R.string.fw_by_1_s, it) },
        remote.downloads.takeIf { browse && it > 0 }?.let { stringResource(R.string.fw_addon_downloads, compactCount(it)) },
    ).joinToString(" · ")
    val selected = c.selected == listing
    val job = c.jobFor(listing)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .onFocusChanged { if (it.hasFocus && !selected) c.selected = listing }
            .fwFocus(interaction, Fw.CardShape, lift = false)
            .background(if (selected) Fw.Selected else Fw.Stone, Fw.CardShape)
            .border(1.dp, if (selected) Fw.SelectedLine else Fw.Rule, Fw.CardShape)
            .clickable(interactionSource = interaction, indication = null) {
                c.selected = listing
                onOpen()
            }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AddonIcon(listing, 48)

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(remote.name, style = Fw.Heading.copy(fontSize = 14.sp, lineHeight = 18.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) Text(meta, style = Fw.Data, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (browse && remote.summary.isNotBlank()) Text(remote.summary, style = Fw.Secondary.copy(fontSize = 12.sp, lineHeight = 16.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!browse && version != null) Text(version, style = Fw.Data.copy(color = if (listing.updateAvailable) Fw.Link else Fw.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            installed?.takeIf { !it.bundled && !it.linked && c.curseForgeEnabled }?.suggestion?.let {
                Text(stringResource(R.string.fw_addon_suggestion, it.name, it.author), style = Fw.Data.copy(color = Fw.Link), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        when {
            job != null && job.state != AddonJob.State.DONE -> Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(jobLabel(job), style = Fw.Data.copy(color = if (job.state == AddonJob.State.FAILED) Fw.Warn else Fw.Link), maxLines = 1)
                if (job.state == AddonJob.State.DOWNLOADING) FwProgress(job.fraction, Modifier.width(72.dp))
            }
            installed?.bundled == true -> Text(stringResource(R.string.fw_addon_built_in), style = Fw.Data.copy(color = Fw.Ash), maxLines = 1)
            listing.updateAvailable -> FwButton(stringResource(R.string.fw_update), { c.update(listing) }, enabled = c.working == null)
            installed?.linked == false -> Text(stringResource(R.string.fw_addon_not_linked), style = Fw.Data.copy(color = Fw.Ash), maxLines = 1)
            installed != null -> Text(stringResource(R.string.fw_installed), style = Fw.Data.copy(color = Fw.Ok), maxLines = 1)
            else -> FwButton(
                stringResource(R.string.fw_get),
                {
                    c.selected = listing
                    c.install(listing)
                },
                kind = FwButtonKind.Ghost,
                enabled = c.working == null && file?.installable == true,
            )
        }
    }
}

/** "1.2M", "34K": the locale's short form, as store lists show download counts. */
private fun compactCount(value: Long): String = CompactDecimalFormat.getInstance(Locale.getDefault(), CompactDecimalFormat.CompactStyle.SHORT).format(value)

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun Detail(c: AddonsController, listing: AddonListing, modifier: Modifier) {
    val localSource = stringResource(R.string.fw_this_device)
    val remote = listing.remote
    val file = remote.latest[listing.bestFlavor] ?: remote.latest.values.firstOrNull()
    LaunchedEffect(c.keyOf(listing)) { c.loadDescription(listing) }
    val description = c.descriptions[c.keyOf(listing)]
    val job = c.jobFor(listing)
    val flavor = flavorLabel(listing.bestFlavor, c.version)
    val byAuthor = stringResource(R.string.fw_by_1_s, remote.author)
    val subtitle = if (remote.author.isBlank()) flavor else "$byAuthor · $flavor"
    Column(modifier.fillMaxHeight()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AddonIcon(listing, 56)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(remote.name, style = Fw.Heading.copy(fontSize = 16.sp, lineHeight = 20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, style = Fw.Data, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(
                when {
                    description != null -> description
                    c.keyOf(listing) in c.descriptions -> remote.summary.ifBlank { stringResource(R.string.fw_no_description) }
                    else -> remote.summary.ifBlank { stringResource(R.string.fw_loading_description) }
                },
                style = Fw.Secondary,
                maxLines = 40,
                overflow = TextOverflow.Ellipsis,
            )
            AddonArt(remote)
            Facts(
                listOfNotNull(
                    file?.let { stringResource(R.string.fw_latest) to it.version },
                    listing.installed?.version?.let { stringResource(R.string.fw_installed) to it },
                    stringResource(R.string.fw_source) to listing.sources.joinToString(", ", transform = { sourceName(it, localSource) }).ifBlank { stringResource(R.string.fw_this_device) },
                    file?.dependencies?.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.fw_also_installs) to stringResource(R.string.fw_required_libraries_count, it.size) },
                    listing.installed?.folders?.let { stringResource(R.string.fw_folders) to it.joinToString(", ") },
                ),
            )
        }
        if (job != null && job.state == AddonJob.State.FAILED) {
            Text(
                stringResource(R.string.fw_addon_job_failed_because, job.error.orEmpty()),
                style = Fw.Secondary.copy(color = Fw.Warn),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        val installed = listing.installed
        val suggestion = installed?.takeIf { !it.bundled && !it.linked && c.curseForgeEnabled }?.suggestion
        if (suggestion != null) {
            Text(
                stringResource(R.string.fw_addon_suggestion, suggestion.name, suggestion.author),
                style = Fw.Secondary.copy(color = Fw.Link),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (installed != null && !installed.linked && !installed.bundled && c.curseForgeEnabled) {
            Text(
                stringResource(R.string.fw_addon_not_linked_explanation),
                style = Fw.Secondary.copy(color = Fw.Ash),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (file != null && !file.installable) {
            Text(
                stringResource(R.string.fw_the_author_doesn_t_allow_downloads_through),
                style = Fw.Secondary.copy(color = Fw.Warn),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (job != null && job.active) {
            Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FwProgress(if (job.state == AddonJob.State.QUEUED) 0f else if (job.state == AddonJob.State.UNPACKING) 1f else job.fraction)
                Text(jobDetail(job), style = Fw.Data)
            }
        }
        if (job == null || !job.active || listing.pages.isNotEmpty()) {
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (job == null || !job.active) {
                    val idle = c.working == null
                    val linking = c.linking
                    when {
                        linking != null && c.curseForgeEnabled && c.mode == AddonsController.Mode.BROWSE && ProviderIds.CURSEFORGE in listing.sourceIds -> FwButton(
                            stringResource(R.string.fw_link_addon_to_this, linking.remote.name),
                            { c.linkTo(listing) },
                            enabled = idle,
                        )
                        installed?.bundled == true -> FwButton(stringResource(R.string.fw_addon_built_in), {}, enabled = false)
                        installed?.linked == false && suggestion != null -> {
                            FwButton(stringResource(R.string.fw_addon_accept), { c.acceptSuggestion(listing) }, enabled = idle)
                            FwButton(stringResource(R.string.fw_addon_other), { c.findOnCurseForge(listing) }, kind = FwButtonKind.Ghost, enabled = idle)
                            FwButton(stringResource(R.string.fw_addon_dismiss), { c.dismissSuggestion(listing) }, kind = FwButtonKind.Ghost, enabled = idle)
                        }
                        installed?.linked == false -> {
                            if (c.curseForgeEnabled) FwButton(stringResource(R.string.fw_find_on_curseforge), { c.findOnCurseForge(listing) }, enabled = idle)
                        }
                        installed == null -> FwButton(stringResource(R.string.fw_install), { c.install(listing) }, enabled = idle && file?.installable == true)
                        listing.updateAvailable && installed != null -> FwButton(
                            if (installed.flavor == AddonFlavor.FALLBACK && listing.bestFlavor == AddonFlavor.MAIN) stringResource(R.string.fw_switch_to_forever_version) else stringResource(R.string.fw_update),
                            { c.update(listing) },
                            enabled = idle,
                        )
                        installed == null || installed.source?.provider != ProviderIds.CURSEFORGE || c.curseForgeEnabled ->
                            FwButton(stringResource(R.string.fw_installed), {}, enabled = false)
                    }
                    if (installed != null && !installed.bundled) FwButton(stringResource(R.string.fw_remove), { c.remove(listing) }, kind = FwButtonKind.Danger, enabled = idle)
                }
                if (listing.pages.isNotEmpty()) {
                    val context = LocalContext.current
                    listing.pages.entries.take(3).forEach { (provider, url) ->
                        FwLink(stringResource(R.string.fw_open_on_1_s, sourceName(provider, localSource)), { Links.open(context, url) })
                    }
                }
            }
        }
    }
}

/** The addon's own screenshots; nothing when its source has none, so one stock image never stands in for every addon. */
@Composable
private fun AddonArt(remote: RemoteAddon) {
    val (banner) = remote.screenshots.ifEmpty { return }
    Box(Modifier.fillMaxWidth().height(150.dp).clip(Fw.CardShape).background(Fw.Raised)) {
        ArtImage(banner, Modifier.fillMaxSize(), fitIfNarrowerThan = 640, keepOnDisk = false)
    }
    if (remote.screenshots.size > 1) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(remote.screenshots.drop(1).take(8)) { shot ->
                Box(Modifier.size(width = 168.dp, height = 96.dp).clip(Fw.Shape).background(Fw.Raised)) {
                    ArtImage(shot, Modifier.fillMaxSize(), fitIfNarrowerThan = 320, keepOnDisk = false)
                }
            }
        }
    }
}

/**
 * Floating card while installs and updates run: the batch summary, then one row per job.
 * Retry and Close show once nothing is still running, same as before. Rows scroll when a batch is long
 * so the card doesn't cover the list.
 */
@Composable
private fun JobStrip(c: AddonsController, modifier: Modifier = Modifier) {
    val jobs = c.jobs.values.toList()
    val running = jobs.count { it.active }
    val failed = jobs.filter { it.state == AddonJob.State.FAILED }
    val done = jobs.count { it.state == AddonJob.State.DONE }
    val updating = jobs.all { it.update }
    Column(
        modifier
            .shadow(8.dp, Fw.CardShape, clip = false)
            .background(Fw.Dialog, Fw.CardShape)
            .border(1.dp, Fw.DialogLine, Fw.CardShape)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val text = if (running > 0) {
                val single = jobs.singleOrNull()
                when {
                    single != null -> stringResource(if (single.update) R.string.fw_addon_updating else R.string.fw_addon_installing, single.name) + " · " + jobLabel(single)
                    updating -> stringResource(R.string.fw_addon_jobs_updating, jobs.size - running, jobs.size)
                    else -> stringResource(R.string.fw_addon_jobs_installing, jobs.size - running, jobs.size)
                }
            } else {
                listOfNotNull(
                    done.takeIf { it > 0 }?.let { stringResource(if (updating) R.string.fw_addon_jobs_updated else R.string.fw_addon_jobs_installed, it) },
                    failed.takeIf { it.isNotEmpty() }?.let { f -> stringResource(R.string.fw_addon_jobs_failed, f.size, f.joinToString(", ") { it.name }) },
                ).joinToString(" · ")
            }
            Text(
                text,
                style = Fw.Heading.copy(fontSize = 13.sp, lineHeight = 18.sp, color = if (running == 0 && failed.isNotEmpty()) Fw.Warn else Fw.Bone),
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (running == 0) {
                if (failed.isNotEmpty()) FwButton(stringResource(R.string.fw_retry), c::retryFailed, kind = FwButtonKind.Ghost)
                QuietButton(stringResource(R.string.fw_close), c::closeJobs)
            }
        }
        Column(
            Modifier.heightIn(max = 112.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            jobs.forEach { JobLine(it) }
        }
    }
}

@Composable
private fun JobLine(job: AddonJob) {
    val fill = when (job.state) {
        AddonJob.State.DONE -> Fw.Ok
        AddonJob.State.FAILED -> Fw.Danger
        else -> Fw.Accent
    }
    val fraction = when (job.state) {
        AddonJob.State.QUEUED -> 0f
        AddonJob.State.UNPACKING, AddonJob.State.DONE, AddonJob.State.FAILED -> 1f
        AddonJob.State.DOWNLOADING -> job.fraction
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(job.name, style = Fw.Data.copy(color = Fw.Bone), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        JobBar(fraction, fill, Modifier.weight(1f))
        Text(
            jobLabel(job),
            style = Fw.Data.copy(color = if (job.state == AddonJob.State.FAILED) Fw.Danger else Fw.Ash),
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 4.dp bar with a caller-chosen fill. [FwProgress] has no color parameter and stays untouched. */
@Composable
private fun JobBar(fraction: Float?, color: Color, modifier: Modifier = Modifier) {
    val track = Color(0xFF263845)
    val bar = modifier.fillMaxWidth().height(4.dp).clip(Fw.Pill)
    if (fraction == null) {
        LinearProgressIndicator(bar, color = color, trackColor = track)
    } else {
        Box(bar.background(track)) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(color))
        }
    }
}

@Composable
private fun QuietButton(text: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .fwFocus(interaction, Fw.Shape, lift = false)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Fw.Heading.copy(fontSize = 14.sp, color = Color(0xFFE6DCCB)), maxLines = 1)
    }
}

/** A job's state in a few characters, for the list: Queued, 62%, 3.1 MB, Unpacking, Failed. */
@Composable
private fun jobLabel(job: AddonJob): String = when (job.state) {
    AddonJob.State.QUEUED -> stringResource(R.string.fw_addon_job_queued)
    AddonJob.State.DOWNLOADING -> job.fraction?.let { stringResource(R.string.fw_addon_job_percent, (it * 100).toInt()) } ?: megabytes(job.bytes) + " MB"
    AddonJob.State.UNPACKING -> stringResource(R.string.fw_addon_job_unpacking)
    AddonJob.State.DONE -> stringResource(R.string.fw_installed)
    AddonJob.State.FAILED -> stringResource(R.string.fw_addon_job_failed)
}

/** A running job for the detail panel: "Downloading 3.1 of 7.4 MB". */
@Composable
private fun jobDetail(job: AddonJob): String = when (job.state) {
    AddonJob.State.DOWNLOADING -> job.total?.let { stringResource(R.string.fw_addon_job_downloading_of, megabytes(job.bytes), megabytes(it)) }
        ?: stringResource(R.string.fw_addon_job_downloading, megabytes(job.bytes))
    else -> jobLabel(job)
}

private fun megabytes(bytes: Long) = String.format(java.util.Locale.ROOT, "%.1f", bytes / 1_048_576.0)

/** The addon's own icon from its source; falls back to the Forever/Classic mark. Corners are 6.dp. */
/** The source's logo over a neutral addon mark, which stays when there is no logo or it can't load (offline). */
@Composable
private fun AddonIcon(listing: AddonListing, size: Int) {
    Box(Modifier.size(size.dp).clip(Fw.CardShape).background(Fw.Raised), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Extension, contentDescription = null, tint = Fw.Muted, modifier = Modifier.size((size * 0.5f).dp))
        ArtImage(listing.remote.iconUrl, Modifier.fillMaxSize(), keepOnDisk = false)
    }
}

@Composable
private fun Facts(rows: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { (label, value) ->
                    Text("$label · $value", style = Fw.Data, modifier = Modifier.weight(1f))
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val textStyle = Fw.Text.copy(fontSize = 13.sp, lineHeight = 18.sp, color = Fw.Bone)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier
            .height(40.dp)
            .fwFocus(interaction, Fw.Shape, lift = false)
            .background(Fw.Raised, Fw.Shape)
            .border(1.dp, Color(0xFF2E4351), Fw.Shape),
        singleLine = true,
        textStyle = textStyle,
        cursorBrush = SolidColor(Fw.Accent),
        interactionSource = interaction,
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = Fw.Muted, modifier = Modifier.size(16.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(hint, style = textStyle.copy(color = Fw.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            }
        },
    )
}

@Composable
private fun searchHint(version: GameVersion) = stringResource(R.string.fw_search_version_addons, version.displayName)

@Composable
fun flavorLabel(flavor: AddonFlavor, version: GameVersion = GameVersion.FOREVER) = when {
    version == GameVersion.FOREVER -> when (flavor) {
        AddonFlavor.MAIN -> stringResource(R.string.fw_addon_for_forever)
        AddonFlavor.FALLBACK -> stringResource(R.string.fw_addon_for_classic)
        AddonFlavor.OTHER -> stringResource(R.string.fw_addon_version_unknown_forever)
    }
    flavor == AddonFlavor.OTHER -> stringResource(R.string.fw_addon_version_unknown, version.displayName)
    else -> stringResource(R.string.fw_addon_for_version, version.displayName)
}

@Composable
private fun categoryLabel(category: AddonCategory): String = stringResource(when (category) {
    AddonCategory.QUESTS -> R.string.fw_category_quests
    AddonCategory.MAP -> R.string.fw_category_map
    AddonCategory.RAIDS -> R.string.fw_category_raids
    AddonCategory.COMBAT -> R.string.fw_category_combat
    AddonCategory.UNIT_FRAMES -> R.string.fw_category_unit_frames
    AddonCategory.ACTION_BARS -> R.string.fw_category_action_bars
    AddonCategory.BUFFS -> R.string.fw_category_buffs
    AddonCategory.BAGS -> R.string.fw_category_bags
    AddonCategory.AUCTION -> R.string.fw_category_auction
    AddonCategory.PROFESSIONS -> R.string.fw_category_professions
    AddonCategory.CHAT -> R.string.fw_category_chat
    AddonCategory.TOOLTIPS -> R.string.fw_category_tooltips
    AddonCategory.INTERFACE -> R.string.fw_category_interface
    AddonCategory.CLASS -> R.string.fw_category_class
    AddonCategory.PVP -> R.string.fw_category_pvp
    AddonCategory.PETS -> R.string.fw_category_pets
    AddonCategory.LIBRARIES -> R.string.fw_category_libraries
    AddonCategory.OTHER -> R.string.fw_category_other
})

private fun sourceName(id: String, localSource: String) = when (id) {
    "curseforge" -> "CurseForge"
    "github" -> "GitHub"
    "local" -> localSource
    else -> id
}

internal fun addonsControllerFor(root: String, product: app.gamenative.wow.product.WowProduct?, scope: kotlinx.coroutines.CoroutineScope, context: android.content.Context): AddonsController? =
    product?.let { AddonsController(File(root), it, scope, context) }
