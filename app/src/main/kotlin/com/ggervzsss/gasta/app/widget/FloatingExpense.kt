package com.ggervzsss.gasta.app.widget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.entry.DraftModel
import com.ggervzsss.gasta.app.entry.EntryOverlay
import com.ggervzsss.gasta.app.presets.*
import com.ggervzsss.gasta.app.settings.ApplyPreferences
import com.ggervzsss.gasta.ledger.*
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@AndroidEntryPoint
class FloatingExpense : ComponentActivity() {
    private val model by viewModels<GastaModel>()
    private val drafts by viewModels<DraftModel>()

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
                        val close = { model.dismissError(); if (home == null) finish() }
                        AlertDialog(onDismissRequest = close, text = { Text(it) },
                            confirmButton = { TextButton(close) { Text("Close") } })
                    }
                }
            }
        }
    }

    @Composable
    private fun Editor(home: Dashboard) {
        val busy by model.busy.collectAsStateWithLifecycle()
        val quick = intent.action == "gasta.widget.Quick"
        val key = intent.getStringExtra("notice")
        val generation = intent.getStringExtra("generation")
        val preview = remember { Animatable(0f) }
        var shown by remember { mutableStateOf(false) }
        var saved by remember { mutableStateOf<SaveNotice?>(null) }
        val close = { if (!busy) finish() }
        val draft by drafts.state.collectAsStateWithLifecycle()
        LaunchedEffect(home.cursor.generation) {
            drafts.startWidget(home, model.clock.millis(), quick)
            shown = true
        }
        LaunchedEffect(model) {
            model.notices.collectLatest {
                saved = it
                delay(if (it.undo == null) 1100 else 4000)
                finish()
            }
        }
        BackHandler { close() }
        fun go(link: Link, id: String? = null) {
            if (!busy) {
                startActivity(destination(link, id, generation))
                finish()
            }
        }
        val buy: (QuickExpense) -> Unit = { expense ->
            model.recordQuickExpense(home, expense, requireNotNull(draft?.quickOperation), { go(Link.Receipt, it) }) {}
        }
        val position = home.position
        val reserve = key?.let { position.setAsideItems().find { "reserve-" + it.id == key && it.reserve.cents > 0 } }
        val preset = key?.let { position.catalog.presets.find { "preset-" + it.id == key } }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            val notice = saved
            if (notice != null) {
                Snackbar(Modifier.navigationBarsPadding().padding(16.dp), action = {
                    notice.undo?.let { undo ->
                        TextButton({ saved = SaveNotice("Undoing…"); undo() }, enabled = !busy) { Text("Undo") }
                    }
                }) { Text(notice.message) }
            } else if (generation != null && generation != home.cursor.generation ||
                key != null && preset == null && reserve == null) {
                AlertDialog(onDismissRequest = close, text = { Text("This shortcut changed. Reopen the widget.") },
                    confirmButton = { TextButton(close) { Text("Close") } })
            } else if (key != null && draft != null) {
                QuickDetails(position, reserve?.preset ?: preset, reserve, close, buy, busy = busy,
                    start = { go(Link.Home) })
            } else {
                AnimatedVisibility(shown, enter = slideInVertically(tween(240)) { it / 2 } + fadeIn()) {
                    Column {
                        Spacer(Modifier.fillMaxWidth().weight(1f).clickable(onClick = close))
                        Surface(Modifier.fillMaxWidth().fillMaxHeight(.9f),
                            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
                            EntryOverlay(model, drafts, home, busy, preview, close,
                                onManage = { _, _ -> go(Link.Presets) }, onBuy = buy,
                                onSetup = { go(Link.Home) }, onReserves = { go(Link.Reserve) },
                                navigate = {}, floating = true)
                        }
                    }
                }
            }
        }
    }
}
