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
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.ledger.*

internal data class AccountInk(val accent: Color, val base: Color, val glow: Color, val light: Color)

internal fun Account.ink() = when (institution) {
    Institution.MariBank -> AccountInk(Color(0xffb73603), Color(0xffae3500), Color(0xffed5b12), Color(0xffffb48b))
    Institution.GoTyme -> AccountInk(Color(0xff007276), Color(0xff0c202c), Color(0xff005056), Color(0xff42e3dd))
    Institution.LandBank -> AccountInk(Color(0xff136d2d), Color(0xff005432), Color(0xff408f21), Color(0xffbef39a))
    Institution.GCash -> AccountInk(Color(0xff055cca), Color(0xff001654), Color(0xff064dc2), Color(0xff88caff))
    Institution.Maya -> AccountInk(Color(0xff00734b), Color(0xff111918), Color(0xff143f32), Color(0xff56f1ad))
    Institution.Cash -> AccountInk(Color(0xff914620), Color(0xff5f311e), Color(0xffa2592b), Color(0xffffc08a))
    null -> AccountInk(Color(0xff4843a5), Color(0xff242154), Color(0xff6860ba), Color(0xffb3adff))
}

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
            fun label(value: String, x: Float, y: Float, font: Int, max: Int = 300, italic: Boolean = false) {
                val layout = text.measure(value, style = TextStyle(
                    fontSize = font.sp, fontWeight = if (italic) FontWeight.Black else FontWeight.Bold,
                    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
                    letterSpacing = (if (italic) -1.5f else -0.3f).sp,
                ), softWrap = false, overflow = TextOverflow.Ellipsis,
                    constraints = Constraints(maxWidth = max), density = Density(1f))
                drawText(layout, Color.White, Offset(x, y))
            }
            fun print(painter: Painter?, x: Float, y: Float, width: Float, height: Float = width) {
                if (painter != null) translate(x, y) { with(painter) { draw(Size(width, height)) } }
            }
            when (issuer) {
                Institution.Cash -> {
                    wallet()
                    label(account.name, 23f, 75f, 23, 210)
                    label("Cash on hand", 23f, 151f, 13)
                }
                Institution.Maya -> {
                    background(0xff191a19, 0xff2a2a2a, 0xff1b1b1b)
                    print(mark, 206f, -17f, 91f)
                    chip(33f, 78f)
                    wave(83f, 82f)
                    label("VISA", 223f, 148f, 30, italic = true)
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
                    label("LANDBANK", 43f, 10f, 23)
                    label("Easy Save", 243f, 20f, 12)
                    chip(36f, 69f, silver = true)
                    wave(83f, 73f)
                    label("• • • •      • • • •      • • • •      • • • •", 22f, 111f, 15)
                    label("•• / ••", 179f, 138f, 12)
                    label("• •  • • • • • • • • • •", 22f, 155f, 12)
                    label("E A S Y   S A V E", 22f, 174f, 10)
                    label("VISA", 223f, 143f, 30, italic = true)
                    label("Debit", 273f, 177f, 10)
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
                                    label("VISA", 14f, 12f, 29, italic = true)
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
                                    label("VISA", 13f, 270f, 30, italic = true)
                                }
                            }
                        }
                    }
                }
                null -> {
                    val ink = account.ink()
                    drawRect(Brush.linearGradient(listOf(ink.glow, ink.base), end = Offset(316f, 200f)), size = Size(316f, 200f))
                    label(account.issuer ?: account.name, 20f, 20f, 23, 270)
                    if (account.kind == AccountType.Bank) chip(27f, 80f, silver = true)
                    label(if (account.kind == AccountType.Wallet) "E-wallet" else "Bank", 20f, 155f, 16)
                }
            }
        }
    }
}
