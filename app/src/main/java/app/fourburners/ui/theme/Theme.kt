package app.fourburners.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import app.fourburners.R

// Neutrals (§11)
val Background = Color(0xFF1E2529)
val Surface  = Color(0xFF283136)
val Hairline = Color(0xFF3A474F)
val Foreground = Color(0xFFE9EDEA)
val Muted    = Color(0xFF9FB0AE)

// Accents — solid / tint (20% over Surface)
val Coral  = Color(0xFFF0A08C); val CoralTint  = Color(0xFF504747)
val Periwinkle = Color(0xFFA3B8F0); val PeriwinkleTint = Color(0xFF414C5B)
val Sage   = Color(0xFFA6D4A0); val SageTint   = Color(0xFF41524B)
val Orchid = Color(0xFFD0A6E6); val OrchidTint = Color(0xFF4A4859)
val Aqua   = Color(0xFF8FD0CF); val AquaTint   = Color(0xFF3D5155)
val Amber  = Color(0xFFEBC38A); val AmberTint  = Color(0xFF4F4E47)
val Rose   = Color(0xFFEFA3BF); val RoseTint   = Color(0xFF504851)

// Recipe colours by index
val RecipeColors = listOf(Coral, Periwinkle, Sage, Orchid)
val RecipeTints = listOf(CoralTint, PeriwinkleTint, SageTint, OrchidTint)

private val DarkColorPalette = darkColorScheme(
    background = Background,
    surface = Surface,
    primary = Aqua,
    onPrimary = Background,
    primaryContainer = AquaTint,
    onPrimaryContainer = Foreground,
    secondary = Aqua,
    onSecondary = Background,
    secondaryContainer = AquaTint,
    onSecondaryContainer = Foreground,
    tertiary = Sage,
    onTertiary = Background,
    tertiaryContainer = SageTint,
    onTertiaryContainer = Foreground,
    error = Rose,
    onError = Background,
    errorContainer = RoseTint,
    onErrorContainer = Foreground,
    onBackground = Foreground,
    onSurface = Foreground,
    surfaceVariant = Surface,
    onSurfaceVariant = Muted,
    outline = Hairline,
    outlineVariant = Hairline,
    inverseSurface = Foreground,
    inverseOnSurface = Background,
    inversePrimary = Background,
    surfaceTint = Color.Transparent,
    scrim = Background,
    surfaceBright = Surface,
    surfaceDim = Background,
    surfaceContainer = Surface,
    surfaceContainerHigh = Surface,
    surfaceContainerHighest = Surface,
    surfaceContainerLow = Background,
    surfaceContainerLowest = Background,
)

@OptIn(ExperimentalTextApi::class)
private val DisplayFont = FontFamily(
    Font(R.font.ibm_plex_sans, FontWeight.Medium, FontStyle.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.ibm_plex_sans, FontWeight.Bold, FontStyle.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)
@OptIn(ExperimentalTextApi::class)
private val BodyFont = FontFamily(
    Font(R.font.inter, FontWeight.Normal, FontStyle.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.inter, FontWeight.Medium, FontStyle.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.inter, FontWeight.SemiBold, FontStyle.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))),
)
val MonoFont = FontFamily(Font(R.font.ibm_plex_mono))
private fun display(size: Int) = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.Medium, fontSize = size.sp, fontFeatureSettings = "tnum")
private fun body(size: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = BodyFont, fontWeight = weight, fontSize = size.sp, fontFeatureSettings = "tnum")
private val AppTypography = androidx.compose.material3.Typography(
    displayLarge = display(72), displayMedium = display(50), displaySmall = display(38),
    headlineLarge = display(32), headlineMedium = display(28), headlineSmall = display(24),
    titleLarge = display(22), titleMedium = body(19, FontWeight.Medium), titleSmall = body(17, FontWeight.SemiBold),
    bodyLarge = body(17), bodyMedium = body(15), bodySmall = body(13),
    labelLarge = body(14, FontWeight.SemiBold), labelMedium = body(13, FontWeight.SemiBold), labelSmall = body(12, FontWeight.Medium),
)

@Composable
fun FourBurnersTheme(
    dark: Boolean = true, // v1 is dark-only
    content: @Composable () -> Unit
) {
    val colors = DarkColorPalette

    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        shapes = androidx.compose.material3.Shapes(
            extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
            small = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
            medium = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            large = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}
