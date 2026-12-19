package app.gamenative.wow

import android.app.Application
import app.gamenative.ui.screen.wow.GpuProfile
import app.gamenative.wow.product.RenderSize
import app.gamenative.wow.product.RenderSizes
import app.gamenative.wow.product.WowProduct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class GameGraphicsPresetsTest {

    @Test
    fun recommendsMinimumFor8GbOrLessAndNonAdrenoAndLowFor12GbPlusAdreno() {
        val gib = 1024L * 1024L * 1024L
        val adreno740 = GpuProfile.ADRENO_740
        val adreno840 = GpuProfile.ADRENO_840
        val mali = GpuProfile.forRenderer("Mali-G715", 34)
        val powerVr = GpuProfile.forRenderer("PowerVR C-Series CXTP-48-1536 MC1", 37)

        // 12 GB+ Adreno stays on Low (ForeverGo's standard handheld defaults).
        assertEquals(GraphicsPreset.LOW, GameGraphicsPresets.recommended(adreno740, (11.2 * gib).toLong()))
        assertEquals(GraphicsPreset.LOW, GameGraphicsPresets.recommended(adreno840, (15.2 * gib).toLong()))
        // 8 GB, 6 GB, 4 GB Adreno get Minimum optimization.
        assertEquals(GraphicsPreset.MINIMUM, GameGraphicsPresets.recommended(adreno740, (7.5 * gib).toLong()))
        assertEquals(GraphicsPreset.MINIMUM, GameGraphicsPresets.recommended(adreno740, (5.6 * gib).toLong()))
        assertEquals(GraphicsPreset.MINIMUM, GameGraphicsPresets.recommended(adreno740, (3.3 * gib).toLong()))
        // Non-Adreno / experimental GPUs get Minimum even with 16 GB RAM.
        assertEquals(GraphicsPreset.MINIMUM, GameGraphicsPresets.recommended(mali, (11.5 * gib).toLong()))
        assertEquals(GraphicsPreset.MINIMUM, GameGraphicsPresets.recommended(powerVr, (15.2 * gib).toLong()))
    }

    @Test
    fun applyToConfigLinesReplacesGraphicsCvarsAndPreservesEverythingElse() {
        val existing = listOf(
            "SET portal \"EU\"",
            "SET gxApi \"D3D11\"",
            "SET accountList \"!WoW1|\"",
            "SET RenderScale \"1\"",
            "SET graphicsTextureResolution \"2\"",
            "SET worldBaseMip \"0\"",
            "SET Sound_MasterVolume \"0.5\"",
        )
        val updated = GameGraphicsPresets.applyToConfigLines(existing, GraphicsPreset.MINIMUM)

        assertTrue(updated.contains("SET portal \"EU\""))
        assertTrue(updated.contains("SET gxApi \"D3D11\""))
        assertTrue(updated.contains("SET accountList \"!WoW1|\""))
        assertTrue(updated.contains("SET Sound_MasterVolume \"0.5\""))
        assertTrue(updated.contains("SET RenderScale \"0.75\""))
        assertTrue(updated.contains("SET graphicsTextureResolution \"0\""))
        assertTrue(updated.contains("SET worldBaseMip \"2\""))
        // Old graphics values must be replaced, not duplicated.
        assertEquals(1, updated.count { it.startsWith("SET RenderScale ") })
        assertEquals(1, updated.count { it.startsWith("SET worldBaseMip ") })
        assertEquals(1, updated.count { it.startsWith("SET graphicsTextureResolution ") })
    }

    @Test
    fun switchingFromMinimumToLowClearsMinimumOnlyOverrides() {
        val afterMinimum = GameGraphicsPresets.applyToConfigLines(
            listOf("SET portal \"US\""),
            GraphicsPreset.MINIMUM,
        )
        assertTrue(afterMinimum.contains("SET graphicsSSAO \"0\""))
        assertTrue(afterMinimum.contains("SET graphicsViewDistance \"0\""))

        val afterLow = GameGraphicsPresets.applyToConfigLines(afterMinimum, GraphicsPreset.LOW)
        assertTrue(afterLow.contains("SET portal \"US\""))
        assertTrue(afterLow.contains("SET RenderScale \"1\""))
        assertTrue(afterLow.contains("SET farclip \"1200\""))
        assertFalse(afterLow.any { it.startsWith("SET graphicsSSAO ") })
        assertFalse(afterLow.any { it.startsWith("SET graphicsViewDistance ") })
    }

    @Test
    fun pendingPresetAppliesOnceAfterInitialConfigWtfCreationAndLeavesResolutionUntouched() {
        val app = RuntimeEnvironment.getApplication()
        val gameRoot = createTempDirectory("forevergo-preset-test").toFile()
        try {
            val product = WowProduct.FOREVER
            val configWtf = File(gameRoot, "${product.flavorDir}/WTF/Config.wtf")

            RenderSizes.save(app, RenderSize.P900)
            assertTrue(GameGraphicsPresets.shouldPromptOnLaunch(app, gameRoot, product))

            // Before first boot, Config.wtf does not exist: apply() must not create a partial file
            // and must leave the user's Resolution choice untouched.
            assertFalse(GameGraphicsPresets.apply(app, gameRoot, product, GraphicsPreset.MINIMUM))
            assertFalse(configWtf.exists())
            assertEquals(RenderSize.P900, RenderSizes.selected)
            assertTrue(GameGraphicsPresets.promptSeen(app))
            assertEquals(GraphicsPreset.MINIMUM, GameGraphicsPresets.lastApplied(app))

            // Simulate ensureGameConfig() creating the full initial Config.wtf with portal/locale/defaults.
            configWtf.parentFile?.mkdirs()
            configWtf.writeText("SET portal \"EU\"\nSET textLocale \"frFR\"\nSET RenderScale \"1\"\n")

            // applyPendingIfAny() merges the queued preset once and clears pending.
            assertTrue(GameGraphicsPresets.applyPendingIfAny(app, gameRoot, product))
            val lines = configWtf.readLines()
            assertTrue(lines.contains("SET portal \"EU\""))
            assertTrue(lines.contains("SET textLocale \"frFR\""))
            assertTrue(lines.contains("SET RenderScale \"0.75\""))
            assertTrue(lines.contains("SET worldBaseMip \"2\""))

            // Subsequent launches must not overwrite player edits made inside WoW.
            configWtf.writeText("SET portal \"EU\"\nSET RenderScale \"0.9\"\n")
            assertFalse(GameGraphicsPresets.applyPendingIfAny(app, gameRoot, product))
            assertTrue(configWtf.readLines().contains("SET RenderScale \"0.9\""))
        } finally {
            RenderSizes.save(app, RenderSize.DEFAULT)
            gameRoot.deleteRecursively()
        }
    }

    @Test
    fun skipsAutoPromptWhenConfigWtfAlreadyExists() {
        val app = RuntimeEnvironment.getApplication()
        val gameRoot = createTempDirectory("forevergo-preset-existing").toFile()
        try {
            val product = WowProduct.FOREVER
            val configWtf = File(gameRoot, "${product.flavorDir}/WTF/Config.wtf")
            assertTrue(GameGraphicsPresets.shouldPromptOnLaunch(app, gameRoot, product))

            configWtf.parentFile?.mkdirs()
            configWtf.writeText("SET portal \"US\"\n")
            assertFalse(GameGraphicsPresets.shouldPromptOnLaunch(app, gameRoot, product))
        } finally {
            gameRoot.deleteRecursively()
        }
    }

    @Test
    fun promptSeenPersists() {
        val app = RuntimeEnvironment.getApplication()
        assertFalse(GameGraphicsPresets.promptSeen(app))
        GameGraphicsPresets.markPromptSeen(app)
        assertTrue(GameGraphicsPresets.promptSeen(app))
    }
}
