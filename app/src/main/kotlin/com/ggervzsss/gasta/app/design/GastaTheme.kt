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

private val Ink = Color(0xFF0B2840)
private val Sky = Color(0xFF80CBFA)
private val BrightSky = Color(0xFF97D7FF)
private val Link = Color(0xFF075E92)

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
    error = Color(0xFF993541),
    onError = Color.White,
    errorContainer = Color(0xFFFFDADF),
    onErrorContainer = Color(0xFF730D26),
    background = Color(0xFFFAFCFF),
    onBackground = Color(0xFF122539),
    surface = Color(0xFFFAFCFF),
    onSurface = Color(0xFF122539),
    surfaceVariant = Color(0xFFEAF0F6),
    onSurfaceVariant = Color(0xFF51687B),
    inverseSurface = Color(0xFF1B3042),
    inverseOnSurface = Color(0xFFEBF5FF),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F8FC),
    surfaceContainer = Color(0xFFEAF4FC),
    surfaceContainerHigh = Color(0xFFE4EEF6),
    surfaceContainerHighest = Color(0xFFDFE9F1),
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFD8E2EB),
    outline = Color(0xFF667D90),
    outlineVariant = Color(0xFFCEDCE7),
    scrim = Color(0xFF071D37),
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
    background = Color(0xFF0F161E),
    onBackground = Color(0xFFE8F1FB),
    surface = Color(0xFF0F161E),
    onSurface = Color(0xFFE8F1FB),
    surfaceVariant = Color(0xFF223242),
    onSurfaceVariant = Color(0xFFAEBED0),
    inverseSurface = Color(0xFFE8F1FB),
    inverseOnSurface = Color(0xFF122539),
    surfaceContainerLowest = Color(0xFF0B1219),
    surfaceContainerLow = Color(0xFF152230),
    surfaceContainer = Color(0xFF192937),
    surfaceContainerHigh = Color(0xFF223242),
    surfaceContainerHighest = Color(0xFF293644),
    surfaceBright = Color(0xFF344454),
    surfaceDim = Color(0xFF0B1219),
    outline = Color(0xFF8DA2B6),
    outlineVariant = Color(0xFF3D5062),
    scrim = Color(0xFF030912),
)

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
    titleLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp),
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
