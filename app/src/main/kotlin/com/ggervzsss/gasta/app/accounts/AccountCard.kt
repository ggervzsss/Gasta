package com.ggervzsss.gasta.app.accounts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.rememberTextMeasurer
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.ledger.*

/** Print coordinates come from Accounts/07-final. A portrait card turns
 * counterclockwise as a unit, including its chip and wordmark. The real
 * account name and balance are scalable text outside this illustration. */
@Composable
internal fun AccountCard(account: Account, modifier: Modifier = Modifier) {
    val issuer = account.institution
    val mark = when (issuer) {
        Institution.MariBank -> painterResource(R.drawable.art_card_mari)
        Institution.GoTyme -> painterResource(R.drawable.card_gotyme)
        Institution.LandBank -> painterResource(R.drawable.art_card_land)
        Institution.GCash -> painterResource(R.drawable.art_card_gcash)
        Institution.Maya -> painterResource(R.drawable.card_maya)
        else -> null
    }
    val text = rememberTextMeasurer()
    Canvas(modifier.aspectRatio(316f / 200).clip(RoundedCornerShape(percent = 6))) {
        val ratio = size.width / 316f
        scale(ratio, ratio, Offset.Zero) {
            fun print(painter: Painter?, x: Float, y: Float, width: Float, height: Float = width) {
                if (painter != null) translate(x, y) { with(painter) { draw(Size(width, height)) } }
            }
            when (issuer) {
                Institution.BDO -> bdo(text)
                Institution.BPI -> bpi(text)
                Institution.CIMB -> cimb(text)
                Institution.Metrobank -> metrobank(text)
                Institution.PNB -> pnb(text)
                Institution.SecurityBank -> securityBank(text)
                Institution.UnionBank -> unionBank(text)
                Institution.Cash -> {
                    wallet()
                    label(text, account.name, 23f, 75f, 23, 210)
                    label(text, "Cash on hand", 23f, 151f, 13)
                }
                Institution.Maya -> {
                    background(0xff191a19, 0xff2a2a2a, 0xff1b1b1b)
                    print(mark, 206f, -17f, 91f)
                    chip(33f, 78f)
                    wave(83f, 82f)
                    label(text, "VISA", 223f, 148f, 30, italic = true)
                    val path = Path().apply {
                        moveTo(24f, 202f)
                        lineTo(24f, 164f)
                        for (x in listOf(24f, 64f)) {
                            cubicTo(x, 137f, x + 40f, 137f, x + 40f, 164f)
                            lineTo(x + 40f, 202f)
                            moveTo(x + 40f, 164f)
                        }
                    }
                    drawPath(path, Color(0x15ffffff), style = Stroke(16f))
                }
                Institution.LandBank -> {
                    background(0xffa2c833, 0xff8fbd39, 0xff5aa039, 0xff469835)
                    landPattern()
                    print(mark, 14f, 11f, 26f)
                    label(text, "LANDBANK", 43f, 10f, 23)
                    label(text, "Easy Save", 243f, 20f, 12)
                    chip(36f, 69f, silver = true)
                    wave(83f, 73f)
                    label(text, "• • • •      • • • •      • • • •      • • • •", 22f, 111f, 15)
                    label(text, "•• / ••", 179f, 138f, 12)
                    label(text, "• •  • • • • • • • • • •", 22f, 155f, 12)
                    label(text, "E A S Y   S A V E", 22f, 174f, 10)
                    label(text, "VISA", 223f, 143f, 30, italic = true)
                    label(text, "Debit", 273f, 177f, 10)
                }
                Institution.MariBank, Institution.GoTyme, Institution.GCash -> {
                    translate(0f, 200f) {
                        rotate(-90f, Offset.Zero) {
                            when (issuer) {
                                Institution.MariBank -> {
                                    background(0xffff6a0e, 0xfffb4d08, 0xfff84505, tall = true)
                                    print(mark, 0f, 0f, 200f, 316f)
                                    rotate(90f, Offset(102f, 55f)) { chip(82f, 39f) }
                                    wave(145f, 39f)
                                }
                                Institution.GoTyme -> {
                                    drawRect(Color(0xff02d1d1), size = Size(200f, 316f))
                                    val ink = Color(0xff20222c)
                                    drawRect(ink, size = Size(200f, 60f))
                                    repeat(16) { drawRect(ink, Offset(0f, 60f + it * 11.1f), Size(200f, 10.5f - it * .65f)) }
                                    rotate(90f, Offset(100f, 62f)) { chip(80f, 46f, silver = true) }
                                    label(text, "VISA", 14f, 12f, 29, italic = true)
                                    wave(160f, 16f)
                                    print(mark, 18f, 192f, 164f)
                                }
                                else -> {
                                    drawRect(Brush.radialGradient(listOf(Color(0xff08a9e4), Color(0xff0065b4),
                                        Color(0xff062a78), Color(0xff051b50), Color(0xff05143d)),
                                        Offset(86f, 155f), 167f), size = Size(200f, 316f))
                                    print(mark, 0f, 0f, 200f, 316f)
                                    rotate(90f, Offset(114f, 63f)) { chip(94f, 47f) }
                                    wave(139f, 49f)
                                    label(text, "VISA", 13f, 270f, 30, italic = true)
                                }
                            }
                        }
                    }
                }
                null -> {
                    val ink = account.ink()
                    drawRect(Brush.linearGradient(listOf(ink.glow, ink.base), end = Offset(316f, 200f)), size = Size(316f, 200f))
                    label(text, account.issuer ?: account.name, 20f, 20f, 23, 270)
                    if (account.kind == AccountType.Bank) chip(27f, 80f, silver = true)
                    label(text, if (account.kind == AccountType.Wallet) "E-wallet" else "Bank", 20f, 155f, 16)
                }
            }
        }
    }
}
