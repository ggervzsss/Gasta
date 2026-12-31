package com.ggervzsss.gasta.app.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.createBitmap
import com.ggervzsss.gasta.app.R
import androidx.compose.ui.graphics.toArgb
import com.ggervzsss.gasta.app.design.Palette
import com.ggervzsss.gasta.app.design.systemAccent
import com.ggervzsss.gasta.app.design.symbolArt
import com.ggervzsss.gasta.app.design.glassy
import com.ggervzsss.gasta.app.design.cardLight
import com.ggervzsss.gasta.app.settings.ThemeOptions
import com.ggervzsss.gasta.app.settings.WidgetFinish
import com.ggervzsss.gasta.app.design.NightAccentArgb
import com.ggervzsss.gasta.app.design.NightAmountArgb
import com.ggervzsss.gasta.app.design.NightCardArgb
import com.ggervzsss.gasta.ledger.money
import kotlin.math.min
import kotlin.math.roundToInt

internal data class Target(val bounds: RectF, val description: String, val link: Link, val id: String?)

internal class Panel(
    val context: Context, val kind: Kind, val options: WidgetOptions, val width: Int, val height: Int,
    systemDark: Boolean = context.resources.configuration.isNightModeActive,
    theme: ThemeOptions = ThemeOptions(),
) {
    // Select the layout from the launcher slot. Only consume spare space so compact
    // widgets keep their shortcuts, readable rows and original resize breakpoints.
    val format = kind.format(width, height)
    private val marginX = ((width - if (width < 110) 52 else 130) / 2).coerceIn(0, 15)
    private val marginY = ((height - when {
        height < 100 -> 52
        kind == Kind.Mascot -> 110
        kind == Kind.Recent -> 145
        else -> 128
    }) / 2).coerceIn(0, 10)
    val w = (width - 2 * marginX).toFloat()
    val h = (height - 2 * marginY).toFloat()
    private val mode = if (options.mode == "Default") theme.widgetMode.name else options.mode
    val automatic = mode == "Automatic"
    val dark = mode == "Dark" || automatic && systemDark
    private val finish = when (options.style) {
        "Gasta" -> theme.widgets
        "Glass" -> WidgetFinish.Glass
        "System" -> WidgetFinish.System
        else -> WidgetFinish.Solid
    }
    private val palette = if (finish == WidgetFinish.App) Palette(theme, dark, context.systemAccent(dark)) else null
    private val filter = palette?.artMatrix?.let { ColorMatrixColorFilter(it) }
    private val illustrations by lazy {
        // The launcher can request a light instance while Android itself is dark.
        if (context.resources.configuration.isNightModeActive == dark) context
        else context.createConfigurationContext(Configuration().apply {
            uiMode = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        })
    }
    val glass = finish == WidgetFinish.Glass && !theme.opaque && !theme.contrast
    val system = finish == WidgetFinish.System
    val ink = if (dark) 0xfff3f8ff.toInt() else 0xff112746.toInt()
    val muted = if (theme.contrast) ink else if (dark) 0xffbdd0ea.toInt() else 0xff465e7b.toInt()
    val accent = when {
        system -> context.getColor(if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_700)
        palette != null -> palette.accent.toArgb()
        dark -> NightAccentArgb.toInt()
        else -> 0xff095ec7.toInt()
    }
    val amountColor = palette?.amount?.toArgb() ?: if (dark && !system) NightAmountArgb.toInt() else accent
    val red = if (dark) 0xffff9ba8.toInt() else 0xffba2339.toInt()
    val wash = accent and 0xffffff or 0x20000000
    val inset = min(17f, w * .078f)
    val targets = mutableListOf<Target>()
    // Launcher bitmaps are subject to a binder memory budget, including on large screens.
    private val scale = min(context.resources.displayMetrics.density, kotlin.math.sqrt(450000f / (width.toFloat() * height)))
    val bitmap = createBitmap((width * scale).roundToInt(), (height * scale).roundToInt())
    val canvas = Canvas(bitmap).apply {
        scale(scale, scale)
        translate(marginX.toFloat(), marginY.toFloat())
    }
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val face = context.resources.getFont(R.font.jakarta)
    private val bold = Typeface.create(face, 760, false)
    private val normal = Typeface.create(face, 550, false)
    private val spoken = mutableListOf<String>()

    init {
        // Keep blue labels legible at both ends of dark glass even over white wallpaper.
        val first = when {
            system -> context.getColor(if (dark) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_50)
            glass -> if (dark) 0xde0d141e.toInt() else 0xe6ffffff.toInt()
            palette != null -> palette.plate.toArgb()
            dark -> NightCardArgb.toInt()
            else -> Color.WHITE
        }
        val last = when {
            system -> context.getColor(if (dark) android.R.color.system_accent1_900 else android.R.color.system_accent1_100)
            glass -> if (dark) 0xe9182435.toInt() else 0xc8daefff.toInt()
            palette?.glassy == true -> palette.cardLight().toArgb()
            else -> first
        }
        val radius = min(palette?.radius?.value ?: 25f, min(w, h) * .34f)
        if (first == last) paint.color = first
        else paint.shader = LinearGradient(0f, h, w, 0f, first, last, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = if (glass) 0x99ffffff.toInt() else wash
        canvas.drawRoundRect(.5f, .5f, w - .5f, h - .5f, radius, radius, paint)
        paint.style = Paint.Style.FILL
    }

    fun amount(value: Long) = if (options.amounts) money(value) else "••••"

    fun text(
        value: String, x: Float, y: Float, width: Float, size: Float = 14f, color: Int = ink,
        strong: Boolean = true, align: Paint.Align = Paint.Align.LEFT, fit: Boolean = false,
    ) {
        if (value.isBlank() || width < 1f) return
        val line = value.replace('\n', ' ')
        spoken.add(line)
        paint.color = color
        paint.typeface = if (strong) bold else normal
        paint.fontVariationSettings = if (strong) "'wght' 740" else "'wght' 540"
        paint.textAlign = align
        paint.textSize = size * context.resources.configuration.fontScale.coerceIn(1f, 1.1f)
        if (fit) paint.textSize *= (width / paint.measureText(line)).coerceIn(min(1f, 10f / size), 1f)
        val shown = TextUtils.ellipsize(line, paint, width, TextUtils.TruncateAt.END)
        canvas.drawText(shown.toString(), x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }

    fun art(id: Int, x: Float, y: Float, size: Float) {
        illustrations.getDrawable(id)?.mutate()?.apply {
            if (id in symbolArt) colorFilter = filter
            setBounds((x - size / 2).roundToInt(), (y - size / 2).roundToInt(),
                (x + size / 2).roundToInt(), (y + size / 2).roundToInt())
            draw(canvas)
        }
    }

    fun pill(left: Float, top: Float, right: Float, bottom: Float, color: Int = wash, radius: Float = 16f) {
        paint.color = color
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint)
    }

    fun target(link: Link, id: String? = null, top: Float = 0f, bottom: Float = h, left: Float = 0f, right: Float = w) {
        val bounds = RectF(left + marginX, top + marginY, right + marginX, bottom + marginY)
        targets.add(Target(bounds, (spoken + link.label).distinct().joinToString(", "), link, id))
        spoken.clear()
    }

    fun buttons(links: List<Link>, id: String? = null, top: Float = h - 52f, end: Float = h) {
        val step = (w - 16f) / links.size
        links.forEachIndexed { i, link ->
            val x = 8f + step * i
            val y = (end + top - 6) / 2
            pill(x + 3, top + 3, x + step - 3, end - 9, if (i == 0) accent else wash)
            val label = when {
                i == 0 -> if (dark) Color.BLACK else Color.WHITE
                dark && glass -> ink
                else -> accent
            }
            text(link.label, x + step / 2, y, step - 13, 13f, label, true, Paint.Align.CENTER, true)
            target(link, id, top, end, x, x + step)
        }
    }

    fun empty(title: String, prompt: String, link: Link) {
        art(R.drawable.art_wallet, w / 2, h * .28f, min(53f, h * .32f))
        text(title, w / 2, h * .58f, w - 18, 15f, align = Paint.Align.CENTER, fit = true)
        text(prompt, w / 2, h * .77f, w - 20, 13f, accent, align = Paint.Align.CENTER, fit = true)
        target(link)
    }
}
