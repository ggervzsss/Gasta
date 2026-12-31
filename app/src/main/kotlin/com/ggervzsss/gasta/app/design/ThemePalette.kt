package com.ggervzsss.gasta.app.design

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.settings.*

internal fun Int.rgb() = Color(this or 0xff000000.toInt())

internal fun Context.systemAccent(night: Boolean) =
    Color(getColor(if (night) android.R.color.system_accent1_200 else android.R.color.system_accent1_700))

internal fun Color.readable(over: Color, minimum: Float = 4.5f): Color {
    val ground = over.luminance()
    val target = if (ground < .18f) Color.White else Color.Black
    for (i in 0..100) {
        val sample = if (i == 0) this else lerp(this, target, i / 100f)
        val l = sample.luminance()
        if (maxOf(ground, l) + .05f >= (minOf(ground, l) + .05f) * minimum) return sample
    }
    return target
}

internal fun Look.color(night: Boolean, system: Color) = when (accent) {
    Accent.Custom -> custom.rgb()
    Accent.System -> system
    else -> (if (night) accent.night else accent.day).rgb()
}

/** Shared by Compose, launcher bitmaps and the isolated settings previews. */
internal class Palette(val options: ThemeOptions, val night: Boolean, system: Color) {
    val look = options.active(night)
    val blue = look.accent == Accent.Blue
    val reducedGlass = options.opaque || options.contrast
    val cards = if (reducedGlass && look.cards != Cards.Flat) Cards.Matte else look.cards
    val radius = look.corners.radius.dp
    private val base = if (night) Night else Day
    private val original = if (night) DarkDetails else LightDetails
    val background = if (night && options.black) Color.Black else base.surface
    val plate = if (cards == Cards.Flat) background else base.surfaceContainerLowest
    private val source = look.color(night, system)
    private val standard = blue && !options.contrast
    val accent = if (standard) base.primary else source.readable(base.surfaceContainer,
        if (options.contrast) 7f else 4.5f)
    val amount = if (standard) original.amount else lerp(accent, if (night) Color.White else Color.Black, .22f)
    val button = if (standard) original.button else source.readable(Color.White, if (options.contrast) 7f else 4.5f)
    val muted = if (options.contrast) base.onSurface else base.onSurfaceVariant
    val line = if (options.contrast) base.outline else original.hairline
    val ink = when (look.icons) {
        Icons.Blue -> null
        Icons.Mono -> muted
        Icons.Accent -> if (standard) null else accent
    }
    val details = original.copy(
        brand = if (standard) original.brand else accent, amount = amount, button = button, hairline = line,
        fieldEdge = if (options.contrast) base.outline else original.fieldEdge,
        field = if (blue) original.field else lerp(plate, accent, .07f),
    )
    private val fill = lerp(base.surface, accent, if (night) .19f else .14f)
    val scheme = base.copy(
        primary = accent, onPrimary = base.onPrimary.readable(accent),
        primaryContainer = if (blue) base.primaryContainer else fill,
        secondaryContainer = if (blue) base.secondaryContainer else fill,
        onSecondaryContainer = accent, surface = background, background = background,
        onSurfaceVariant = muted, outlineVariant = if (options.contrast) line else base.outlineVariant,
    )

    val sky: Color = when (look.gradient) {
        GradientColor.Custom -> look.customSky.rgb()
        GradientColor.Blue -> if (night) Color(0xff1c5797) else Color(0xff92ccff)
        GradientColor.Accent -> if (!blue) lerp(background, accent, if (night) .44f else .53f)
            else if (night) Color(0xff1c5797) else Color(0xff92ccff)
    }

    // Transform only the blue component of Gasta's two-tone artwork.
    // Neutral fills, translucent edges and the alpha channel stay intact.
    val artMatrix: FloatArray? = ink?.let { target ->
        val from = if (night) Color(0xff5eb1ff) else Color(0xff1064c8)
        val delta = from.blue - from.red
        val r = (target.red - from.red) / delta
        val g = (target.green - from.green) / delta
        val b = (target.blue - from.blue) / delta
        floatArrayOf(1-r,0f,r,0f,0f, -g,1f,g,0f,0f, -b,0f,1+b,0f,0f, 0f,0f,0f,1f,0f)
    }
}
internal val LocalPalette = staticCompositionLocalOf { Palette(ThemeOptions(), false, Color.Blue) }
internal val LocalReducedMotion = staticCompositionLocalOf { false }
