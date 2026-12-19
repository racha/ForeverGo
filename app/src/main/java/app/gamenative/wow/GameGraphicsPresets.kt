package app.gamenative.wow

import android.app.ActivityManager
import android.content.Context
import app.gamenative.ui.screen.wow.GpuProfile
import app.gamenative.wow.product.WowProduct
import java.io.File

/**
 * One-shot in-game graphics presets applied to WTF/Config.wtf.
 * Leaves ForeverGo's Resolution setting alone and is never re-applied automatically on later launches,
 * so changes the player makes inside WoW or in Settings → Graphics stay intact.
 */
enum class GraphicsPreset(
    val key: String,
    val cvars: Map<String, String>,
) {
    MINIMUM(
        key = "minimum",
        cvars = linkedMapOf(
            "graphicsQuality" to "\"0\"",
            "RAIDgraphicsQuality" to "\"0\"",
            "ResampleQuality" to "\"0\"",
            "RenderScale" to "\"0.75\"",
            "farclip" to "\"600\"",
            "horizonClip" to "\"600\"",
            "RAIDfarclip" to "\"600\"",
            "RAIDhorizonClip" to "\"600\"",
            "graphicsViewDistance" to "\"0\"",
            "graphicsEnvironmentDetail" to "\"0\"",
            "graphicsGroundClutter" to "\"0\"",
            "shadowMode" to "\"0\"",
            "graphicsShadowQuality" to "\"0\"",
            "raidGraphicsShadowQuality" to "\"0\"",
            "entityShadowFadeScale" to "\"0\"",
            "worldBaseMip" to "\"2\"",
            "RAIDworldBaseMip" to "\"2\"",
            "graphicsTextureResolution" to "\"0\"",
            "raidGraphicsTextureResolution" to "\"0\"",
            "componentTextureLevel" to "\"1\"",
            "RAIDcomponentTextureLevel" to "\"1\"",
            "graphicsParticleDensity" to "\"0\"",
            "graphicsSpellDensity" to "\"0\"",
            "graphicsSSAO" to "\"0\"",
            "graphicsLiquidDetail" to "\"0\"",
            "graphicsDepthEffects" to "\"0\"",
            "graphicsComputeEffects" to "\"0\"",
            "graphicsOutlineMode" to "\"0\"",
            "refraction" to "\"0\"",
            "groundEffectDensity" to "\"16\"",
        ),
    ),
    LOW(
        key = "low",
        cvars = linkedMapOf(
            "graphicsQuality" to "\"0\"",
            "RAIDgraphicsQuality" to "\"0\"",
            "ResampleQuality" to "\"0\"",
            "RenderScale" to "\"1\"",
            "farclip" to "\"1200\"",
            "horizonClip" to "\"1200\"",
            "RAIDfarclip" to "\"1200\"",
            "RAIDhorizonClip" to "\"1200\"",
            "shadowMode" to "\"0\"",
            "graphicsShadowQuality" to "\"0\"",
            "raidGraphicsShadowQuality" to "\"0\"",
            "entityShadowFadeScale" to "\"0\"",
            "worldBaseMip" to "\"0\"",
            "RAIDworldBaseMip" to "\"0\"",
            "graphicsTextureResolution" to "\"2\"",
            "raidGraphicsTextureResolution" to "\"2\"",
            "componentTextureLevel" to "\"0\"",
            "RAIDcomponentTextureLevel" to "\"0\"",
            "refraction" to "\"0\"",
            "groundEffectDensity" to "\"16\"",
        ),
    ),
    MEDIUM(
        key = "medium",
        cvars = linkedMapOf(
            "graphicsQuality" to "\"3\"",
            "RAIDgraphicsQuality" to "\"2\"",
            "ResampleQuality" to "\"0\"",
            "RenderScale" to "\"1\"",
            "farclip" to "\"1800\"",
            "horizonClip" to "\"1800\"",
            "RAIDfarclip" to "\"1400\"",
            "RAIDhorizonClip" to "\"1400\"",
            "shadowMode" to "\"1\"",
            "graphicsShadowQuality" to "\"1\"",
            "raidGraphicsShadowQuality" to "\"0\"",
            "entityShadowFadeScale" to "\"0.5\"",
            "worldBaseMip" to "\"0\"",
            "RAIDworldBaseMip" to "\"0\"",
            "graphicsTextureResolution" to "\"2\"",
            "raidGraphicsTextureResolution" to "\"2\"",
            "componentTextureLevel" to "\"0\"",
            "RAIDcomponentTextureLevel" to "\"0\"",
            "refraction" to "\"1\"",
            "groundEffectDensity" to "\"48\"",
        ),
    ),
}

object GameGraphicsPresets {
    private const val PREFS = "wow_settings"
    private const val KEY_PROMPT_SEEN = "graphics_preset_prompt_seen"
    private const val KEY_LAST_PRESET = "graphics_preset_last"
    private const val KEY_PENDING_PRESET = "graphics_preset_pending"

    /** 8.5 GiB: covers 4, 6, and 8 GB devices after kernel/modem carveout; 12 GB+ devices report ~10.8+ GiB. */
    private const val EIGHT_GB_THRESHOLD_BYTES = 9_126_805_504L

    /** All CVar keys managed by any preset, lowercased so switching Minimum -> Low/Medium clears lower-tier overrides. */
    private val ALL_MANAGED_KEYS: Set<String> =
        GraphicsPreset.entries.flatMap { it.cvars.keys }.mapTo(HashSet()) { it.lowercase() }

    /**
     * Recommends [GraphicsPreset.MINIMUM] on <= 8 GB devices or non-Adreno/experimental GPUs,
     * and leaves 12 GB+ Adreno devices on [GraphicsPreset.LOW] (ForeverGo's standard handheld defaults).
     */
    internal fun recommended(gpu: GpuProfile, totalMemBytes: Long): GraphicsPreset {
        val limitedRam = totalMemBytes in 1L..EIGHT_GB_THRESHOLD_BYTES
        return if (limitedRam || !gpu.isAdreno || !gpu.supported) {
            GraphicsPreset.MINIMUM
        } else {
            GraphicsPreset.LOW
        }
    }

    internal fun totalMemoryBytes(context: Context): Long = runCatching {
        val am = context.applicationContext.getSystemService(ActivityManager::class.java) ?: return 0L
        ActivityManager.MemoryInfo().also(am::getMemoryInfo).totalMem
    }.getOrDefault(0L)

    fun promptSeen(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PROMPT_SEEN, false)

    /**
     * Prompts only on a true first launch when `WTF/Config.wtf` does not exist yet, so existing
     * installs with player-tuned settings are never nagged or overwritten on update.
     */
    fun shouldPromptOnLaunch(context: Context, gameRoot: File?, product: WowProduct?): Boolean {
        if (promptSeen(context)) return false
        if (gameRoot != null && product != null && File(gameRoot, "${product.flavorDir}/WTF/Config.wtf").isFile) {
            return false
        }
        return true
    }

    fun markPromptSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_PROMPT_SEEN, true).apply()
    }

    fun lastApplied(context: Context): GraphicsPreset? {
        val key = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LAST_PRESET, null) ?: return null
        return GraphicsPreset.entries.firstOrNull { it.key == key }
    }

    /**
     * Merges [preset]'s CVars into [existing] Config.wtf lines while keeping all unrelated settings
     * (portal, locale, account list, audio, gxApi, keybinds, etc.) untouched.
     * Drops any CVar managed by another preset so switching Minimum -> Low/Medium clears stale overrides.
     */
    internal fun applyToConfigLines(existing: List<String>, preset: GraphicsPreset): List<String> {
        val kept = existing.filterNot { line ->
            val trimmed = line.trim()
            if (!trimmed.startsWith("SET ", ignoreCase = true)) return@filterNot false
            val key = trimmed.substring(4).trimStart().substringBefore(' ').lowercase()
            key in ALL_MANAGED_KEYS
        }
        return kept + preset.cvars.entries.map { (key, value) -> "SET $key $value" }
    }

    /**
     * Writes [preset]'s CVars into WTF/Config.wtf without touching ForeverGo's Resolution setting.
     * If WTF/Config.wtf does not exist yet (brand-new install before first boot), queues the preset
     * so [applyPendingIfAny] merges it right after initial Config.wtf creation without skipping
     * portal/locale/gamepad defaults.
     */
    fun apply(context: Context, gameRoot: File?, product: WowProduct?, preset: GraphicsPreset): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_PROMPT_SEEN, true)
            .putString(KEY_LAST_PRESET, preset.key)
            .apply()
        val configWtf = if (gameRoot != null && product != null) {
            File(gameRoot, "${product.flavorDir}/WTF/Config.wtf")
        } else {
            null
        }
        if (configWtf == null || !configWtf.isFile) {
            prefs.edit().putString(KEY_PENDING_PRESET, preset.key).apply()
            return false
        }
        return writePresetToFile(configWtf, preset).also { wrote ->
            if (wrote) prefs.edit().remove(KEY_PENDING_PRESET).apply()
        }
    }

    /**
     * Consumes and applies a queued preset after initial `WTF/Config.wtf` creation during launch.
     * No-op on subsequent launches so in-game edits remain untouched.
     */
    fun applyPendingIfAny(context: Context, gameRoot: File, product: WowProduct): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = prefs.getString(KEY_PENDING_PRESET, null) ?: return false
        val preset = GraphicsPreset.entries.firstOrNull { it.key == key }
        if (preset == null) {
            prefs.edit().remove(KEY_PENDING_PRESET).apply()
            return false
        }
        val configWtf = File(gameRoot, "${product.flavorDir}/WTF/Config.wtf")
        if (!configWtf.isFile) return false
        return writePresetToFile(configWtf, preset).also { wrote ->
            if (wrote) prefs.edit().remove(KEY_PENDING_PRESET).apply()
        }
    }

    private fun writePresetToFile(configWtf: File, preset: GraphicsPreset): Boolean = runCatching {
        val updated = applyToConfigLines(configWtf.readLines(), preset)
        configWtf.writeText(updated.joinToString("\n") + "\n")
        true
    }.getOrDefault(false)
}
