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

/** A finite collection scoped to the active theme. App appearance can differ from Android's. */
internal class IllustrationPalette(context: Context, dark: Boolean) {
    private val resources = context.createConfigurationContext(Configuration().apply {
        uiMode = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    }).resources
    private val images = mutableMapOf<Int, ImageVector>()

    fun drawable(@DrawableRes id: Int) = resources.getDrawable(id, null).mutate()

    fun vector(@DrawableRes id: Int): ImageVector = images.getOrPut(id) {
        ImageVector.vectorResource(null, resources, id)
    }
}

internal val LocalArtFilter = staticCompositionLocalOf<androidx.compose.ui.graphics.ColorFilter?> { null }
internal val symbolArt = catalogSymbols.mapTo(mutableSetOf()) { it.art }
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
    modifier: Modifier = Modifier,
    size: Dp = GastaSize.illustration,
    description: String? = null,
) {
    val palette = LocalIllustrations.current
    val vector = palette?.vector(art) ?: ImageVector.vectorResource(art)
    Image(vector, description, modifier.size(size),
        colorFilter = if (art in symbolArt) LocalArtFilter.current else null)
}
