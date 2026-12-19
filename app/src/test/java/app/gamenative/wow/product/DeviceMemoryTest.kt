package app.gamenative.wow.product

import android.app.Application
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class DeviceMemoryTest {

    @Test
    fun lowRamThresholdCatchesFourAndSixGbDevicesWithoutFlaggingEightGbPlus() {
        val gib = 1024L * 1024L * 1024L
        assertFalse(DeviceMemory.isLowRam(0L))
        assertFalse(DeviceMemory.isLowRam(-1L))
        assertTrue(DeviceMemory.isLowRam((3.3 * gib).toLong()))  // 4 GB tablet/phone (e.g. SM-X210)
        assertTrue(DeviceMemory.isLowRam((5.6 * gib).toLong()))  // 6 GB phone
        assertFalse(DeviceMemory.isLowRam((7.2 * gib).toLong())) // 8 GB phone after kernel carveout
        assertFalse(DeviceMemory.isLowRam((11.2 * gib).toLong()))
        assertFalse(DeviceMemory.isLowRam((15.2 * gib).toLong()))

        assertEquals("3.3", DeviceMemory.displayGb((3.34 * gib).toLong(), Locale.US))
    }

    @Test
    fun dismissWarningPersistsInPreferences() {
        val app = RuntimeEnvironment.getApplication()
        assertFalse(DeviceMemory.warningDismissed(app))
        DeviceMemory.dismissWarning(app)
        assertTrue(DeviceMemory.warningDismissed(app))
    }
}
