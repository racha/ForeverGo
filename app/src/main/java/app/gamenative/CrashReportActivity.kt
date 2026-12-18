package app.gamenative

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/**
 * Isolated crash report viewer running in `android:process=":crash"`.
 * Uses plain Android views (no Compose, Hilt, or native libraries) so players can copy or share
 * a redacted crash report even when the main process crashes on startup before reaching Settings.
 */
class CrashReportActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val report = loadReport(this, intent)
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_BG)
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        root.setOnApplyWindowInsetsListener { view, insets ->
            val padH = dp(20)
            val padV = dp(16)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(padH + bars.left, padV + bars.top, padH + bars.right, padV + bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(
                    padH + insets.systemWindowInsetLeft,
                    padV + insets.systemWindowInsetTop,
                    padH + insets.systemWindowInsetRight,
                    padV + insets.systemWindowInsetBottom,
                )
            }
            insets
        }

        val title = TextView(this).apply {
            text = getString(R.string.fw_crash_title)
            setTextColor(COLOR_TITLE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = getString(R.string.fw_crash_subtitle)
            setTextColor(COLOR_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(4), 0, dp(12))
        }
        root.addView(subtitle)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            setPadding(0, 0, 0, dp(12))
        }
        lateinit var copyBtn: Button
        copyBtn = actionButton(getString(R.string.fw_crash_copy), primary = true, dp = ::dp) {
            val clipboard = getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText("ForeverGo crash report", report))
            copyBtn.text = getString(R.string.fw_crash_copied)
        }
        actions.addView(copyBtn)
        actions.addView(spacer(dp(10)))
        actions.addView(actionButton(getString(R.string.fw_crash_share), primary = false, dp = ::dp) {
            val shareText = if (report.length > MAX_SHARE_CHARS) report.take(MAX_SHARE_CHARS) + "\n... (truncated)" else report
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "ForeverGo crash report")
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            runCatching { startActivity(Intent.createChooser(send, getString(R.string.fw_crash_share))) }
        })
        actions.addView(spacer(dp(10)))
        actions.addView(actionButton(getString(R.string.fw_close), primary = false, dp = ::dp) {
            finish()
        })
        root.addView(actions)

        val cardBg = GradientDrawable().apply {
            setColor(COLOR_SURFACE)
            setStroke(dp(1), COLOR_BORDER)
            cornerRadius = dp(8).toFloat()
        }
        val scroll = ScrollView(this).apply {
            background = cardBg
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
        }
        val body = TextView(this).apply {
            text = report
            setTextColor(COLOR_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        scroll.addView(body)
        root.addView(scroll)

        setContentView(root)
    }

    private fun actionButton(label: String, primary: Boolean, dp: (Int) -> Int, onClick: () -> Unit): Button {
        val bg = GradientDrawable().apply {
            setColor(if (primary) COLOR_ACCENT else COLOR_BUTTON)
            setStroke(dp(1), if (primary) COLOR_ACCENT else COLOR_BORDER)
            cornerRadius = dp(6).toFloat()
        }
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(COLOR_TITLE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            background = bg
            minimumHeight = dp(40)
            minHeight = dp(40)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { onClick() }
        }
    }

    private fun spacer(widthPx: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(widthPx, 1)
    }

    companion object {
        const val EXTRA_REPORT_FILE = "report_file"
        const val EXTRA_REPORT_FALLBACK = "report_fallback"
        private const val MAX_REPORT_BYTES = 128 * 1024
        private const val MAX_SHARE_CHARS = 60_000

        private const val COLOR_BG = 0xFF0E161C.toInt()
        private const val COLOR_SURFACE = 0xFF152029.toInt()
        private const val COLOR_BUTTON = 0xFF1D2C38.toInt()
        private const val COLOR_BORDER = 0xFF2B3E4D.toInt()
        private const val COLOR_ACCENT = 0xFF136F8A.toInt()
        private const val COLOR_TITLE = 0xFFF2F6F9.toInt()
        private const val COLOR_TEXT = 0xFFD4DFE8.toInt()
        private const val COLOR_SECONDARY = 0xFF93A6B5.toInt()

        internal fun allowedCrashDir(context: Context): File =
            File(context.getExternalFilesDir(null) ?: context.filesDir, "crash_logs")

        internal fun loadReport(context: Context, intent: Intent?): String {
            val filePath = intent?.getStringExtra(EXTRA_REPORT_FILE)
            if (!filePath.isNullOrBlank()) {
                val fromFile = runCatching {
                    val base = allowedCrashDir(context).canonicalFile
                    val target = File(filePath).canonicalFile
                    if (target.isFile && target.path.startsWith(base.path + File.separator)) {
                        target.inputStream().use { input ->
                            val buf = ByteArray(MAX_REPORT_BYTES)
                            val n = input.read(buf)
                            if (n > 0) String(buf, 0, n, Charsets.UTF_8) else null
                        }
                    } else null
                }.getOrNull()
                if (!fromFile.isNullOrBlank()) return fromFile
            }
            return intent?.getStringExtra(EXTRA_REPORT_FALLBACK)?.takeIf { it.isNotBlank() }
                ?: "No crash report details available."
        }

        fun buildIntent(context: Context, reportFile: File?, fallbackText: String): Intent =
            Intent(context, CrashReportActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                if (reportFile != null) putExtra(EXTRA_REPORT_FILE, reportFile.absolutePath)
                putExtra(EXTRA_REPORT_FALLBACK, fallbackText.take(16_384))
            }
    }
}
