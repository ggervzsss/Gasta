package com.ggervzsss.gasta.app.accounts

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.TextMeasurer

// Representative debit faces, drawn at the same scale as the original deck.
// These dots are ink only. No identifiers or customer details enter the print.
private fun DrawScope.emboss() {
    repeat(16) { i ->
        val x = 26f + i * 13f + (i / 4) * 13f
        drawCircle(Color(0x55000000), 2.5f, Offset(x, 120f))
        drawCircle(Color(0xffeaeef4), 2.4f, Offset(x, 119f))
    }
    repeat(10) { i -> drawCircle(Color(0xccffffff), 1.5f, Offset(25f + i * 8f, 173f)) }
}

private fun DrawScope.mastercard(x: Float = 258f, y: Float = 164f) {
    drawCircle(Color(0xffeb001b), 19f, Offset(x, y))
    drawCircle(Color(0xfff79e1b), 19f, Offset(x + 23f, y))
    drawPath(Path().apply {
        moveTo(x + 11.5f, y - 15.1f)
        cubicTo(x + 21.5f, y - 7.5f, x + 21.5f, y + 7.5f, x + 11.5f, y + 15.1f)
        cubicTo(x + 1.5f, y + 7.5f, x + 1.5f, y - 7.5f, x + 11.5f, y - 15.1f)
    }, Color(0xffff5f00))
}

internal fun DrawScope.bdo(text: TextMeasurer) {
    background(0xff00398c, 0xff0078ce, 0xff00317b)
    repeat(16) { i ->
        drawOval(Color(0x284bdfff), Offset(105f - i * 7f, -229f + i * 3f),
            Size(389f + i * 8f, 338f + i * 4f), style = Stroke(1.2f))
    }
    label(text, "BD", 18f, 9f, 33)
    label(text, "O", 60f, 9f, 33, color = Color(0xffffc72c))
    label(text, "debit", 91f, 21f, 19)
    chip(34f, 69f)
    wave(258f, 70f)
    emboss()
    label(text, "VALID THRU   •• / ••", 113f, 137f, 9)
    mastercard()
}

internal fun DrawScope.bpi(text: TextMeasurer) = translate(0f, 200f) {
    rotate(-90f, Offset.Zero) {
        background(0xff95081e, 0xffe01a2a, 0xffa30621, tall = true)
        // Stagger the over-under crossings of the woven red bands.
        for (row in 0..7) for (col in 0..4) {
            val x = col * 46f - 5f
            val y = row * 46f - 8f
            val across = (row + col) % 2 == 0
            drawRect(if (across) Color(0x20ffb5a3) else Color(0x2984001b),
                Offset(x, y), if (across) Size(42f, 25f) else Size(25f, 42f))
        }
        label(text, "debit", 15f, 16f, 15)
        rotate(90f, Offset(100f, 62f)) { chip(80f, 46f) }
        wave(140f, 49f)
        val gold = Color(0xffffce6a)
        drawPath(Path().apply {
            moveTo(15f, 268f)
            lineTo(37f, 268f)
            lineTo(37f, 283f)
            quadraticTo(36f, 291f, 26f, 296f)
            quadraticTo(16f, 291f, 15f, 283f)
            close()
        }, gold, style = Stroke(2f))
        drawLine(gold, Offset(26f, 269f), Offset(26f, 294f), 2f)
        drawLine(gold, Offset(16f, 279f), Offset(36f, 279f), 2f)
        label(text, "BPI", 42f, 263f, 29)
        mastercard(142f, 281f)
    }
}

internal fun DrawScope.cimb(text: TextMeasurer) {
    background(0xff79001b, 0xffd00622, 0xff8a001e)
    fun arrow(x: Float, y: Float, h: Float, color: Color) {
        drawPath(Path().apply {
            moveTo(x, y)
            lineTo(x + h * .46f, y)
            lineTo(x + h * .96f, y + h / 2)
            lineTo(x + h * .46f, y + h)
            lineTo(x, y + h)
            lineTo(x + h * .5f, y + h / 2)
            close()
        }, color)
    }
    arrow(46f, -56f, 312f, Color(0x24ff9574))
    arrow(182f, -56f, 312f, Color(0x29ff7465))
    arrow(19f, 20f, 22f, Color.White)
    label(text, "CIMB BANK", 46f, 15f, 22)
    chip(34f, 69f, silver = true)
    wave(83f, 72f)
    emboss()
    label(text, "VISA", 226f, 146f, 30, italic = true)
}

internal fun DrawScope.metrobank(text: TextMeasurer) {
    background(0xff003073, 0xff055ab0, 0xff00255d)
    repeat(14) { i ->
        val arc = Path().apply {
            moveTo(80f + 9f * i, 210f)
            cubicTo(230f + i * 4f, 129f, 164f + i * 7f, 48f, 337f, -8f + 6f * i)
        }
        drawPath(arc, Color(0x4633cafa), style = Stroke(2f))
    }
    for (x in listOf(20f, 33f)) for (y in listOf(20f, 33f)) {
        drawRect(Color.White, Offset(x, y), Size(11f, 11f), style = Stroke(2f))
    }
    label(text, "Metrobank", 52f, 14f, 24)
    label(text, "PRIME", 246f, 22f, 15)
    chip(34f, 69f)
    wave(84f, 72f)
    emboss()
    label(text, "debit", 259f, 125f, 12)
    mastercard()
}

internal fun DrawScope.pnb(text: TextMeasurer) {
    background(0xff00687f, 0xff11b8b4, 0xff006782)
    repeat(16) { i ->
        drawOval(Color(0x4fb2fcf8), Offset(-54f, 22f + 5f * i),
            Size(433f, 224f - 6f * i), style = Stroke(.9f))
    }
    drawRect(Color(0xff093a70), Offset(19f, 17f), Size(30f, 30f))
    drawPath(Path().apply {
        moveTo(19f, 17f)
        lineTo(49f, 17f)
        lineTo(19f, 47f)
        close()
    }, Color(0xffed2338))
    drawLine(Color.White, Offset(19f, 47f), Offset(49f, 17f), 3f)
    label(text, "PNB", 56f, 10f, 33)
    label(text, "debit", 251f, 19f, 17)
    chip(34f, 69f)
    wave(84f, 72f)
    emboss()
    mastercard()
}

internal fun DrawScope.securityBank(text: TextMeasurer) {
    background(0xff013970, 0xff0072b3, 0xff004583)
    drawPath(Path().apply {
        moveTo(145f, 0f)
        quadraticTo(291f, 21f, 316f, 186f)
        lineTo(316f, 0f)
        close()
    }, Color(0xfff3f9ff))
    drawArc(Color(0xff87c541), -86f, 73f, false, Offset(-79f, -8f),
        Size(404f, 470f), style = Stroke(7f))
    drawArc(Color(0xff9ddd49), 90f, 180f, false, Offset(19f, 18f), Size(22f, 24f), style = Stroke(5f))
    drawArc(Color.White, -90f, 180f, false, Offset(23f, 18f), Size(22f, 24f), style = Stroke(5f))
    label(text, "Security Bank", 53f, 17f, 19)
    chip(34f, 69f, silver = true)
    wave(84f, 72f)
    emboss()
    mastercard()
}

internal fun DrawScope.unionBank(text: TextMeasurer) {
    background(0xffd54705, 0xffff8512, 0xffec5401)
    for (i in 0..2) {
        drawRoundRect(Color(0x2effe2a1), Offset(113f + i * 37f, -130f),
            Size(151f, 284f), CornerRadius(75f), style = Stroke(19f))
    }
    label(text, "UnionBank", 18f, 12f, 26)
    label(text, "DEBIT", 250f, 20f, 14)
    chip(34f, 69f, silver = true)
    wave(83f, 72f)
    emboss()
    label(text, "VISA", 226f, 146f, 30, italic = true)
}
