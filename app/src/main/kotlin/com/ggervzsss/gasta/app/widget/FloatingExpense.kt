package com.ggervzsss.gasta.app.widget

import android.content.Intent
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.ggervzsss.gasta.app.settings.Feedback
import com.ggervzsss.gasta.app.settings.interactionFeedback
import com.ggervzsss.gasta.ledger.*
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class FloatingExpense : ComponentActivity() {
    private val model by viewModels<GastaModel>()
    private val drafts by viewModels<DraftModel>()
    private var shortcut by mutableStateOf<Intent?>(null)
    private var incoming by mutableStateOf<Intent?>(null)
    private var completed by mutableStateOf(false)
    private var nextPage by mutableStateOf<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incoming = intent
    }

    private fun openShortcut(home: Dashboard, next: Intent) {
        incoming = null
        completed = false
        setIntent(next)
        drafts.startWidget(home, model.clock.millis(), next.action == "gasta.widget.Quick", replace = true)
        shortcut = next
    }

    private fun finishOrResume() {
        val next = incoming
        val home = model.home.value
        when {
            drafts.state.value?.working?.dirty == true -> completed = false
            next != null && home != null -> openShortcut(home, next)
            else -> finish()
        }
    }

    override fun onResume() {
        super.onResume()
        model.resume()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shortcut = intent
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
                    home?.let { key(shortcut) { Editor(it) } }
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
        val entryFeedback = interactionFeedback(Feedback.Entry)
        var opened by rememberSaveable { mutableStateOf(false) }
        val feedback = remember { FeedbackHost() }
        feedback.Collect(model, ::finishOrResume)
        var hidden by remember { mutableStateOf(false) }
        val close: () -> Unit = {
            val target = nextPage
            when {
                target != null -> { startActivity(target); finish() }
                completed && drafts.state.value?.working?.dirty != true -> hidden = true
                !busy -> {
                    if (opened) entryFeedback()
                    finish()
                }
            }
        }
        val draft by drafts.state.collectAsStateWithLifecycle()
        val notice = feedback.state.currentSnackbarData != null
        val returning = draft?.working?.dirty == true
        // Undo emits another notice. Keep an exiting editor hidden between
        // the two and keep an unfinished one mounted underneath both.
        if (notice && !returning) SideEffect { completed = true }
        val leaving = ((completed || notice) && !returning) || nextPage != null
        val request = incoming
        if (request != null && !busy && !notice && !completed && nextPage == null) {
            val target = request.getStringExtra("notice")
            val same = request.action == intent.action && target == key &&
                request.getStringExtra("generation") == generation && (key != null || draft?.quick == quick)
            when {
                same -> SideEffect { incoming = null }
                draft?.hasInput == true || key != null || feedback.windows.isNotEmpty() ->
                    DiscardExpense({ incoming = null }) { openShortcut(home, request) }
                else -> LaunchedEffect(request) { openShortcut(home, request) }
            }
        }
        LaunchedEffect(home.cursor.generation) {
            drafts.startWidget(home, model.clock.millis(), quick)
        }
        var receipt by remember { mutableStateOf<String?>(null) }
        BackHandler(completed) { feedback.state.currentSnackbarData?.dismiss() }
        fun go(link: Link, id: String? = null) {
            if (!busy) {
                nextPage = destination(link, id, generation)
                if (hidden) close()
            }
        }
        receipt?.let { id -> DiscardExpense({ receipt = null }) { go(Link.Receipt, id) } }
        val buy: (QuickExpense) -> Unit = { expense ->
            val operation = requireNotNull(draft?.quickOperation)
            model.recordQuickExpense(home, expense, operation, { id ->
                // Undo can fall back to a receipt when another entry depends on the purchase.
                if (drafts.state.value?.hasInput == true) {
                    completed = false
                    receipt = id
                } else go(Link.Receipt, id)
            }) {
                val current = drafts.state.value
                if (current?.quickOperation == operation) {
                    drafts.update(current.copy(quick = false, quickTime = null, quickOperation = newId()))
                }
            }
        }
        // The last use can remove a reserve before its sheet finishes
        // hiding. Keep that final frame available through the exit.
        var last by remember { mutableStateOf(home.position) }
        if (key != null && !busy && !leaving && !hidden) SideEffect { last = home.position }
        val position = if (busy || leaving || hidden) last else home.position
        val reserve = key?.let { position.setAsideItems().find { "reserve-" + it.id == key && it.reserve.cents > 0 } }
        val preset = key?.let { position.catalog.presets.find { "preset-" + it.id == key } }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            if (leaving && nextPage == null) CompositionLocalProvider(LocalFeedbackHost provides feedback) {
                FeedbackWindow(Modifier.navigationBarsPadding().padding(bottom = 16.dp))
            }
            if (hidden) return@Box
            if (generation != null && generation != home.cursor.generation ||
                key != null && preset == null && reserve == null) {
                AlertDialog(onDismissRequest = close, text = { Text("This shortcut changed. Reopen the widget.") },
                    confirmButton = { TextButton(close) { Text("Close") } })
            } else if (key != null && draft != null) {
                QuickDetails(position, reserve?.preset ?: preset, reserve, close, buy, busy = busy || leaving, hideRequested = leaving,
                    start = { go(Link.Home) })
            } else if (draft != null) {
                LaunchedEffect(Unit) {
                    if (!opened) {
                        opened = true
                        entryFeedback()
                    }
                }
                var confirming by remember { mutableStateOf(false) }
                val exit = rememberSheetExit(close, canLeave = {
                    confirming = drafts.state.value?.hasInput == true
                    !confirming
                }, enabled = !busy || leaving)
                LaunchedEffect(leaving) { if (leaving) exit.approved() }
                if (confirming) DiscardExpense({ confirming = false }) {
                    confirming = false
                    exit.approved()
                }
                ModalBottomSheet(
                    onDismissRequest = exit.onDismiss,
                    sheetState = exit.state,
                    sheetGesturesEnabled = !busy && !exit.closing,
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
                        CompositionLocalProvider(LocalFeedbackHost provides feedback) {
                            EntryOverlay(model, drafts, home, busy || leaving || exit.closing, preview, exit.approved,
                                onPin = { go(Link.Presets) }, onBuy = buy,
                                onSetup = { go(Link.Home) }, onReserves = { go(Link.Reserve) },
                                navigate = {}, floating = true)
                            if (!leaving) FeedbackWindow(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
                        }
                        SheetHandle(exit.close, Modifier.align(Alignment.TopCenter), "Close expense entry", !busy && !exit.closing)
                    }
                }
            }
        }
    }
}
