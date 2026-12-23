package com.ggervzsss.gasta.app.accounts

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp

internal fun DrawScope.label(
    text: TextMeasurer, value: String, x: Float, y: Float, font: Int,
    max: Int = 300, italic: Boolean = false, color: Color = Color.White,
) {
    val layout = text.measure(value, style = TextStyle(
        fontSize = font.sp, fontWeight = if (italic) FontWeight.Black else FontWeight.Bold,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        letterSpacing = (if (italic) -1.5f else -0.3f).sp,
    ), softWrap = false, overflow = TextOverflow.Ellipsis,
        constraints = Constraints(maxWidth = max), density = Density(1f))
    drawText(layout, color, Offset(x, y))
}

internal fun DrawScope.background(vararg colors: Long, tall: Boolean = false) {
    val frame = if (tall) Size(200f, 316f) else Size(316f, 200f)
    drawRect(Brush.linearGradient(colors.map { Color(it) }, end = Offset(frame.width, frame.height)), size = frame)
}

internal fun DrawScope.wave(x: Float, y: Float) {
    repeat(4) { index ->
        val r = 8f + index * 5f
        drawArc(Color.White, -34f, 68f, false, Offset(x - r, y + 13f - r), Size(2*r, 2*r),
            style = Stroke(2.2f, cap = StrokeCap.Round))
    }
}

internal fun DrawScope.chip(x: Float, y: Float, silver: Boolean = false) = translate(x, y) {
    val foil = if (silver) listOf(Color(0xff8c9099), Color(0xffecedef), Color(0xffb4b8bd), Color(0xffeeeff0))
        else listOf(Color(0xff92784b), Color(0xfff3ddac), Color(0xffae9967), Color(0xfff6eac1))
    drawRoundRect(Brush.linearGradient(foil, end = Offset(40f, 32f)), size = Size(40f, 32f), cornerRadius = CornerRadius(5f))
    val ink = Color(0x88504636)
    drawRoundRect(ink, Offset(13f, 6f), Size(14f, 20f), CornerRadius(5f), style = Stroke(.9f))
    for (side in listOf(0f, 40f)) {
        val inward = if (side == 0f) 1 else -1
        for (row in listOf(11f, 21f)) drawLine(ink, Offset(side, row), Offset(side + inward * 13, row))
        drawLine(ink, Offset(side + inward * 4, 0f), Offset(side + inward * 15, 7f))
        drawLine(ink, Offset(side + inward * 4, 32f), Offset(side + inward * 15, 25f))
    }
}

internal fun DrawScope.landPattern() {
    val line = Color(0x5446822e)
    repeat(23) { i ->
        val path = Path().apply {
            moveTo(5f + i * 5f, -12f)
            quadraticTo(133f + i * 3.8f, 52f, 164f + i * 3f, 215f)
        }
        drawPath(path, line, style = Stroke(.9f))
        drawOval(line, Offset(-160f - i * 6, 118f - i * 4),
            Size(378f + i * 12, 228f + i * 8), style = Stroke(.8f))
    }
}

internal fun DrawScope.wallet() {
    drawRoundRect(Color(0xff602f1c), Offset(1f, 13f), Size(305f, 151f), CornerRadius(20f))
    rotate(-5f, Offset(94f, 36f)) {
        drawRoundRect(Color(0xff84d2cf), Offset(12f, 19f), Size(222f, 48f), CornerRadius(6f))
    }
    rotate(6f, Offset(154f, 28f)) {
        drawRoundRect(Color(0xffd2deb0), Offset(85f, 7f), Size(194f, 46f), CornerRadius(4f))
        repeat(41) { i ->
            val x = 95f + i * 4
            drawLine(Color(0xffa0bc92), Offset(x, 10f), Offset(x + 8f, 40f))
        }
    }
    val leather = Brush.linearGradient(listOf(Color(0xffb96530), Color(0xff91441e), Color(0xff602f1c)),
        Offset(0f, 32f), Offset(316f, 199f))
    val stitches = Stroke(1.35f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f)))
    drawRoundRect(leather, Offset(0f, 32f), Size(316f, 167f), CornerRadius(20f))
    drawRoundRect(Color(0x9efcc48c), Offset(6f, 38f), Size(304f, 155f), CornerRadius(15f), style = stitches)
    drawRoundRect(Color(0x88311807), Offset(249f, 91f), Size(94f, 54f), CornerRadius(26f))
    drawRoundRect(leather, Offset(250f, 89f), Size(91f, 51f), CornerRadius(26f))
    drawRoundRect(Color(0x9efcc48c), Offset(256f, 95f), Size(90f, 39f), CornerRadius(20f), style = stitches)
    drawCircle(Color(0xff5e3417), 11f, Offset(275f, 114f))
    drawCircle(Brush.linearGradient(listOf(Color(0xfff9d98f), Color(0xff9f622f), Color(0xffe9b96c)),
        Offset(270f, 104f), Offset(281f, 124f)), 10f, Offset(275f, 114f))
}
