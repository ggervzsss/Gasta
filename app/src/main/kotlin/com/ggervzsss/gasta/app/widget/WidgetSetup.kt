package com.ggervzsss.gasta.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaApplication
import com.ggervzsss.gasta.app.design.DiscardChanges
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.preferences
import com.ggervzsss.gasta.app.settings.DisplayPreferences
import com.ggervzsss.gasta.app.settings.LocalPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json

internal data class PreviewRequest(val options: WidgetOptions, val width: Int, val height: Int, val dark: Boolean)

internal data class PreviewFrame(val request: PreviewRequest, val panel: Panel?) {
    fun readyFor(target: PreviewRequest) = request == target && panel != null
}

// Keep the last complete frame and its dimensions until the newest render
// finishes. A failed or superseded request must never unlock Save.
@Composable
internal fun rememberPreview(request: PreviewRequest, render: suspend () -> Panel): PreviewFrame? {
    val frame by produceState<PreviewFrame?>(null, request) {
        val panel = withContext(Dispatchers.Default) {
            try {
                render()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { null }
        }
        value = PreviewFrame(request, panel)
    }
    return frame
}

class WidgetSetup : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        val kind = widgetKind(id) ?: return finish()
        enableEdgeToEdge()
        setContent {
            var error by remember { mutableStateOf(false) }
            var preferences by remember { mutableStateOf(com.ggervzsss.gasta.app.settings.Appearance()) }
            val data by produceState<WidgetData?>(null) {
                try {
                    val store = (application as GastaApplication).ledger.get()
                    preferences = DisplayPreferences.read(application.preferences.data.first())
                    value = WidgetData(store.summary(), store)
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { error = true }
            }
            val systemDark = isSystemInDarkTheme()
            com.ggervzsss.gasta.app.settings.ApplyPreferences(preferences) {
                GastaTheme(systemDark, preferences.systemFont) {
                    Surface(Modifier.fillMaxSize()) {
                        val snapshot = data
                        when {
                            error -> Box(contentAlignment = Alignment.Center) {
                                TextButton({ finish() }) { Text("Couldn’t load widget · Close") }
                            }
                            snapshot == null -> Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                            else -> Setup(id, kind, snapshot, systemDark) {
                                setResult(RESULT_OK, result)
                                finish()
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Setup(id: Int, kind: Kind, data: WidgetData, dark: Boolean, done: () -> Unit) {
        val generation = data.home.cursor.generation
        val original = remember { widgetSettings(id) }
        val initial = remember {
            val current = (original ?: WidgetOptions(mode = "Default")).forLedger(generation)
            val catalog = data.position.catalog
            current.copy(
                accounts = current.accounts.filter { data.position.accounts[it]?.archived == false },
                presets = current.presets.filter { id -> catalog.presets.any { it.id == id && !catalog.isArchived(it.category) } },
                generation = generation,
            )
        }
        var json by rememberSaveable { mutableStateOf(Json.encodeToString(initial)) }
        val options = remember(json) { Json.decodeFromString<WidgetOptions>(json).forLedger(generation) }
        val change = { next: WidgetOptions -> json = Json.encodeToString(next.copy(generation = generation)) }
        var format by rememberSaveable {
            val (width, height) = widgetDimensions(id, kind)
            mutableIntStateOf(kind.format(width, height))
        }
        val size = kind.formats[format]
        val width = size.first().digitToInt() * 80
        val height = size.last().digitToInt() * 76
        val theme = LocalPreferences.current.theme
        val request = PreviewRequest(options, width, height, dark)
        val frame = rememberPreview(request) {
            Panel(this@WidgetSetup, kind, options, width, height, dark, theme).render(data)
        }
        val preview = frame?.panel
        val ready = frame?.readyFor(request) == true
        val scope = rememberCoroutineScope()
        var saving by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        var confirming by rememberSaveable { mutableStateOf(false) }
        // Preview size only changes the illustration and is never saved.
        val cancel = {
            if (!saving) {
                if (options != initial) confirming = true else finish()
            }
        }
        BackHandler(onBack = cancel)
        if (confirming) DiscardChanges({ confirming = false }) { finish() }
        val valid = when (kind) {
            Kind.Actions -> options.actions.isNotEmpty()
            Kind.Balance -> options.accounts.any { data.position.accounts[it]?.archived == false }
            Kind.Presets -> options.followPins || data.position.widgetPresets(options).isNotEmpty()
            else -> true
        }
        Column(Modifier.safeDrawingPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(kind.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(cancel, enabled = !saving) { Text("Cancel") }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Keep the size and style controls stationary even when the
                // previous bitmap gives way to a taller or failed render.
                val previewHeight = kind.formats.maxOf { it.last().digitToInt() * 76 }
                val sky = if (dark) listOf(Color(0xff132d61), Color(0xff52779c))
                    else listOf(Color(0xff9dccff), Color(0xff5088ca))
                Box(Modifier.fillMaxWidth().background(Brush.linearGradient(sky), MaterialTheme.shapes.extraLarge)
                    .padding(4.dp).height(previewHeight.dp), contentAlignment = Alignment.Center) {
                    if (frame?.request == request && preview == null) Text("Preview unavailable. Try another option.")
                    val shown = frame?.request ?: request
                    val bounds = Modifier.widthIn(max = shown.width.dp).fillMaxWidth()
                        .aspectRatio(shown.width.toFloat() / shown.height)
                    if (preview == null) Spacer(bounds)
                    else Image(preview.bitmap.asImageBitmap(), preview.targets.joinToString { it.description }, bounds)
                }
                Choices("Preview size", size, kind.formats.toList()) { format = kind.formats.indexOf(it) }
                Text("Resize on your home screen to change the layout.", style = MaterialTheme.typography.bodySmall)
                Choices("Style", options.style, listOf("Gasta", "Glass", "Solid", "System")) { change(options.copy(style = it)) }
                Choices("Appearance", options.mode, listOf("Default", "Automatic", "Light", "Dark")) { change(options.copy(mode = it)) }
                WidgetChoices(kind, data.position, options, change)
                Text("Anyone who can see your home screen can see these details.",
                    style = MaterialTheme.typography.bodySmall)
            }
            if (failed) Text("Couldn’t save. Try again.", color = MaterialTheme.colorScheme.error)
            Button({
                saving = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            check(widgetKind(id) == kind)
                            val encoded = Json.encodeToString(options.copy(generation = generation))
                            // A failed disk write must leave setup open for retry.
                            @Suppress("UseKtx") // The edit extension discards the commit result.
                            val pending = widgets.edit().putString(id.toString(), encoded)
                            check(pending.commit())
                            publishWidgets(intArrayOf(id))
                        }
                        done()
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { failed = true; saving = false }
                }
            }, Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = valid && ready && !saving) {
                Text(if (original == null) "Add widget" else "Save changes")
            }
        }
    }
}
