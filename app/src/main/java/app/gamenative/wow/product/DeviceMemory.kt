package app.gamenative.wow.product

import android.app.ActivityManager
import android.content.Context
import java.util.Locale

/**
 * Checks whether the device has less than 8 GB of physical RAM (i.e. 4–6 GB models) so the launcher
 * can warn before Play that Android's low-memory killer may close the game when entering the world.
 * Threshold is 6.5 GiB because 8 GB devices report ~7.1–7.8 GiB usable RAM after kernel/modem carveout.
 */
object DeviceMemory {
    private const val PREFS = "wow_settings"
    private const val KEY_DISMISSED = "low_ram_warning_dismissed"
    private const val GIB = 1024.0 * 1024.0 * 1024.0

    /** Matches GpuProfile's 6 GB tier: catches 4–6 GB devices while never flagging 8 GB+ models. */
    const val LOW_RAM_THRESHOLD_BYTES = 6_979_321_856L // 6.5 GiB

    fun isLowRam(totalMemBytes: Long): Boolean = totalMemBytes in 1L..LOW_RAM_THRESHOLD_BYTES

    fun displayGb(totalMemBytes: Long, locale: Locale = Locale.getDefault()): String =
        String.format(locale, "%.1f", totalMemBytes / GIB)

    fun totalBytes(context: Context): Long = runCatching {
        val am = context.applicationContext.getSystemService(ActivityManager::class.java) ?: return 0L
        ActivityManager.MemoryInfo().also(am::getMemoryInfo).totalMem
    }.getOrDefault(0L)

    fun warningDismissed(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DISMISSED, false)

    fun dismissWarning(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DISMISSED, true).apply()
    }
}
