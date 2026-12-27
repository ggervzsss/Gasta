package com.ggervzsss.gasta.app.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*

@Composable
internal fun GuideBackground(content: @Composable BoxScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to colors.surfaceContainerHighest, .55f to colors.surface,
        )).safeDrawingPadding(), contentAlignment = Alignment.TopCenter, content = content)
    }
}

// This demonstration deliberately has no access to the ledger or an expense draft.
@Composable
internal fun Welcome(replay: Boolean, finish: (showGuides: Boolean) -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var chosen by rememberSaveable { mutableIntStateOf(1) }
    var paid by rememberSaveable { mutableStateOf(false) }
    val example = listOf(300, 500, 800)
    val back = { if (page > 0) page -= 1 else finish(false) }
    BackHandler(onBack = back)
    GuideBackground {
        Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = GastaSize.gutter),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().heightIn(min = 60.dp), contentAlignment = Alignment.Center) {
                if (page > 0) IconButton(back, Modifier.align(Alignment.CenterStart)) {
                    Icon(painterResource(R.drawable.ic_back), "Previous step")
                }
                Row(Modifier.semantics { contentDescription = "Step ${page + 1} of 3" },
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) {
                        val color = MaterialTheme.colorScheme.primary
                        Spacer(Modifier.size(if (page == it) 24.dp else 8.dp, 8.dp)
                            .background(if (page == it) color else color.copy(alpha = .22f), CircleShape))
                    }
                }
                TextButton({ finish(false) }, Modifier.align(Alignment.CenterEnd)) { Text(if (replay) "Close" else "Skip") }
            }
            AnimatedContent(page, Modifier.weight(1f).fillMaxWidth(), transitionSpec = {
                fadeIn() togetherWith fadeOut()
            }, label = "Welcome step") { step ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    when (step) {
                        0 -> {
                            GuideScene(BirdAction.Greet, 236.dp)
                            Copy("Welcome to Gasta", "I’ll help you plan your day and see where your money goes. Tap me to say hello!")
                        }
                        1 -> {
                            GuideScene(BirdAction.Listen, 174.dp, R.drawable.art_wallet)
                            Copy("Plan for today", "Pick a practice budget. Each day starts at 4 AM in Manila. What’s left carries over to your next budget.")
                            OptionStrip(example.map { "₱$it" }, chosen) { chosen = it; paid = false }
                        }
                        else -> {
                            GuideScene(if (paid) BirdAction.Hop else BirdAction.LookDown, 156.dp, R.drawable.art_food)
                            Copy("Try an expense", "Imagine spending ₱60 on lunch. Watch your practice balance change.")
                            Text("₱${example[chosen] - if (paid) 60 else 0} left", Modifier.semantics {
                                liveRegion = LiveRegionMode.Polite
                            }, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                            OutlinedButton({ paid = !paid }, Modifier.heightIn(min = GastaSize.touch)) {
                                Text(if (paid) "Undo lunch" else "Spend ₱60")
                            }
                        }
                    }
                }
            }
            Text(when {
                page > 0 -> "Practice only. Nothing is saved."
                replay -> "You can close this introduction at any time."
                else -> "Skip to explore on your own without page tips."
            }, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
            Primary(when {
                page == 0 -> "Let’s try it"
                page == 1 -> "Next"
                replay -> "Back to About"
                else -> "Show me around"
            }) { if (page == 2) finish(true) else page++ }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun Copy(title: String, body: String) {
    Text(title, Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    Text(body, Modifier.widthIn(max = 328.dp), style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}
