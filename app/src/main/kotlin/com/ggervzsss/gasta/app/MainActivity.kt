package com.ggervzsss.gasta.app

import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.app.launch.FirstFlight
import com.ggervzsss.gasta.app.settings.Appearance
import com.ggervzsss.gasta.app.settings.ApplyPreferences
import com.ggervzsss.gasta.app.settings.themeSwipe
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    // Activity creation runs on the main thread. A warm start, recreation or
    // direct notification entry consumes this initial opportunity without replay.
    private companion object { var firstActivity = true }
    private val model by viewModels<GastaModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep financial details out of the system task preview, even during a temporary reveal.
        setRecentsScreenshotEnabled(false)
        if (savedInstanceState == null) route(intent)
        val cold = firstActivity && savedInstanceState == null && model.notificationTarget.value == null
        firstActivity = false
        enableEdgeToEdge()
        // The root Surface paints a solid app-theme background under the three-button bar.
        window.isNavigationBarContrastEnforced = false
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                model.confirmed.collect { window.decorView.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
            }
        }
        setContent {
            val guides by model.guides.collectAsStateWithLifecycle()
            val prefs by model.appearance.collectAsStateWithLifecycle()
            val home by model.home.collectAsStateWithLifecycle()
            val message by model.errorMessage.collectAsStateWithLifecycle()
            val busy by model.busy.collectAsStateWithLifecycle()
            val dark = when (prefs?.mode) {
                "Light" -> false
                "Dark" -> true
                "Schedule" -> {
                    val local by produceState(java.time.LocalTime.now()) {
                        repeatOnLifecycle(Lifecycle.State.STARTED) {
                            while (true) {
                                value = java.time.LocalTime.now()
                                kotlinx.coroutines.delay(60_000L - System.currentTimeMillis() % 60_000L)
                            }
                        }
                    }
                    prefs?.darkAt(local) == true
                }
                else -> isSystemInDarkTheme()
            }
            var statementVisible by remember { mutableStateOf(false) }
            LaunchedEffect(dark, statementVisible) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark && !statementVisible
                    isAppearanceLightNavigationBars = !dark
                }
            }
            ApplyPreferences(prefs ?: Appearance()) {
                GastaTheme(dark, prefs?.systemFont == true) {
                    Surface(Modifier.fillMaxSize().themeSwipe(prefs?.swipe == true) {
                        prefs?.let { model.preferences(it.copy(mode = if (dark) "Light" else "Dark")) }
                    }) {
                        val snapshot = home
                        val style = prefs
                        val progress = guides
                        // A replacement invalidates the entire navigation stack. Confirm it outside that stack.
                        var shownGeneration by remember { mutableStateOf<String?>(null) }
                        var replacement by remember { mutableStateOf(false) }
                        LaunchedEffect(snapshot?.cursor?.generation) {
                            val active = snapshot?.cursor?.generation ?: return@LaunchedEffect
                            if (shownGeneration != null && shownGeneration != active) replacement = true
                            shownGeneration = active
                        }
                        val notification by model.notificationTarget.collectAsStateWithLifecycle()
                        FirstFlight(cold, interrupted = message != null || notification != null) { flying ->
                            if (snapshot == null || style == null || progress == null) {
                                OpeningLedger(message) {
                                    model.dismissError()
                                    model.resume()
                                }
                            } else if (progress.welcome && notification == null) {
                                Welcome(replay = false) { show ->
                                    model.updateGuides { GuideProgress(enabled = show) }
                                }
                            } else key(snapshot.cursor.generation) {
                                GastaNavigation(model, snapshot, style, busy, flying, progress) { statementVisible = it }
                            }
                        }
                        if (busy && message == null) SavingProgress()
                        if (replacement && message == null) {
                            AlertDialog(
                                onDismissRequest = { replacement = false },
                                title = { Text("Ledger replaced") },
                                text = { Text("The previous ledger is saved on this device. Find its encrypted copy under Settings → Backup & recovery → Recovery copies.") },
                                confirmButton = { TextButton({ replacement = false }) { Text("Done") } },
                            )
                        }
                        if (snapshot != null && style != null) message?.let { text ->
                            val dismiss = { model.dismissError() }
                            AlertDialog(onDismissRequest = dismiss, text = { Text(text) }, confirmButton = {
                                TextButton(onClick = dismiss) { Text("Close") }
                            })
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        route(intent)
    }

    private fun route(intent: android.content.Intent) {
        val action = intent.action ?: return
        val widget = com.ggervzsss.gasta.app.widget.Link.entries.find { action == "gasta.widget." + it.name }
        if (widget != null) {
            model.notifyRoute(com.ggervzsss.gasta.app.reminders.AlertRoute(
                widget.name, intent.getStringExtra("notice"), intent.getStringExtra("generation"), widget = true,
            ))
        } else if (action in listOf("gasta.Home", "gasta.Loans", "gasta.Bills", "gasta.Reports"))
            model.notifyRoute(com.ggervzsss.gasta.app.reminders.AlertRoute(
                action.substringAfter('.'), intent.getStringExtra("notice"), intent.getStringExtra("generation"),
            ))
    }

    override fun onResume() {
        super.onResume()
        model.resume()
    }
}

@Composable
internal fun OpeningLedger(message: String?, retry: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (message == null) LoadingStatus("Opening Gasta")
        else StatusMessage(R.drawable.art_wallet, "Couldn’t open Gasta", message) {
            Primary("Try again", click = retry)
        }
    }
}

/** Avoid flashing a dialog during short local writes. The write itself starts immediately. */
@Composable
private fun SavingProgress() {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(350)
        visible = true
    }
    if (visible) AlertDialog(onDismissRequest = {}, confirmButton = {},
        text = { LoadingStatus("Saving changes") })
}
