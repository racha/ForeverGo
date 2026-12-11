package app.gamenative.wow.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gamenative.R

/**
 * ForeverGo palette from the app icon: Midnight chrome, Ivory text, Forever Blue [Action] only for the
 * action you can take, Forever Gold [Accent] for selection, progress and badges, light gold [Link] for
 * links and the controller focus ring. Status colours ([Ok], [Warn], [Danger]) carry state only.
 */
object Fw {
    val Ground = Color(0xFF101C25)
    val Stone = Color(0xFF16242F)
    val Stone2 = Color(0xFF1C2D39)
    val Rule = Color(0xFF263845)
    val Bone = Color(0xFFFFF2DF)
    val Ash = Color(0xFFBDB09C)
    val Brass = Color(0xFFD9C4A3)
    val BrassInk = Color(0xFF101C25)
    val Gem = Color(0xFFC6AF8D)
    val GemInk = Color(0xFF101C25)

    /** Flat translucent band under text that sits on art. */
    val Scrim = Color(0xD1101C25)
    val Dim = Color(0xB8060C10)
    val Ok = Color(0xFF6CC28F)
    val Warn = Color(0xFFE8A43C)

    val Rail = Color(0xFF0B151C)
    val Raised = Color(0xFF1C2D39)
    val Muted = Color(0xFF938A7B)
    val Action = Color(0xFF016787)
    val OnAction = Color(0xFFFFF2DF)
    val Accent = Color(0xFFC6AF8D)
    val Link = Color(0xFFD9C4A3)
    val Danger = Color(0xFFE8806C)
    val DangerFill = Color(0xFFB5483A)
    val Dialog = Color(0xFF182833)
    val DialogLine = Color(0xFF2C4150)
    val Control = Color(0xFF3F5463)
    val Disabled = Color(0xFF6F7A80)
    val Selected = Color(0xFF0E3442)
    val SelectedLine = Color(0xFF016787)

    val Shape = RoundedCornerShape(4.dp)
    val CardShape = RoundedCornerShape(8.dp)
    val TileShape = RoundedCornerShape(8.dp)
    val SheetShape = RoundedCornerShape(12.dp)
    val Pill = RoundedCornerShape(50)

    @OptIn(ExperimentalTextApi::class)
    private fun variable(res: Int, weight: Int) =
        Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

    private val Manrope = FontFamily(
        variable(R.font.fw_manrope, 300),
        variable(R.font.fw_manrope, 400),
        variable(R.font.fw_manrope, 500),
        variable(R.font.fw_manrope, 600),
        variable(R.font.fw_manrope, 700),
        variable(R.font.fw_manrope, 800),
    )

    val Display = Manrope
    val Body = Manrope

    val Hero = TextStyle(
        fontFamily = Display,
        fontWeight = FontWeight(700),
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.2).sp,
        color = Bone,
    )
    val Title = TextStyle(fontFamily = Display, fontWeight = FontWeight(600), fontSize = 20.sp, lineHeight = 26.sp, color = Bone)
    val Heading = TextStyle(fontFamily = Display, fontWeight = FontWeight(600), fontSize = 15.sp, lineHeight = 20.sp, color = Bone)
    val Text = TextStyle(fontFamily = Body, fontWeight = FontWeight(400), fontSize = 14.sp, lineHeight = 20.sp, color = Bone)
    val Secondary = TextStyle(fontFamily = Body, fontWeight = FontWeight(400), fontSize = 13.sp, lineHeight = 18.sp, color = Ash)

    /** Versions, sizes, paths: body face with tabular figures. */
    val Data = TextStyle(
        fontFamily = Body,
        fontWeight = FontWeight(500),
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = Ash,
        fontFeatureSettings = "tnum",
    )
    val Label = TextStyle(
        fontFamily = Body,
        fontWeight = FontWeight(700),
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.9.sp,
        color = Muted,
    )
}

@Composable
fun ForeverywhereTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ForeverywhereColors, typography = ForeverywhereTypography, content = content)
}

val ForeverywhereColors = darkColorScheme(
    primary = Fw.Action,
    onPrimary = Fw.OnAction,
    primaryContainer = Fw.Selected,
    onPrimaryContainer = Fw.Bone,
    secondary = Fw.Ash,
    onSecondary = Fw.Ground,
    secondaryContainer = Fw.Raised,
    onSecondaryContainer = Fw.Bone,
    tertiary = Fw.Accent,
    onTertiary = Fw.Ground,
    background = Fw.Ground,
    onBackground = Fw.Bone,
    surface = Fw.Stone,
    onSurface = Fw.Bone,
    surfaceVariant = Fw.Raised,
    onSurfaceVariant = Fw.Ash,
    surfaceContainer = Fw.Stone,
    surfaceContainerHigh = Fw.Raised,
    surfaceContainerHighest = Fw.Raised,
    surfaceContainerLow = Fw.Stone,
    surfaceContainerLowest = Fw.Ground,
    outline = Fw.Control,
    outlineVariant = Fw.Rule,
    error = Fw.Danger,
    onError = Fw.Ground,
)

val ForeverywhereTypography = Typography(
    displayLarge = Fw.Hero,
    headlineLarge = Fw.Title.copy(fontSize = 30.sp),
    headlineMedium = Fw.Title,
    headlineSmall = Fw.Title,
    titleLarge = Fw.Title,
    titleMedium = Fw.Heading,
    titleSmall = Fw.Title.copy(fontSize = 16.sp),
    bodyLarge = Fw.Text,
    bodyMedium = Fw.Text,
    bodySmall = Fw.Secondary,
    labelLarge = Fw.Label,
    labelMedium = Fw.Label.copy(fontSize = 12.sp),
    labelSmall = Fw.Label.copy(fontSize = 11.sp),
)
