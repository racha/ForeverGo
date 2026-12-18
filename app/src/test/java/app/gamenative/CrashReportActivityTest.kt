package app.gamenative

import android.app.Application
import android.content.Intent
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class CrashReportActivityTest {

    @Test
    fun crashHandlerRedactsSecretsAndSavesReadableReport() {
        val app = RuntimeEnvironment.getApplication()
        val handler = CrashHandler(app, null)
        val boom = IllegalStateException("Failed for player@example.com on startup")

        val saved = handler.saveCrashToFile(Thread.currentThread(), boom, includeLogcat = false)
        assertNotNull(saved)
        val (file, text) = saved!!
        assertNotNull(file)
        assertTrue(file!!.isFile)
        assertFalse("Email must be redacted from crash report", text.contains("player@example.com"))
        assertTrue(text.contains("IllegalStateException"))
        assertTrue(text.contains("Page size:"))

        val intent = CrashReportActivity.buildIntent(app, file, "fallback")
        assertEquals(text, CrashReportActivity.loadReport(app, intent))

        // Viewer activity instantiates cleanly without Hilt or Compose.
        val controller = Robolectric.buildActivity(CrashReportActivity::class.java, intent).setup()
        assertNotNull(controller.get().window.decorView)
        controller.destroy()
    }

    @Test
    fun loadReportRejectsPathsOutsideCrashLogsDir() {
        val app = RuntimeEnvironment.getApplication()
        val outside = File(app.cacheDir, "secret.txt").apply { writeText("DO_NOT_READ") }
        val intent = Intent(app, CrashReportActivity::class.java).apply {
            putExtra(CrashReportActivity.EXTRA_REPORT_FILE, outside.absolutePath)
            putExtra(CrashReportActivity.EXTRA_REPORT_FALLBACK, "safe-fallback")
        }
        assertEquals("safe-fallback", CrashReportActivity.loadReport(app, intent))
    }
}
