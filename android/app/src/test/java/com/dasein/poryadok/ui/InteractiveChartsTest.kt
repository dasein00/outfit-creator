package com.dasein.poryadok.ui

import com.dasein.poryadok.data.Settings
import com.dasein.poryadok.logic.Movement
import com.dasein.poryadok.logic.StepHours
import com.dasein.poryadok.ui.common.hourIndex
import com.dasein.poryadok.ui.common.ChartZoom
import com.dasein.poryadok.ui.common.RingPart
import com.dasein.poryadok.ui.common.nearestSample
import com.dasein.poryadok.ui.common.sectorAt
import androidx.compose.ui.graphics.Color
import com.dasein.poryadok.ui.finance.FinancePoint
import com.dasein.poryadok.ui.finance.plotRange
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class InteractiveChartsTest {
    @Test fun dateFollowsSelectionWithoutRestartingForEveryPixel() {
        val chart = ChartZoom()
        val roll = chart.dateRoll
        chart.select(4, 105f)
        assertEquals(4, roll.to)
        assertEquals(1f, roll.progress, 0f)
        chart.select(5, 116f)
        chart.select(5, 119f)
        assertEquals(4, roll.from)
        assertEquals(5, roll.to)
        assertEquals(119f, chart.cursorX, 0f)
        chart.select(9, 180f)
        assertEquals(5, roll.from)
        assertEquals(9, roll.to)
        chart.reset()
        assertEquals(-1, roll.to)
        chart.select(2, 55f)
        assertEquals(2, roll.from)
        assertEquals(1f, roll.progress, 0f)
    }


    @Test fun cursorContinuesBetweenMeasurementsAndResetClearsIt() {
        val z = ChartZoom()
        val samples = listOf(0, 9, 20)
        for (x in 0..200) {
            z.select(nearestSample(samples, x / 10f), x.toFloat())
            assertEquals(x.toFloat(), z.cursorX, 0f)
            assertEquals(when { x <= 45 -> 0; x <= 145 -> 9; else -> 20 }, z.selected)
        }
        z.reset()
        assertTrue(z.cursorX.isNaN())
        assertEquals(-1, z.selected)
        assertEquals(-1, nearestSample(emptyList(), 1f))
    }

    @Test fun sectorsFollowValuesClockwiseAndSkipZeroes() {
        val data = listOf(0.0, 2.0, 0.0, 1.0, 1.0).map { RingPart("", it, Color.Blue) }
        assertEquals(1, sectorAt(data, 0f, -1f))
        assertEquals(1, sectorAt(data, 1f, 0f))
        assertEquals(3, sectorAt(data, -1f, 1f))
        assertEquals(4, sectorAt(data, -1f, -1f))
        assertEquals(-1, sectorAt(data, 0f, 0f))
        assertEquals(-1, sectorAt(data.take(1), 0f, 1f))
    }

    @Test fun clockStartsAtMidnightAndWrapsClockwise() {
        for (h in 0..23) {
            val a = h * PI / 12
            assertEquals(h, hourIndex(sin(a).toFloat(), -cos(a).toFloat()))
        }
        assertEquals(0, hourIndex(-.05f, -1f))
        assertEquals(23, hourIndex(-.18f, -1f))
    }

    @Test fun cadenceUsesOnlyTimedStepsAndDoesNotCountBothSourcesTwice() {
        val sensor = StepHours.encode(mapOf(42L to IntArray(24) { if (it == 2) 400 else 0 }))
        val s = Settings(sensorHours = sensor, sensorCadence = "42:2/100=240", hcMinutes = "42:120=86,121=12")
        val d = Movement.day(s, 42, 600, 80.0, 181.0)
        assertEquals(400, d.steps.sum())
        assertEquals(86, d.belowHundred[2])
        assertEquals(240, d.atLeastHundred[2])
        assertEquals(74, d.steps[2] - d.belowHundred[2] - d.atLeastHundred[2])
        val untimed = Movement.day(Settings(), 42, 1500, 70.0, null)
        assertEquals(0, untimed.steps.sum())
    }

    @Test fun splitKeepsEveryHourAndEveryCalorie() {
        val d = Movement.Day(IntArray(24), DoubleArray(24) { (it * .39) % 4 }, 0, 0, 0.0)
        for (f in listOf(0.0, .0001, .05, .255, .77, 1.0)) {
            val rest = (1741 * f).roundToInt()
            val totals = Movement.hourly(rest, f, d)
            val split = Movement.hourlyRest(rest, f, totals)
            assertEquals(rest, split.sum())
            for (h in 0..23) {
                assertTrue(split[h] in 0..totals[h].toInt())
                if (h >= 24*f) assertEquals(0, totals[h].toInt())
            }
        }
    }

    @Test fun stableAndNegativeBalancesUseSeparateAmounts() {
        fun range(vararg values: Double, bars: Boolean = false) =
            plotRange(values.map { FinancePoint("", "", it) }, bars)
        assertEquals(.5f, range(-600.0, -600.0).ratio(-600.0), .001f)
        assertTrue(range(-400.0, 100.0).ratio(0.0) > .5f)
        assertTrue(range(1e9, 1e9 + .01).ratio(1e9 + .01) > .8f)
        assertEquals(0f, range(0.0, 0.0, bars = true).ratio(0.0), 0f)
    }
}
