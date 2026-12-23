package com.ggervzsss.gasta.app.design

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import kotlinx.serialization.json.Json

internal inline fun <reified T> draftItems() = Saver<SnapshotStateList<T>, String>(
    save = { Json.encodeToString(it.toList()) },
    restore = { Json.decodeFromString<List<T>>(it).toMutableStateList() },
)
