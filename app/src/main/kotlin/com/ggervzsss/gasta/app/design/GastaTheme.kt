package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.ggervzsss.gasta.app.settings.LocalPreferences
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ggervzsss.gasta.app.R

private val Ink = Color(0xFF112746)
private val Sky = Color(0xFFCBE4FF)
internal val NightBackground = Color(0xFF0D141E)
internal const val NightCardArgb = 0xFF182435
internal val NightCard = Color(NightCardArgb)
internal const val NightAccentArgb = 0xFF63AFFF
internal val NightAccent = Color(NightAccentArgb)
internal const val NightAmountArgb = 0xFF9BCBFF
internal val NightAmount = Color(NightAmountArgb)
private val Link = Color(0xFF0B5EC4)

internal val Day = lightColorScheme(
    primary = Link,
    onPrimary = Color.White,
    primaryContainer = Sky,
    onPrimaryContainer = Ink,
    inversePrimary = Color(0xFF8CC4FF),
    secondary = Color(0xFF3C6078),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD4EDFF),
    onSecondaryContainer = Link,
    tertiary = Color(0xFF006951),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFB3F4DD),
    onTertiaryContainer = Color(0xFF004334),
    error = Color(0xFFBA3041),
    onError = Color.White,
    errorContainer = Color(0xFFFFDADF),
    onErrorContainer = Color(0xFF730D26),
    background = Color(0xFFF4F8FF),
    onBackground = Color(0xFF112746),
    surface = Color(0xFFF4F8FF),
    onSurface = Color(0xFF112746),
    surfaceVariant = Color(0xFFE6F0FD),
    onSurfaceVariant = Color(0xFF516682),
    inverseSurface = Color(0xFF1B3042),
    inverseOnSurface = Color(0xFFEBF5FF),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF4F8FF),
    surfaceContainer = Color(0xFFE6F0FD),
    surfaceContainerHigh = Color(0xFFDEECFF),
    surfaceContainerHighest = Color(0xFFD6E7FC),
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFD8E2EB),
    outline = Color(0xFF667D90),
    outlineVariant = Color(0xFFD9E5F3),
    scrim = Color(0xFF071D3A),
)

internal val Night = darkColorScheme(
    primary = NightAccent,
    onPrimary = Ink,
    primaryContainer = Color(0xFF1D3856),
    onPrimaryContainer = Color(0xFFF2F7FF),
    inversePrimary = Link,
    secondary = Color(0xFFB4CDDF),
    onSecondary = Color(0xFF0D3043),
    secondaryContainer = Color(0xFF1C3349),
    onSecondaryContainer = NightAccent,
    tertiary = Color(0xFF80DFC3),
    onTertiary = Color(0xFF00382C),
    tertiaryContainer = Color(0xFF004F3D),
    onTertiaryContainer = Color(0xFFB3F4DD),
    error = Color(0xFFFFAEB7),
    onError = Color(0xFF51091A),
    errorContainer = Color(0xFF751F30),
    onErrorContainer = Color(0xFFFFDADF),
    background = NightBackground,
    onBackground = Color(0xFFF2F7FF),
    surface = NightBackground,
    onSurface = Color(0xFFF2F7FF),
    surfaceVariant = Color(0xFF243347),
    onSurfaceVariant = Color(0xFFAAB9CF),
    inverseSurface = Color(0xFFF2F7FF),
    inverseOnSurface = Color(0xFF112746),
    surfaceContainerLowest = NightCard,
    surfaceContainerLow = Color(0xFF111D2D),
    surfaceContainer = Color(0xFF243347),
    surfaceContainerHigh = Color(0xFF243347),
    surfaceContainerHighest = Color(0xFF2C3C50),
    surfaceBright = Color(0xFF344454),
    surfaceDim = NightCard,
    outline = Color(0xFF8DA2B6),
    outlineVariant = Color(0xFF304156),
    scrim = Color(0xFF030912),
)

internal data class GastaColors(
    val brand: Color,
    val amount: Color,
    val debit: Color,
    val button: Color,
    val field: Color,
    val fieldEdge: Color,
    val hairline: Color,
    val dark: Boolean,
)

internal val LightDetails = GastaColors(
    Color(0xFF0A5ECB), Color(0xFF0B57B3), Color(0xFFC23B45), Color(0xFF0966D7),
    Color(0xFFECF5FF), Color(0xFFBCD6F3), Color(0xFFD9E5F3), dark = false,
)
internal val DarkDetails = GastaColors(
    NightAccent, NightAmount, Color(0xFFFF929B), Color(0xFF176ECB),
    Color(0xFF101D2E), Color(0xFF39516B), Color(0xFF233041), dark = true,
)
internal val LocalGastaColors = staticCompositionLocalOf { LightDetails }

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val Jakarta = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)
        .map { weight ->
            Font(R.font.jakarta, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
        },
)

private fun typeScale(family: FontFamily) = Typography(
    fontFamily = family,
    displayMedium = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 44.sp,
        lineHeight = 1.25.em,
        letterSpacing = (-0.038).em,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.7).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.75).sp,
    ),
    bodyLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.5.sp, lineHeight = 18.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 15.5.sp, lineHeight = 22.sp, letterSpacing = (-0.25).sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
)

private val Branded = typeScale(Jakarta)
private val SystemType = typeScale(FontFamily.Default)
private val Balanced = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(GastaSize.cardRadius),
)

@Composable
fun GastaTheme(dark: Boolean, systemFont: Boolean, content: @Composable () -> Unit) {
    val options = LocalPreferences.current.theme
    val context = LocalContext.current
    val system = remember(context, LocalConfiguration.current, dark) { context.systemAccent(dark) }
    val palette = remember(options, dark, system) { Palette(options, dark, system) }
    val shapes = remember(palette.radius) { Balanced.copy(extraLarge = RoundedCornerShape(palette.radius)) }
    val filter = remember(palette) { palette.artMatrix?.let { ColorFilter.colorMatrix(ColorMatrix(it)) } }
    CompositionLocalProvider(
        LocalGastaColors provides palette.details,
        LocalPalette provides palette,
        LocalReducedMotion provides options.reduced,
        LocalArtFilter provides filter,
        LocalIllustrations provides rememberIllustrations(dark),
    ) {
        MaterialExpressiveTheme(
            colorScheme = palette.scheme,
            typography = if (systemFont) SystemType else Branded,
            shapes = shapes,
            content = content,
        )
    }
}
