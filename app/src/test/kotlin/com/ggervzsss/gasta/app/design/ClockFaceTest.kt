package com.ggervzsss.gasta.app.design

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Test

class ClockFaceTest {
    @Test fun everyTickCanBeSelectedClockwiseFromTheTop() {
        for (tick in 0..59) {
            val angle = tick * PI / 30
            val x = sin(angle).toFloat()
            val y = -cos(angle).toFloat()
            assertEquals(tick, clockNumber(x, y, true))
            if (tick % 5 == 0) assertEquals(if (tick == 0) 12 else tick / 5, clockNumber(x, y, false))
        }
    }

    @Test fun roundAcrossMidnight() {
        assertEquals(0, clockNumber(-.01f, -1f, true))
        assertEquals(12, clockNumber(.01f, -1f, false))
        assertEquals(59, clockNumber(-.11f, -1f, true))
    }
}
