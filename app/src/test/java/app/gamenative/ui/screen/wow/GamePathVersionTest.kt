package app.gamenative.ui.screen.wow

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GamePathVersionTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun defaultFolderIsWowForever() {
        assertEquals(File(Environment.getExternalStorageDirectory(), "WoW Forever").absolutePath, GamePath.load(context))
    }

    @Test
    fun savedPathUsesGamePathKey() {
        GamePath.save(context, "/forever")
        assertEquals("/forever", GamePath.load(context))
        assertEquals("/forever", context.getSharedPreferences("wow_forever", Context.MODE_PRIVATE).getString("game_path", null))
    }
}
