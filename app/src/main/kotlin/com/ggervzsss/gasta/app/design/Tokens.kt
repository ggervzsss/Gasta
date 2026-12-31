package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

internal object GastaSize {
    val gutter = 20.dp
    val rowGap = 12.dp
    val dockWidth = 226.dp
    val dockHeight = 66.dp
    val dockInset = 14.dp
    val dockClearance = dockHeight + dockInset
    val touch = 48.dp
    val toolbarIcon = 22.dp
    val inlineIcon = 18.dp
    val illustration = 40.dp
    val actionHeight = 52.dp
    val actionShape = RoundedCornerShape(17.dp)
    val cardRadius = 28.dp
    val sheetRadius = 29.dp
    val sheetShape = RoundedCornerShape(topStart = sheetRadius, topEnd = sheetRadius)
}

internal object GastaMotion {
    const val Press = 120
    const val PageOpen = 240
    const val PageBack = 210
    const val DockOpen = 220
    const val DockBack = 150
    const val Fade = 160
    const val SheetForward = 200
    const val SheetReturn = 180
    const val Tab = 140
    const val EntryOpen = 260
    const val EntryClose = 190
    const val Flight = 2360
}
