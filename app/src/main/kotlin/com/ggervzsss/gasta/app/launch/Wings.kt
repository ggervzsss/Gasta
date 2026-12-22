package com.ggervzsss.gasta.app.launch

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.cos

/** The three original key poses from bird-flight.js. Interpolate the control points
 * instead of rotating a flat wing. Both wings reuse the same working path. */
internal class Wings(dark: Boolean) {
    private val line = if (dark) Color(0xFF90D4FF) else Color(0xFF093C91)
    private val outline = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val farOutline = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val check = Stroke(7.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val path = Path()
    private val wing = Curve(
        intArrayOf(-1, 7, -19, -39, -62, -22, -114, -82, -119, -59, -110, -44, -96, -32, -114, -41, -125, -53, -127, -24, -98, -9, -111, -12, -121, -19, -115, 6, -96, 12, -74, 16, -83, 20, -98, 19, -69, 49, -18, 49, -1, 7),
        intArrayOf(-1, 7, -26, -24, -76, -5, -140, -12, -136, 3, -117, 13, -99, 13, -117, 13, -126, 12, -115, 32, -89, 30, -101, 32, -110, 31, -98, 45, -76, 45, -63, 41, -71, 48, -83, 50, -46, 60, -8, 39, -1, 7),
        intArrayOf(-1, 7, -42, -14, -76, 33, -101, 72, -88, 77, -72, 72, -62, 63, -71, 75, -79, 81, -61, 88, -44, 73, -50, 83, -54, 87, -35, 88, -22, 73, -17, 60, -17, 67, -20, 75, 4, 66, 13, 28, -1, 7),
    )
    private val shine = Curve(
        intArrayOf(-102, -61, -88, -33, -53, -22, -22, -12, -14, 1, -33, -10, -62, -15, -99, -27, -102, -61),
        intArrayOf(-126, -5, -109, 2, -61, -2, -26, -6, -13, 5, -31, 1, -65, 5, -109, 12, -126, -5),
        intArrayOf(-88, 66, -70, 35, -50, 26, -31, 12, -12, 14, -32, 18, -50, 36, -75, 58, -88, 66),
    )
    private val tick = Curve(
        intArrayOf(-66, -5, -48, 15, -26, -4),
        intArrayOf(-61, 15, -46, 29, -23, 11),
        intArrayOf(-49, 40, -30, 49, -16, 25),
    )

    private class Curve(val up: IntArray, val mid: IntArray, val down: IntArray) {
        var phase = 0f
        operator fun get(i: Int) = mid[i] +
            phase * (down[i] - up[i] + phase * (up[i] - 2 * mid[i] + down[i])) * .5f
    }

    fun draw(scope: DrawScope, phase: Float, fold: Float, far: Boolean) = with(scope) {
        val r = -cos(if (far) phase - .16f else phase)
        withTransform({
            if (far) {
                translate(29f, -10f)
                scale(-.84f + .74f * fold, .82f - .44f * fold, Offset.Zero)
            } else {
                translate(-7f, -3f)
                scale(1f - .58f * fold, 1f - .45f * fold, Offset.Zero)
            }
        }) {
            val w = wing
            w.phase = r
            path.apply {
                rewind()
                moveTo(w[0], w[1])
                cubicTo(w[2], w[3], w[4], w[5], w[6], w[7])
                cubicTo(w[8], w[9], w[10], w[11], w[12], w[13])
                for (i in 14..22 step 4) quadraticTo(w[i], w[i + 1], w[i + 2], w[i + 3])
                cubicTo(w[26], w[27], w[28], w[29], w[30], w[31])
                quadraticTo(w[32], w[33], w[34], w[35])
                cubicTo(w[36], w[37], w[38], w[39], w[40], w[41])
                close()
            }
            drawPath(path, if (far) Color(0xFF1061CB) else Color(0xFF0D71E9))
            drawPath(path, line, style = if (far) farOutline else outline)
            if (!far) {
                val light = shine
                light.phase = r
                path.apply {
                    rewind()
                    moveTo(light[0], light[1])
                    for (i in 2..14 step 4) quadraticTo(light[i], light[i + 1], light[i + 2], light[i + 3])
                    close()
                }
                drawPath(path, Color(0xFF77C9FF))
                val mark = tick
                mark.phase = r
                path.apply {
                    rewind()
                    moveTo(mark[0], mark[1])
                    lineTo(mark[2], mark[3])
                    lineTo(mark[4], mark[5])
                }
                drawPath(path, Color.White, style = check)
            }
        }
    }
}
