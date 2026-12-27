package com.ggervzsss.gasta.app.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*

@Composable
internal fun About(model: GastaModel, back: () -> Unit, home: () -> Unit) {
    var replay by rememberSaveable { mutableStateOf(false) }
    if (replay) return Welcome(replay = true) { replay = false }
    val context = LocalContext.current
    val version = remember(context) {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        "Version ${info.versionName} · Build ${info.longVersionCode}"
    }
    val progress by model.guides.collectAsStateWithLifecycle()
    BackHandler(onBack = back)
    GuideBackground {
        Column(Modifier.widthIn(max = 540.dp).fillMaxSize().padding(horizontal = GastaSize.gutter)) {
            Top("About Gasta", back)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GuideScene(BirdAction.Greet, 158.dp)
                Text("Gasta", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
                Text("Created by ggervzsss", style = MaterialTheme.typography.titleMedium)
                Text(version, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Primary("Replay introduction") { replay = true }
                ActionRow(R.drawable.art_book, "Restart page tips", "Start on Home and guide me as I explore") {
                    model.updateGuides { GuideProgress(enabled = true) }
                    back()
                    home()
                }
                DividerLine()
                ToggleRow("Page tips", progress?.enabled == true, "Show a short tip on each new page") { enabled ->
                    model.updateGuides { it.copy(enabled = enabled, seen = it.seen + Tour.Options.name) }
                }
                DividerLine()
                Text("Your budget day starts at 4 AM in Manila. Unspent money carries over to your next budget.",
                    Modifier.padding(top = 10.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                Text("Your records stay on this device unless you save a backup elsewhere.",
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
