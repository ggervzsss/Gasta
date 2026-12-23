package com.ggervzsss.gasta.app.accounts

import androidx.compose.ui.graphics.Color
import com.ggervzsss.gasta.ledger.Account
import com.ggervzsss.gasta.ledger.Institution
import com.ggervzsss.gasta.ledger.institution

/** Statement action, header gradient endpoints and dark theme action. */
internal data class AccountInk(val accent: Color, val base: Color, val glow: Color, val light: Color)

internal fun Account.ink() = when (institution) {
    Institution.MariBank -> AccountInk(Color(0xffb73603), Color(0xffae3500), Color(0xffca4806), Color(0xffffb48b))
    Institution.GoTyme -> AccountInk(Color(0xff007276), Color(0xff0c202c), Color(0xff005056), Color(0xff42e3dd))
    Institution.LandBank -> AccountInk(Color(0xff136d2d), Color(0xff005432), Color(0xff38821c), Color(0xffbef39a))
    Institution.GCash -> AccountInk(Color(0xff055cca), Color(0xff001654), Color(0xff064dc2), Color(0xff88caff))
    Institution.Maya -> AccountInk(Color(0xff00734b), Color(0xff111918), Color(0xff143f32), Color(0xff56f1ad))
    Institution.BDO -> AccountInk(Color(0xff0048a0), Color(0xff032565), Color(0xff005cbf), Color(0xffffcf54))
    Institution.BPI -> AccountInk(Color(0xffad1229), Color(0xff780c26), Color(0xffbd172a), Color(0xffffb1b8))
    Institution.CIMB -> AccountInk(Color(0xff930825), Color(0xff520d26), Color(0xffa40a2a), Color(0xffff9f99))
    Institution.Metrobank -> AccountInk(Color(0xff004990), Color(0xff002856), Color(0xff0063a6), Color(0xff8ddcff))
    Institution.PNB -> AccountInk(Color(0xff006677), Color(0xff062d5f), Color(0xff006b78), Color(0xff7ae5df))
    Institution.SecurityBank -> AccountInk(Color(0xff004d83), Color(0xff003c69), Color(0xff005f89), Color(0xffb8e782))
    Institution.UnionBank -> AccountInk(Color(0xffa63e00), Color(0xff812600), Color(0xffb44705), Color(0xffffb785))
    Institution.Cash -> AccountInk(Color(0xff914620), Color(0xff5f311e), Color(0xffa2592b), Color(0xffffc08a))
    null -> AccountInk(Color(0xff4843a5), Color(0xff242154), Color(0xff6860ba), Color(0xffb3adff))
}
