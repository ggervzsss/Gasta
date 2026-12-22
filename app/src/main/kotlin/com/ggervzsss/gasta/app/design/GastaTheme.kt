package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ggervzsss.gasta.app.R

private val Ink = Color(0xFF112746)
private val Sky = Color(0xFFCBE4FF)
private val BrightSky = Color(0xFF8CC4FF)
private val Link = Color(0xFF0B5EC4)

private val Day = lightColorScheme(
    primary = Link,
    onPrimary = Color.White,
    primaryContainer = Sky,
    onPrimaryContainer = Ink,
    inversePrimary = BrightSky,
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

private val Night = darkColorScheme(
    primary = BrightSky,
    onPrimary = Ink,
    primaryContainer = BrightSky,
    onPrimaryContainer = Ink,
    inversePrimary = Link,
    secondary = Color(0xFFB4CDDF),
    onSecondary = Color(0xFF0D3043),
    secondaryContainer = Color(0xFF213F55),
    onSecondaryContainer = BrightSky,
    tertiary = Color(0xFF80DFC3),
    onTertiary = Color(0xFF00382C),
    tertiaryContainer = Color(0xFF004F3D),
    onTertiaryContainer = Color(0xFFB3F4DD),
    error = Color(0xFFFFAEB7),
    onError = Color(0xFF51091A),
    errorContainer = Color(0xFF751F30),
    onErrorContainer = Color(0xFFFFDADF),
    background = Color(0xFF0C182A),
    onBackground = Color(0xFFF2F7FF),
    surface = Color(0xFF0C182A),
    onSurface = Color(0xFFF2F7FF),
    surfaceVariant = Color(0xFF203958),
    onSurfaceVariant = Color(0xFFA8BED9),
    inverseSurface = Color(0xFFF2F7FF),
    inverseOnSurface = Color(0xFF112746),
    surfaceContainerLowest = Color(0xFF152841),
    surfaceContainerLow = Color(0xFF0E1E34),
    surfaceContainer = Color(0xFF203958),
    surfaceContainerHigh = Color(0xFF203958),
    surfaceContainerHighest = Color(0xFF294765),
    surfaceBright = Color(0xFF344454),
    surfaceDim = Color(0xFF152841),
    outline = Color(0xFF8DA2B6),
    outlineVariant = Color(0xFF263E5C),
    scrim = Color(0xFF030912),
)

internal data class GastaColors(
    val brand: Color,
    val amount: Color,
    val debit: Color,
    val button: Color,
    val field: Color,
    val hairline: Color,
    val dark: Boolean,
)

private val LightDetails = GastaColors(
    Color(0xFF0A5ECB), Color(0xFF0B57B3), Color(0xFFC23B45), Color(0xFF0966D7),
    Color(0xFFF4F8FF), Color(0xFFD9E5F3), dark = false,
)
private val DarkDetails = GastaColors(
    Color(0xFF8BC7FF), Color(0xFF8CC4FF), Color(0xFFFF929B), Color(0xFF126BD5),
    Color(0xFF0E1E34), Color(0xFF1F3551), dark = true,
)
internal val LocalGastaColors = staticCompositionLocalOf { LightDetails }

internal data class BudgetColors(
    val card: Color,
    val onCard: Color,
    val action: Color,
    val shadowLine: Color,
    val highlightLine: Color,
)

private val DayCard = BudgetColors(Sky, Ink, Color(0xFFE5F5FF), Color(0xFF1675B2), Color.White)
private val NightCard = BudgetColors(
    Color(0xFF193C55), BrightSky, Color(0xFF102D42), Color(0xFF6AC5FC), Color(0xFFC3EAFF),
)
internal val LocalBudgetColors = staticCompositionLocalOf { DayCard }

private val Jakarta = FontFamily(
    Font(R.font.jakarta_400, FontWeight.Normal),
    Font(R.font.jakarta_500, FontWeight.Medium),
    Font(R.font.jakarta_600, FontWeight.SemiBold),
    Font(R.font.jakarta_700, FontWeight.Bold),
    Font(R.font.jakarta_800, FontWeight.ExtraBold),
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
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun GastaTheme(dark: Boolean, systemFont: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalBudgetColors provides if (dark) NightCard else DayCard,
        LocalGastaColors provides if (dark) DarkDetails else LightDetails,
        LocalIllustrations provides rememberIllustrations(dark),
    ) {
        MaterialExpressiveTheme(
            colorScheme = if (dark) Night else Day,
            typography = if (systemFont) SystemType else Branded,
            shapes = Balanced,
            content = content,
        )
    }
}
