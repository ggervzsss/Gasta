package com.ggervzsss.gasta.app.accounts

import com.ggervzsss.gasta.app.design.ProtectSheetChanges
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.ggervzsss.gasta.app.design.GastaSheet
import com.ggervzsss.gasta.app.design.Primary
import com.ggervzsss.gasta.app.settings.Feedback
import com.ggervzsss.gasta.app.settings.interactionFeedback
import com.ggervzsss.gasta.ledger.Account
import kotlin.math.roundToInt

@Composable
internal fun ReorderAccounts(
    ordered: List<String>, accounts: Map<String, Account>, close: () -> Unit, save: (List<String>) -> Unit,
) {
    GastaSheet("Reorder accounts", close) {
        var ids by rememberSaveable(ordered) { mutableStateOf(ordered) }
        ProtectSheetChanges(ids != ordered)
        val feedback = interactionFeedback(Feedback.Reorder)
        val scroll = rememberScrollState()
        val height = 68.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val step = with(LocalDensity.current) { height.roundToPx() }
        val boundary = ordered.count { !accounts.getValue(it).archived }
        var dragging by remember { mutableStateOf<String?>(null) }
        var origin by remember { mutableIntStateOf(0) }
        var top by remember { mutableFloatStateOf(0f) }
        fun move(from: Int, to: Int) {
            if (from == to) return
            ids = ArrayList(ids).apply { add(to, removeAt(from)) }
            feedback()
        }
        fun range(index: Int) = if (index < boundary) 0 until boundary else boundary until ids.size
        fun update(id: String) {
            val index = ids.indexOf(id)
            val target = ((top + scroll.value) / step).roundToInt().coerceIn(range(index))
            move(index, target)
        }
        // Keep the handle under the finger even while the viewport scrolls past it.
        val edge by remember(step) { derivedStateOf {
            when {
                dragging == null -> 0
                top < 0 && scroll.canScrollBackward -> -1
                top + step > scroll.viewportSize && scroll.canScrollForward -> 1
                else -> 0
            }
        } }
        LaunchedEffect(dragging, edge) {
            val id = dragging ?: return@LaunchedEffect
            if (edge == 0) return@LaunchedEffect
            var previous = withFrameNanos { it }
            while (edge != 0 && id == dragging) {
                val now = withFrameNanos { it }
                val seconds = ((now - previous) / 1e9f).coerceAtMost(.05f)
                previous = now
                if (scroll.scrollBy(edge * step * 6f * seconds) == 0f) break
                update(id)
            }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(scroll, enabled = dragging == null)) {
            ids.forEachIndexed { index, id ->
                key(id) {
                    val account = accounts.getValue(id)
                    val held = dragging == id
                    val ink = MaterialTheme.colorScheme.primary
                    val limits = range(index)
                    var menu by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().height(height).zIndex(if (held) 1f else 0f)
                        .offset {
                            IntOffset(0, if (held) (top + scroll.value - index * step).roundToInt() else 0)
                        }.then(if (held) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.shapes.medium) else Modifier),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box {
                            IconButton({ menu = true }, enabled = limits.first != limits.last,
                                modifier = Modifier.size(48.dp).semantics {
                                    contentDescription = "Reorder ${account.name}"
                                }.pointerInput(id, step, boundary) {
                                    if (limits.first == limits.last) return@pointerInput
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            origin = ids.indexOf(id)
                                            top = origin * step - scroll.value.toFloat()
                                            dragging = id
                                        },
                                        onVerticalDrag = { change, distance ->
                                            change.consume()
                                            top += distance
                                            update(id)
                                        },
                                        onDragEnd = { dragging = null },
                                        onDragCancel = {
                                            move(ids.indexOf(id), origin)
                                            dragging = null
                                        },
                                    )
                                }) {
                                Canvas(Modifier.size(24.dp)) {
                                    for (x in 1..2) for (y in 1..3) {
                                        drawCircle(ink, 1.8.dp.toPx(), Offset(size.width * x / 3, size.height * y / 4))
                                    }
                                }
                            }
                            DropdownMenu(menu, { menu = false }) {
                                if (index > limits.first) DropdownMenuItem({ Text("Move up") }, {
                                    menu = false
                                    move(index, index - 1)
                                })
                                if (index < limits.last) DropdownMenuItem({ Text("Move down") }, {
                                    menu = false
                                    move(index, index + 1)
                                })
                            }
                        }
                        AccountPreview(account)
                        Column(Modifier.weight(1f)) {
                            Text(account.name, style = MaterialTheme.typography.titleSmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (account.archived) "Archived" else account.kind.display,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Primary("Save order", dragging == null && ids.toSet() == accounts.keys) { save(ids) }
    }
}
