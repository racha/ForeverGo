package app.gamenative.wow.ui

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.gamenative.R
import app.gamenative.PluviaApp
import app.gamenative.events.AndroidEvent
import app.gamenative.ui.screen.wow.BattleNetSignIn
import app.gamenative.ui.screen.wow.GamePath
import app.gamenative.ui.screen.wow.GpuProfile
import app.gamenative.ui.screen.wow.StorageAccessDeniedException
import app.gamenative.ui.screen.wow.WoWLauncherState
import app.gamenative.ui.screen.wow.WowClientDownloader
import app.gamenative.ui.screen.wow.configPortal
import app.gamenative.ui.screen.wow.configTextLocale
import app.gamenative.ui.screen.wow.fitScreenSizeToWindow
import app.gamenative.ui.screen.wow.installLocale
import app.gamenative.wow.install.GameData
import app.gamenative.wow.install.GameInstaller
import app.gamenative.wow.install.GameTransfer
import app.gamenative.wow.install.GameTransferController
import app.gamenative.wow.install.TransferState
import app.gamenative.wow.debug.DebugLog
import app.gamenative.wow.install.DownloadSpeed
import app.gamenative.wow.install.InstallProgress
import app.gamenative.wow.install.InstallRequest
import app.gamenative.ui.screen.wow.isPermissionDenied
import app.gamenative.ui.screen.wow.prepareLaunch
import app.gamenative.utils.AppUpdater
import app.gamenative.utils.StorageUtils
import app.gamenative.wow.product.GameInstall
import app.gamenative.wow.product.InstallScanner
import app.gamenative.wow.product.GameVersion
import app.gamenative.wow.product.GameRegions
import app.gamenative.wow.product.RenderSizes
import app.gamenative.wow.FrameGeneration
import app.gamenative.wow.GameGraphicsPresets
import app.gamenative.wow.GraphicsDrivers
import app.gamenative.wow.GraphicsPreset
import app.gamenative.wow.GraphicsRecovery
import app.gamenative.wow.GraphicsTuning
import app.gamenative.wow.GraphicsWrapper
import app.gamenative.wow.RecoveryChoice
import app.gamenative.wow.RecoveryPrompt
import app.gamenative.wow.WrapperSettings
import app.gamenative.wow.allowsFrameGeneration
import app.gamenative.wow.resolveWrapper
import app.gamenative.wow.product.InstallRegistry
import app.gamenative.wow.product.ProductConverter
import app.gamenative.wow.product.WowProduct
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import app.gamenative.wow.product.DeviceClock

/**
 * Launch, game-update and app-update state for the active install. The logic is moved from upstream's
 * `WoWForeverScreen` with its behavior kept: auto-launch on start when everything is ready, an outdated
 * game blocks Play with "Update" / "Launch anyway", and login.txt is wiped on resume and force-close.
 */
class LauncherController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onPreparation: (String?, Float) -> Unit = { _, _ -> },
    private val onLaunch: (appId: String) -> Unit,
) {
    val registry = InstallRegistry(context)
    internal val gpu by lazy { GpuProfile.detect(context) }

    val version = GameVersion.FOREVER

    var gamePath by mutableStateOf(registry.active()?.root ?: GamePath.load(context))
        private set
    var files by mutableStateOf(GamePath.Status())
        private set
    var hasSavedLogin by mutableStateOf(BattleNetSignIn.load(context) != null)
        private set

    var isLaunching by mutableStateOf(false)
        private set
    var statusText by mutableStateOf(READY)
        private set
    var errorMessage by mutableStateOf<String?>(null)
    var needsStoragePermission by mutableStateOf(false)

    var versionStatus by mutableStateOf<WowClientDownloader.VersionCheckResult?>(null)
        private set
    var isCheckingVersion by mutableStateOf(false)
        private set

    /** False until the first version check has finished (successfully or not). */
    var versionChecked by mutableStateOf(false)
        private set
    var isUpdating by mutableStateOf(false)
        private set
    var updateStatusText by mutableStateOf("")
        private set

    var appUpdate by mutableStateOf<AppUpdater.Release?>(null)
        private set
    var appUpdateCheckFailed by mutableStateOf(false)
        private set
    var isDownloadingAppUpdate by mutableStateOf(false)
        private set
    var appUpdateProgress by mutableFloatStateOf(0f)
        private set

    /** Why the last app update download failed, until the player retries or closes it. */
    var appUpdateError by mutableStateOf<String?>(null)
    var downloadedApk by mutableStateOf<File?>(null)
        private set
    var needsInstallPermission by mutableStateOf(false)

    /** Ask before trying an unsupported GPU or an older Android version on Mali. */
    var unsupportedDeviceWarning by mutableStateOf(false)

    /** Shown once before the first launch so the player can pick a device-appropriate in-game preset. */
    var showPresetPrompt by mutableStateOf(false)

    /** Set when Play is pressed on a device on for so long that the game's clock stops: how many days it's been on. */
    var restartWarningDays by mutableStateOf<Long?>(null)
    private val supportedGpu get() = gpu.supported

    /** Set when the app kept ending unexpectedly soon after the game started; the game then waits for Play. */
    internal var graphicsRecovery by mutableStateOf<RecoveryPrompt?>(null)
        private set

    /** The switch to the launch version is running; [convertProgress] and [convertSpeed] follow it. */
    var isConverting by mutableStateOf(false)
        private set
    var convertProgress by mutableStateOf<InstallProgress?>(null)
        private set
    var convertSpeed by mutableStateOf<Long?>(null)
        private set

    /** The "switch to WoW Forever" prompt was answered with Later; it comes back the next time the app opens. */
    var switchPromptDismissed by mutableStateOf(false)

    /** Launch-version product is live and this install only has the beta. */
    var canConvertToLaunch by mutableStateOf(false)
        private set

    var isClearingData by mutableStateOf(false)
        private set

    /** A copy to another storage runs. Follows [GameTransferController], which Compose can't observe by itself. */
    private var isTransferring by mutableStateOf(GameTransferController.isRunning)

    /** A copy that isn't in use is being deleted. */
    var isDeletingCopy by mutableStateOf(false)
        private set

    private var launchJob: Job? = null
    private var resumeJob: Job? = null
    private var loginWipe: Job? = null
    // A canceled preparation may still be finishing a blocking file operation.
    private val launchPreparationLock = Mutex()
    private var pendingInstallPermission = false

    val filesMissing get() = !(files.dataExists && files.buildInfoExists)
    val canPlay get() = !busy && !filesMissing && !files.isWrongGame
    val busy get() = isLaunching || isUpdating || isClearingData || isTransferring || isDeletingCopy

    /** Deletes the world data so the game downloads it again. The caller has checked the game and downloads are stopped. */
    fun clearGameData() {
        if (busy || PluviaApp.xEnvironment != null) return
        isClearingData = true
        errorMessage = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { GameData.clear(File(gamePath)) }
                checkFiles()
            } catch (e: Exception) {
                Timber.e(e, "Error clearing game data")
                if (e.isPermissionDenied()) needsStoragePermission = true
                errorMessage = context.getString(R.string.fw_error_clear_data, e.message)
            } finally {
                isClearingData = false
            }
        }
    }

    /** Deletes a copy in app storage, which a file manager can't reach. Never the one in use, and nothing outside the app's own folders. */
    fun deleteCopy(root: String) {
        val folder = File(root).canonicalFile
        val inUse = listOfNotNull(gamePath, registry.active()?.root).any { File(it).canonicalFile.startsWith(folder) }
        val deletable = InstallScanner.appRoots(context).any { folder != it.canonicalFile && folder.startsWith(it.canonicalFile) }
        if (busy || inUse || !deletable || !GameTransfer.isGameFolder(folder) || PluviaApp.xEnvironment != null) return
        isDeletingCopy = true
        errorMessage = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { GameTransfer.discard(folder) }
                registry.remove(root)
            } catch (e: Exception) {
                Timber.e(e, "Error deleting a game copy")
                errorMessage = context.getString(R.string.fw_storage_delete_failed, e.message)
            } finally {
                isDeletingCopy = false
            }
        }
    }

    private fun onTransfer(state: TransferState) {
        val running = state is TransferState.Running
        if (running || isTransferring) statusText = if (running) context.getString(R.string.fw_storage_copying) else READY
        isTransferring = running
        if (state is TransferState.Done && GameTransferController.claim(state)) selectInstall(state.install)
    }

    fun checkFiles(): Boolean {
        files = GamePath.status(context, gamePath)
        if (files.isWrongGame) errorMessage = context.getString(R.string.fw_error_wrong_game, files.productCode, version.displayName)
        return files.isReady
    }

    /** Wipes login.txt off the main thread. A launch waits for it, or a late wipe could take the file that launch has just written. */
    private fun wipeLoginFile() {
        val root = File(gamePath)
        val previous = loginWipe
        loginWipe = scope.launch(Dispatchers.IO) {
            previous?.join()
            BattleNetSignIn.removeLoginFile(root)
        }
    }

    private suspend fun checkFilesAsync(path: String = gamePath): Boolean {
        val status = withContext(Dispatchers.IO) { GamePath.status(context, path) }
        if (path != gamePath) return files.isReady
        files = status
        if (status.isWrongGame) errorMessage = context.getString(R.string.fw_error_wrong_game, status.productCode, version.displayName)
        return status.isReady
    }

    fun refresh() {
        checkFiles()
        checkVersionStatus()
        checkAppUpdate()
    }

    fun selectInstall(install: GameInstall) {
        registry.add(install)
        registry.setActive(install.root)
        useGameRoot(install.root)
    }

    /** Points the launcher at a game root picked by the user (folder picker or scan). */
    fun useGameRoot(root: String) {
        errorMessage = null
        gamePath = root
        GamePath.save(context, root)
        versionStatus = null
        val ok = checkFiles()
        files.product?.let { registry.add(GameInstall(root, it, versionStatus?.localVersion.orEmpty())) }
        registry.setActive(root)
        if (!files.hasStorageAccess) needsStoragePermission = true else if (ok) checkVersionStatus()
    }

    fun onLoginSaved(login: BattleNetSignIn.Login) {
        if (BattleNetSignIn.save(context, login)) {
            hasSavedLogin = true
        } else {
            errorMessage = context.getString(R.string.fw_error_save_login)
        }
    }

    fun forgetLogin() {
        BattleNetSignIn.forget(context)
        BattleNetSignIn.removeLoginFile(File(gamePath))
        app.gamenative.ui.screen.wow.auth.BattleNetBrowserLogin.signOut()
        hasSavedLogin = false
    }

    private suspend fun fetchVersionStatus() {
        isCheckingVersion = true
        val product = files.product
        val region = GameRegions.chosen
        val status = withContext(Dispatchers.IO) { WowClientDownloader.checkVersion(File(gamePath), product) }
        // A check for a region the player has since switched away from is stale; the switch started a new one.
        if (region != GameRegions.chosen) return
        versionStatus = status
        canConvertToLaunch = product == WowProduct.BETA &&
            withContext(Dispatchers.IO) { runCatching { WowClientDownloader.isProductLive(WowProduct.FOREVER) }.getOrDefault(false) }
        isCheckingVersion = false
        versionChecked = true
    }

    fun checkVersionStatus() {
        if (!File(gamePath, WowClientDownloader.BUILD_INFO).exists()) return
        scope.launch { fetchVersionStatus() }
    }

    private suspend fun fetchAppUpdate(): AppUpdater.Release? = AppUpdater.check().also {
        appUpdate = it
        appUpdateCheckFailed = AppUpdater.lastCheckFailed
    }

    fun checkAppUpdate() {
        scope.launch { fetchAppUpdate() }
    }

    fun applyGraphicsPreset(preset: GraphicsPreset, thenLaunch: Boolean = false, onDone: (Boolean) -> Unit = {}) {
        val root = gamePath.takeIf { it.isNotBlank() }?.let(::File)
        val product = files.product
        scope.launch {
            val wroteConfig = withContext(Dispatchers.IO) {
                GameGraphicsPresets.apply(context, root, product, preset)
            }
            onDone(wroteConfig)
            if (thenLaunch) launchGame(confirmedUnsupported = true, confirmedPreset = true)
        }
    }

    fun skipGraphicsPresetAndLaunch() {
        GameGraphicsPresets.markPromptSeen(context)
        launchGame(confirmedUnsupported = true, confirmedPreset = true)
    }

    fun launchGame(
        confirmedUnsupported: Boolean = false,
        confirmedPreset: Boolean = false,
        confirmedRestart: Boolean = false,
    ) {
        val product = files.product
        if (isLaunching || product == null) return
        if (GameTransferController.isRunning) return onPreparation(null, -1f)
        if (!supportedGpu && !confirmedUnsupported) {
            onPreparation(null, -1f)
            unsupportedDeviceWarning = true
            return
        }
        val root = gamePath.takeIf { it.isNotBlank() }?.let(::File)
        if (!confirmedPreset && GameGraphicsPresets.shouldPromptOnLaunch(context, root, product)) {
            onPreparation(null, -1f)
            PluviaApp.events.emit(AndroidEvent.ClearBootingSplash)
            showPresetPrompt = true
            return
        }
        if (!confirmedRestart && DeviceClock.needsRestart(SystemClock.elapsedRealtime())) {
            onPreparation(null, -1f)
            restartWarningDays = DeviceClock.days(SystemClock.elapsedRealtime())
            return
        }
        if (!files.hasStorageAccess) {
            onPreparation(null, -1f)
            needsStoragePermission = true
            return
        }
        isLaunching = true
        errorMessage = null
        statusText = context.getString(R.string.fw_preparing_components)
        onPreparation(statusText, -1f)
        launchJob = scope.launch {
            val preparationJob = coroutineContext.job
            try {
                loginWipe?.join()
                val screenSize = fitScreenSizeToWindow(context, gpu.screenSize)
                val (containerId, setup) = withContext(Dispatchers.IO) {
                    launchPreparationLock.withLock {
                        val id = prepareLaunch(context, File(gamePath), product, gpu, screenSize) { message, fraction ->
                            preparationJob.ensureActive()
                            scope.launch(Dispatchers.Main) {
                                if (preparationJob.isActive) {
                                    statusText = message
                                    onPreparation(message, fraction)
                                }
                            }
                        }
                        id to GraphicsRecovery.capture(context, gpu, id)
                    }
                }
                statusText = context.getString(R.string.fw_booting_game)
                GraphicsRecovery.handOff(setup)
                onLaunch(containerId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: StorageAccessDeniedException) {
                resetLaunch()
                needsStoragePermission = true
            } catch (e: Exception) {
                Timber.e(e, "Error launching WoW Forever")
                errorMessage = e.message ?: context.getString(R.string.fw_launch_failed)
                statusText = context.getString(R.string.fw_launch_failed)
                isLaunching = false
            } finally {
                if (preparationJob.isActive) onPreparation(null, -1f)
            }
        }
    }

    fun resetLaunch() {
        launchJob?.cancel()
        launchJob = null
        onPreparation(null, -1f)
        isLaunching = false
        statusText = READY
    }

    fun performUpdate() {
        val target = versionStatus ?: return
        val product = files.product ?: return
        if (busy) return
        if (!files.hasStorageAccess) {
            needsStoragePermission = true
            return
        }
        isUpdating = true
        updateStatusText = context.getString(R.string.fw_connecting_blizzard)
        errorMessage = null
        scope.launch {
            try {
                // The full installer, not upstream's binaries-only updater: patches also change the
                // client's .dat/.pak/.bin files (see the installer spike notes).
                val root = File(gamePath)
                GameInstaller().run(InstallRequest(root, product, installLocale(root, product))) { p ->
                    scope.launch(Dispatchers.Main) {
                        updateStatusText = when (p.phase) {
                            InstallProgress.Phase.RESOLVING -> context.getString(R.string.fw_reading_build, target.remoteVersion)
                            InstallProgress.Phase.DOWNLOADING -> p.fraction?.let { context.getString(R.string.fw_updating_game_progress, (it * 100).toInt()) } ?: context.getString(R.string.fw_updating_game)
                            else -> context.getString(R.string.fw_finishing_update)
                        }
                    }
                }
                checkFiles()
                versionStatus = versionStatus?.copy(isOutdated = false, localVersion = target.remoteVersion)
                isUpdating = false
                launchGame()
            } catch (e: Exception) {
                Timber.e(e, "Error updating game")
                if (e.isPermissionDenied()) needsStoragePermission = true
                errorMessage = context.getString(R.string.fw_update_failed, e.message)
                isUpdating = false
            }
        }
    }

    /** The language the install has now, from its `.build.info`, for Settings to show (#63). */
    fun installedLanguage(): String? = files.product?.let { installLocale(File(gamePath), it) }

    /**
     * Downloads the language picked in Settings with a repair, which also moves the install's language tag; the
     * game's text and audio follow it at the next start (#63). Doesn't start the game.
     */
    fun downloadLanguage() {
        val product = files.product ?: return
        if (busy) return
        if (!files.hasStorageAccess) {
            needsStoragePermission = true
            return
        }
        isUpdating = true
        updateStatusText = context.getString(R.string.fw_connecting_blizzard)
        errorMessage = null
        scope.launch {
            try {
                val root = File(gamePath)
                GameInstaller().run(InstallRequest(root, product, installLocale(root, product))) { p ->
                    scope.launch(Dispatchers.Main) {
                        updateStatusText = when (p.phase) {
                            InstallProgress.Phase.DOWNLOADING -> p.fraction?.let { context.getString(R.string.fw_downloading_language_progress, (it * 100).toInt()) }
                                ?: context.getString(R.string.fw_downloading_language)
                            InstallProgress.Phase.RESOLVING -> context.getString(R.string.fw_connecting_blizzard)
                            else -> context.getString(R.string.fw_finishing_update)
                        }
                    }
                }
                checkFiles()
                isUpdating = false
                checkVersionStatus()
            } catch (e: Exception) {
                Timber.e(e, "Error downloading the game language")
                if (e.isPermissionDenied()) needsStoragePermission = true
                errorMessage = context.getString(R.string.fw_update_failed, e.message)
                isUpdating = false
            }
        }
    }

    /** Adds the launch product to a beta install, reusing its Data/, then downloads the launch client. */
    fun convertToLaunch() {
        if (busy || files.product != WowProduct.BETA) return
        isUpdating = true
        updateStatusText = context.getString(R.string.fw_switching_release)
        errorMessage = null
        isConverting = true
        convertProgress = null
        convertSpeed = null
        val speed = DownloadSpeed()
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val root = File(gamePath)
                    ProductConverter.applyLocal(root, WowProduct.BETA, WowProduct.FOREVER)
                    // The installer always asks the patch service for the launch build (and its KeyRing), so
                    // offline it fails cleanly instead of reusing the beta build keys cloned into the new row.
                    GameInstaller().run(InstallRequest(root, WowProduct.FOREVER, installLocale(root, WowProduct.BETA))) { p ->
                        val bytesPerSecond = speed.add(p.fetchedBytes, System.nanoTime() / 1_000_000)
                        scope.launch(Dispatchers.Main) {
                            convertProgress = p
                            if (bytesPerSecond != null) convertSpeed = bytesPerSecond
                        }
                    }
                }
                canConvertToLaunch = false
                isUpdating = false
                isConverting = false
                convertProgress = null
                useGameRoot(gamePath)
            } catch (e: Exception) {
                Timber.e(e, "Error converting to launch product")
                if (e.isPermissionDenied()) needsStoragePermission = true
                errorMessage = context.getString(R.string.fw_switch_release_failed, e.message)
                isUpdating = false
                isConverting = false
                convertProgress = null
            }
        }
    }

    fun performAppUpdate() {
        val target = appUpdate ?: return
        if (isDownloadingAppUpdate) return
        downloadedApk?.takeIf { it.exists() && it.length() == target.sizeBytes }?.let {
            installOrRequestPermission(it)
            return
        }
        isDownloadingAppUpdate = true
        appUpdateProgress = 0f
        appUpdateError = null
        scope.launch {
            try {
                val apk = AppUpdater.download(context, target) { appUpdateProgress = it }
                downloadedApk = apk
                isDownloadingAppUpdate = false
                installOrRequestPermission(apk)
            } catch (e: Exception) {
                Timber.e(e, "Error downloading app update")
                appUpdateError = e.message ?: context.getString(R.string.fw_unknown_error)
                isDownloadingAppUpdate = false
            }
        }
    }

    private fun installOrRequestPermission(apk: File) {
        if (AppUpdater.canInstall(context)) {
            AppUpdater.install(context, apk)
        } else {
            pendingInstallPermission = true
            needsInstallPermission = true
        }
    }

    fun openInstallPermissionSettings() {
        needsInstallPermission = false
        pendingInstallPermission = true
        AppUpdater.openInstallPermissionSettings(context)
    }

    fun openStorageSettings() {
        needsStoragePermission = false
        StorageUtils.requestManageExternalStoragePermission(context)
    }

    fun onResume() {
        // An install may have finished in the background service while another screen was showing.
        registry.active()?.root?.takeIf { it != gamePath && !files.isReady }?.let { useGameRoot(it) }
        isLaunching = false
        statusText = READY
        val path = gamePath
        val pendingApk = downloadedApk
        // Read now: start() clears it while the files are read, and has then started both checks itself.
        val checkUpdates = !WoWLauncherState.shouldAutoLaunch
        wipeLoginFile()
        resumeJob?.cancel()
        resumeJob = scope.launch {
            val (status, apkReady) = withContext(Dispatchers.IO) {
                val s = GamePath.status(context, path)
                val apkOk = pendingInstallPermission && pendingApk != null && pendingApk.exists()
                s to apkOk
            }
            if (path == gamePath) {
                files = status
                if (status.isWrongGame) errorMessage = context.getString(R.string.fw_error_wrong_game, status.productCode, version.displayName)
            }
            if (versionStatus == null && checkUpdates) checkVersionStatus()
            if (appUpdate == null && checkUpdates) checkAppUpdate()
            if (apkReady && pendingInstallPermission && AppUpdater.canInstall(context)) {
                pendingInstallPermission = false
                pendingApk?.let { AppUpdater.install(context, it) }
            }
        }
    }

    fun onPause() {
        launchJob?.cancel()
        launchJob = null
        resumeJob?.cancel()
        resumeJob = null
        onPreparation(null, -1f)
    }

    fun onGameEnded() {
        resetLaunch()
        wipeLoginFile()
    }

    /** Upstream's start-up sequence: auto-launch only when files, login, game and app are all current. */
    suspend fun start() = coroutineScope {
        val ready = checkFilesAsync()
        if (!files.hasStorageAccess && (files.dataExists || files.buildInfoExists)) needsStoragePermission = true
        when {
            // Show Settings immediately, even offline, after a manual choice, repeated early exits or on an experimental GPU.
            !ready || !hasSavedLogin || graphicsRecovery != null ||
                keepLauncherOpen(gpu, WrapperSettings.chosen(context), GraphicsDrivers.chosen(context), GraphicsTuning.snapshot(context).isNotEmpty()) -> {
                WoWLauncherState.shouldAutoLaunch = false
                PluviaApp.events.emit(AndroidEvent.ClearBootingSplash)
                if (ready) {
                    checkVersionStatus()
                    checkAppUpdate()
                }
            }
            !WoWLauncherState.shouldAutoLaunch -> {
                checkVersionStatus()
                checkAppUpdate()
            }
            else -> {
                val updateJob = async { fetchAppUpdate() }
                fetchVersionStatus()
                val update = updateJob.await()
                val autoLaunch = WoWLauncherState.shouldAutoLaunch
                WoWLauncherState.shouldAutoLaunch = false
                if (autoLaunch && shouldAutoLaunch(versionStatus?.isOutdated == true, update != null, canConvertToLaunch, supportedGpu, DebugLog.isEnabled(context))) {
                    launchGame()
                } else {
                    PluviaApp.events.emit(AndroidEvent.ClearBootingSplash)
                }
            }
        }
    }

    // Read the install before the first frame, so screens built from this state never start out empty.
    init {
        if (GraphicsDrivers.chosen(context) != null) WrapperSettings.clearUnconfirmedDriver(context, gpu)
        graphicsRecovery = GraphicsRecovery.review(context) { gpu }
        checkFiles()
        scope.launch { GameTransferController.state.collect(::onTransfer) }
    }

    /** The answer to [graphicsRecovery]. The game doesn't start by itself afterwards. */
    internal fun recoverGraphics(choice: RecoveryChoice) {
        val prompt = graphicsRecovery ?: return
        // The last working driver can have gone since the question was put; ask again without it.
        graphicsRecovery = if (GraphicsRecovery.apply(context, gpu, choice)) null else prompt.copy(restore = null)
    }

    /** Settings, Share debug report: this launcher's state as "label: value" lines. */
    fun debugSummary(): List<String> = listOf(
        "GPU profile: ${gpu.edition}, ${gpu.screenSize}",
        "Graphics wrapper: ${WrapperSettings.chosen(context)} (${resolveWrapper(gpu, WrapperSettings.chosen(context))})",
        "Graphics driver: ${GraphicsDrivers.chosen(context) ?: "automatic (${GraphicsDrivers.applyTo(GraphicsDrivers.driversDir(context), gpu, null).driver})"}",
        "GPU renderer: ${runCatching { com.winlator.core.GPUInformation.getRenderer(context) }.getOrNull() ?: "unknown"}",
        "Game version: ${files.product?.displayName ?: version.displayName}",
        "Region: ${GameRegions.chosen?.label ?: "not chosen (default)"}",
        "Resolution: ${RenderSizes.selected.label}",
        "Frame generation: dll ${if (FrameGeneration.hasDll(context)) "added" else "not added"}, ${if (allowsFrameGeneration(gpu) && FrameGeneration.isEnabled(context)) "on" else "off"}",
        "Game folder: $gamePath",
        "Installed: ${files.product?.displayName ?: "none"} ${versionStatus?.localVersion.orEmpty()}",
        "Live version: ${versionStatus?.remoteVersion ?: "unknown"}",
        "Saved login: ${if (hasSavedLogin) "yes" else "no"}",
        "Game text language: ${gameTextLanguage() ?: "not set"}",
        "Time since boot: ${DeviceClock.days(SystemClock.elapsedRealtime())} days",
    )

    private fun gameTextLanguage(): String? = configLines()?.let(::configTextLocale)

    /** The login portal in the game's Config.wtf, which it keeps using until a region is picked in Settings. */
    fun gamePortal(): String? = configLines()?.let(::configPortal)

    private fun configLines(): List<String>? =
        gameFolder()?.let { File(it, "WTF/Config.wtf") }?.takeIf { it.isFile }?.let { runCatching { it.readLines() }.getOrNull() }

    /** The product folder holding the game's own Logs and Errors. */
    fun gameFolder(): File? = files.product?.let { File(gamePath, it.flavorDir) }

    /** Values the debug report must never contain. */
    fun debugSecrets(): List<String> = BattleNetSignIn.load(context)?.let { listOf(it.email, it.password) }.orEmpty()

    private companion object {
        const val READY = "Ready to launch"
    }

}

/** Any manual graphics choice, [tuned] for the Advanced options, keeps the launcher open so it can be undone. */
internal fun keepLauncherOpen(gpu: GpuProfile, wrapper: GraphicsWrapper, driver: String?, tuned: Boolean = false): Boolean =
    !gpu.isAdreno || wrapper != GraphicsWrapper.AUTO || driver != null || tuned

/**
 * Whether the app starts the game by itself on opening: not when the game or the app needs an update,
 * when a beta install should switch to WoW Forever first, or on a device the game can't run on.
 */
internal fun shouldAutoLaunch(gameOutdated: Boolean, appUpdate: Boolean, switchToLaunch: Boolean, supportedGpu: Boolean, debugLogging: Boolean = false): Boolean =
    !gameOutdated && !appUpdate && !switchToLaunch && supportedGpu && !debugLogging
