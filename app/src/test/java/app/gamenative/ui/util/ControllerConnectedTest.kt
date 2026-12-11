package app.gamenative.ui.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerConnectedTest {
    @Test
    fun noDevicesMeansNoController() = assertFalse(anyGameController(intArrayOf()) { true })

    @Test
    fun onlyNonControllersMeansNoController() = assertFalse(anyGameController(intArrayOf(1, 2)) { false })

    @Test
    fun oneControllerAmongDevicesCounts() = assertTrue(anyGameController(intArrayOf(1, 2, 3)) { it == 2 })
}
