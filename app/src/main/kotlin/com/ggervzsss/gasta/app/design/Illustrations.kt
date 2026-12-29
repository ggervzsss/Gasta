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
    modifier: Modifier = Modifier,
    size: Dp = GastaSize.illustration,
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
    Illustration(art, modifier, size)
}
