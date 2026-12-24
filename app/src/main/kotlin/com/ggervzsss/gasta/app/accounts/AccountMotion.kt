package com.ggervzsss.gasta.app.accounts

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.ggervzsss.gasta.app.design.GastaMotion

internal val LocalAccountTransition = staticCompositionLocalOf<SharedTransitionScope?> { null }

// Only real accounts participate. Picker previews and repeated pages in the looping deck
// must never compete for the same destination, even when two accounts share an issuer.
@Composable
internal fun Modifier.accountMotion(id: String?, statement: Boolean = false): Modifier {
    val transition = LocalAccountTransition.current ?: return this
    if (id == null) return this
    val page = LocalNavAnimatedContentScope.current
    return with(transition) {
        sharedElement(
            rememberSharedContentState(id), page,
            boundsTransform = { _, _ -> tween(if (statement) GastaMotion.PageOpen else GastaMotion.PageBack) },
        )
    }
}
