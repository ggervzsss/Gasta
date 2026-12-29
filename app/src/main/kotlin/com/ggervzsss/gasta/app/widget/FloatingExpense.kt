package com.ggervzsss.gasta.app.widget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.entry.DiscardExpense
import com.ggervzsss.gasta.app.entry.DraftModel
import com.ggervzsss.gasta.app.entry.EntryOverlay
import com.ggervzsss.gasta.app.presets.*
import com.ggervzsss.gasta.app.settings.ApplyPreferences
import com.ggervzsss.gasta.ledger.*
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class FloatingExpense : ComponentActivity() {
    private val model by viewModels<GastaModel>()
    private val drafts by viewModels<DraftModel>()
    // Undo runs a second ledger operation. Never reopen entry between its two notices.
    private var completed by mutableStateOf(false)

    private fun finishOrResume() {
        if (drafts.state.value?.working?.dirty == true) completed = false else finish()
    }

    override fun onResume() {
        super.onResume()
        model.resume()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setRecentsScreenshotEnabled(false)
        setContent {
            val prefs by model.appearance.collectAsStateWithLifecycle()
            val home by model.home.collectAsStateWithLifecycle()
            val error by model.errorMessage.collectAsStateWithLifecycle()
            val style = prefs ?: return@setContent
            val dark = when (style.mode) {
                "Light" -> false
                "Dark" -> true
                "Schedule" -> style.darkAt(java.time.LocalTime.now())
                else -> isSystemInDarkTheme()
            }
            ApplyPreferences(style) {
                GastaTheme(dark, style.systemFont) {
                    home?.let { Editor(it) }
                    error?.let {
                        val close = {
                            model.dismissError()
                            if (home == null) finish() else if (completed) finishOrResume()
                        }
                        AlertDialog(onDismissRequest = close, text = { Text(it) },
                            confirmButton = { TextButton(close) { Text("Close") } })
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Editor(home: Dashboard) {
        val busy by model.busy.collectAsStateWithLifecycle()
        val quick = intent.action == "gasta.widget.Quick"
        val key = intent.getStringExtra("notice")
        val generation = intent.getStringExtra("generation")
        val preview = remember { Animatable(0f) }
        val feedback = remember { FeedbackHost() }
        feedback.Collect(model, ::finishOrResume)
        val close = { if (!busy) finish() }
        val draft by drafts.state.collectAsStateWithLifecycle()
        LaunchedEffect(home.cursor.generation) {
            drafts.startWidget(home, model.clock.millis(), quick)
        }
        var confirming by remember { mutableStateOf(false) }
        var receipt by remember { mutableStateOf<String?>(null) }
        val requestClose = {
            if (!busy) {
                if (drafts.state.value?.hasInput == true) confirming = true else close()
            }
        }
        BackHandler {
            if (completed) feedback.state.currentSnackbarData?.dismiss() else requestClose()
        }
        fun go(link: Link, id: String? = null) {
            if (!busy) {
                startActivity(destination(link, id, generation))
                finish()
            }
        }
        if (confirming) DiscardExpense({ confirming = false; receipt = null }) {
            receipt?.let { go(Link.Receipt, it) } ?: close()
        }
        val buy: (QuickExpense) -> Unit = { expense ->
            val operation = requireNotNull(draft?.quickOperation)
            model.recordQuickExpense(home, expense, operation, { id ->
                // Undo can fall back to a receipt when another entry depends on the purchase.
                if (drafts.state.value?.hasInput == true) {
                    completed = false
                    receipt = id
                    confirming = true
                } else go(Link.Receipt, id)
            }) {
                val current = drafts.state.value
                if (current?.quickOperation == operation) {
                    drafts.update(current.copy(quick = false, quickTime = null, quickOperation = newId()))
                }
            }
        }
        val position = home.position
        val reserve = key?.let { position.setAsideItems().find { "reserve-" + it.id == key && it.reserve.cents > 0 } }
        val preset = key?.let { position.catalog.presets.find { "preset-" + it.id == key } }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            if (completed || feedback.state.currentSnackbarData != null) {
                SideEffect { completed = true }
                CompositionLocalProvider(LocalFeedbackHost provides feedback) {
                    FeedbackWindow(Modifier.navigationBarsPadding().padding(bottom = 16.dp))
                }
            } else if (generation != null && generation != home.cursor.generation ||
                key != null && preset == null && reserve == null) {
                AlertDialog(onDismissRequest = close, text = { Text("This shortcut changed. Reopen the widget.") },
                    confirmButton = { TextButton(close) { Text("Close") } })
            } else if (key != null && draft != null) {
                QuickDetails(position, reserve?.preset ?: preset, reserve, close, buy, busy = busy,
                    start = { go(Link.Home) })
            } else if (draft != null) {
                ModalBottomSheet(
                    onDismissRequest = requestClose,
                    sheetState = rememberBottomSheetState(
                        initialValue = SheetValue.Hidden,
                        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
                        confirmValueChange = { target ->
                            if (target == SheetValue.Hidden && drafts.state.value?.hasInput == true) {
                                confirming = true
                                false
                            } else true
                        },
                    ),
                    sheetGesturesEnabled = !busy,
                    dragHandle = null,
                    modifier = Modifier.statusBarsPadding(),
                    shape = GastaSize.sheetShape,
                    // The translucent activity already dims the launcher. EntryFrame owns IME insets.
                    scrimColor = Color.Transparent,
                    contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
                    containerColor = if (LocalGastaColors.current.dark) Color(0xFF122339) else Color.White,
                ) {
                    Box(Modifier.fillMaxHeight(.9f).consumeWindowInsets(WindowInsets.statusBars)
                        .sheetLight(LocalGastaColors.current.dark, details = false)) {
                        EntryOverlay(model, drafts, home, busy, preview, close,
                            onManage = { _, _ -> go(Link.Presets) }, onBuy = buy,
                            onSetup = { go(Link.Home) }, onReserves = { go(Link.Reserve) },
                            navigate = {}, floating = true)
                        SheetHandle(requestClose, Modifier.align(Alignment.TopCenter), "Close expense entry", !busy)
                    }
                }
            }
        }
    }
}
