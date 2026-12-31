package com.ggervzsss.gasta.app.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class Accent(val title: String, val day: Int = 0, val night: Int = 0) {
    Blue("Gasta blue", 0x0B5EC4, 0x63AFFF), Jade("Jade", 0x29652D, 0x91D985),
    Violet("Violet", 0x6246B0, 0xB8A8FF), Amber("Amber", 0x8D5006, 0xFFBD65),
    Rose("Rose", 0x9C3275, 0xF3A8DB), Teal("Teal", 0x006B72, 0x66DBE5),
    System("System"), Custom("Custom")
}

enum class Cards(val title: String) {
    Adaptive("Adaptive"), Matte("Matte"), Glass("Minimal glass"), Classic("Classic glass"), Flat("Flat")
}
enum class Corners(val radius: Int) { Soft(14), Rounded(28), Pill(38) }
enum class Sky(val intensity: Int) { Plain(0), Soft(42), Blended(100) }
enum class GradientColor { Accent, Blue, Custom }
enum class Icons(val title: String) { Accent("Match accent"), Blue("Gasta blue"), Mono("Monochrome") }
enum class Dock { Clear, Frosted, Classic, Solid }
enum class Frost(val radius: Float) { Off(0f), Soft(2f), Medium(3.6f), Strong(7f) }
enum class Tint { Theme, Blue, Neutral }
enum class Edge { None, Subtle, Reflective }
enum class WidgetFinish(val title: String) { App("Match app"), Glass("Glass"), Solid("Solid"), System("System") }
enum class WidgetMode { Automatic, Light, Dark }

@Serializable
data class DockStyle(
    val style: Dock = Dock.Clear,
    val opacity: Int = 15,
    val blur: Frost = Frost.Medium,
    val tint: Tint = Tint.Theme,
    val edge: Edge = Edge.Subtle,
    val shine: Boolean = false,
    val shadow: Boolean = style == Dock.Classic,
) {
    init { require(opacity in 10..90) }

    fun select(next: Dock) = when (next) {
        Dock.Clear -> DockStyle()
        Dock.Frosted -> DockStyle(next, 55, Frost.Strong)
        Dock.Classic -> DockStyle(next, 70, Frost.Strong, edge = Edge.Reflective, shine = true)
        Dock.Solid -> DockStyle(next, edge = Edge.None)
    }.copy(tint = tint, shadow = when {
        next == style -> shadow
        next == Dock.Classic -> true
        style == Dock.Classic -> false
        else -> shadow
    })
}

@Serializable
data class Look(
    val cards: Cards = Cards.Adaptive,
    val corners: Corners = Corners.Rounded,
    val sky: Sky = Sky.Soft,
    val intensity: Int = 42,
    val gradient: GradientColor = GradientColor.Accent,
    val customSky: Int = 0x2B87C2,
    val dock: DockStyle = DockStyle(),
    val accent: Accent = Accent.Blue,
    val custom: Int = 0x8A55BE,
    val icons: Icons = Icons.Accent,
) {
    init { require(intensity in 0..100 && custom in 0..0xffffff && customSky in 0..0xffffff) }

    fun preset(style: Style) = copy(
        cards = style.cards, sky = style.sky, intensity = style.sky.intensity,
        corners = Corners.Rounded, gradient = GradientColor.Accent, dock = DockStyle().select(style.dock),
    )
    val style get() = Style.entries.find { this == preset(it) }
}

enum class Style(val cards: Cards, val sky: Sky, val dock: Dock) {
    Azure(Cards.Adaptive, Sky.Soft, Dock.Clear),
    Classic(Cards.Classic, Sky.Blended, Dock.Classic),
    Blend(Cards.Matte, Sky.Blended, Dock.Clear),
    Minimal(Cards.Flat, Sky.Plain, Dock.Solid)
}

@Serializable
data class SavedLook(val name: String, val look: Look)

@Serializable
data class ThemeOptions(
    val light: Look = Look(),
    val dark: Look? = null,
    val black: Boolean = false,
    val opaque: Boolean = false,
    val contrast: Boolean = false,
    val reduced: Boolean = false,
    val widgets: WidgetFinish = WidgetFinish.App,
    val widgetMode: WidgetMode = WidgetMode.Automatic,
    val saved: List<SavedLook> = examples,
) {
    fun active(night: Boolean) = if (night) dark ?: light else light
    fun change(night: Boolean, look: Look) = if (night && dark != null) copy(dark = look) else copy(light = look)
    fun reset() = ThemeOptions(opaque = opaque, contrast = contrast, reduced = reduced, saved = saved)
    fun rendering() = copy(saved = emptyList(), reduced = false)

    companion object {
        private val examples = listOf(
            SavedLook("Violet glass", Look().preset(Style.Classic).copy(
                accent = Accent.Violet, dock = DockStyle(opacity = 10, blur = Frost.Soft))),
            SavedLook("Jade mist", Look().preset(Style.Blend).copy(
                accent = Accent.Jade, dock = DockStyle().select(Dock.Frosted))),
        )
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(raw: String?) = raw?.let {
            runCatching { json.decodeFromString<ThemeOptions>(it) }.getOrNull()
        } ?: ThemeOptions()
    }
}
