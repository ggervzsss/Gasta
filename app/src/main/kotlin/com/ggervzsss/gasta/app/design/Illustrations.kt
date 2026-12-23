package com.ggervzsss.gasta.app.design

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R

/** A finite collection scoped to the active theme. App appearance can differ from Android's. */
internal class IllustrationPalette(context: Context, val dark: Boolean) {
    private val resources = context.createConfigurationContext(Configuration().apply {
        uiMode = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    }).resources
    private val images = mutableMapOf<Int, ImageVector>()

    fun drawable(@DrawableRes id: Int) = resources.getDrawable(id, null).mutate()

    fun vector(@DrawableRes id: Int): ImageVector = images.getOrPut(id) {
        ImageVector.vectorResource(null, resources, id)
    }
}

internal val LocalIllustrations = staticCompositionLocalOf<IllustrationPalette?> { null }

@Composable
internal fun rememberIllustrations(dark: Boolean): IllustrationPalette {
    val context = LocalContext.current.applicationContext
    return remember(context, dark, LocalConfiguration.current.densityDpi) {
        IllustrationPalette(context, dark)
    }
}

@Composable
internal fun Illustration(
    @DrawableRes art: Int,
    size: Dp = GastaSize.illustration,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val palette = LocalIllustrations.current
    val vector = palette?.vector(art) ?: ImageVector.vectorResource(art)
    Image(vector, description, modifier.size(size))
}

@Composable
internal fun Mascot(modifier: Modifier = Modifier, size: Dp = 36.dp) {
    val art = if (LocalIllustrations.current?.dark == true) R.drawable.art_mascot_dark
        else R.drawable.art_mascot_light
    Illustration(art, size, modifier)
}

/** Keep stored category and preset keys stable across artwork revisions. */
internal val catalogArt = mapOf(
    "receipt" to R.drawable.art_receipt, "category" to R.drawable.art_tag,
    "food" to R.drawable.art_food, "coffee" to R.drawable.art_coffee,
    "transport" to R.drawable.art_bus, "shopping" to R.drawable.art_cart,
    "home" to R.drawable.art_home, "health" to R.drawable.art_health,
    "water" to R.drawable.art_water, "education" to R.drawable.art_book,
    "phone" to R.drawable.art_phone, "gift" to R.drawable.art_gift,
    "taxi" to R.drawable.art_taxi, "bike" to R.drawable.art_bike,
    "snack" to R.drawable.art_snack, "drink" to R.drawable.art_milk,
    "store" to R.drawable.art_bag, "travel" to R.drawable.art_trip,
    "utilities" to R.drawable.art_bolt, "internet" to R.drawable.art_wifi,
    "music" to R.drawable.art_music, "interest" to R.drawable.art_interest,
    "work" to R.drawable.art_work, "insurance" to R.drawable.art_shield,
    "tickets" to R.drawable.art_tickets, "computer" to R.drawable.art_laptop,
    "tap" to R.drawable.art_tap, "wallet" to R.drawable.art_wallet,
    "notes" to R.drawable.art_stack, "transfer" to R.drawable.art_transfer,
)

internal fun purposeArt(label: String): Int {
    val name = label.lowercase()
    return when {
        "repair" in name || "laptop" in name -> R.drawable.art_laptop
        "bike" in name -> R.drawable.art_bike
        "phone" in name -> R.drawable.art_phone
        "concert" in name || "ticket" in name -> R.drawable.art_tickets
        "rent" in name || "home" in name -> R.drawable.art_home
        "trip" in name -> R.drawable.art_trip
        "food" in name || "lunch" in name || "dinner" in name -> R.drawable.art_food
        "tuition" in name || "school" in name -> R.drawable.art_book
        "gift" in name -> R.drawable.art_gift
        else -> R.drawable.art_receipt
    }
}
