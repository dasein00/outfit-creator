package com.dasein.poryadok.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Все цифры вымышленные. */
class TrendsTest {
    private val p = Person(male = true, heightCm = 180.0, age = 30)
    private val d = Dates.day(0).let { java.time.LocalDate.of(2026, 3, 10).toEpochDay() }

    private fun input(day: Long, weight: Double, hour: Int = 8, fat: Double? = null, fatKg: Double? = null) =
        Trends.Input(day, day * 86_400_000L + hour * 3_600_000L, hour, BodyReading(weight, fatPct = fat), fatKg = fatKg)

    @Test
    fun windows() {
        assertEquals((d - 6)..d, Trends.window(Trends.Period.WEEK, d, 0))
        assertEquals((d - 13)..(d - 7), Trends.window(Trends.Period.WEEK, d, 1))
        assertEquals(java.time.LocalDate.of(2026, 2, 11).toEpochDay()..d, Trends.window(Trends.Period.MONTH, d, 0))
        assertEquals(java.time.LocalDate.of(2025, 3, 11).toEpochDay()..d, Trends.window(Trends.Period.YEAR, d, 0))
        assertEquals((d - 19)..(d - 10), Trends.window(Trends.Period.CUSTOM, d, 1, d - 9, d))
    }

    @Test
    fun dailyTakesLastOfDayAndFiltersByDayPart() {
        val list = listOf(input(d - 1, 80.0), input(d, 79.0, 8), input(d, 79.6, 20))
        assertEquals(listOf(d - 1 to 80.0, d to 79.6), Trends.daily("weight", list, p))
        assertEquals(listOf(d - 1 to 80.0, d to 79.0), Trends.daily("weight", list, p, Trends.DayPart.MORNING))
        assertEquals(listOf(d to 79.6), Trends.daily("weight", list, p, Trends.DayPart.EVENING))
        assertTrue(Trends.DayPart.EVENING.has(2))
        assertTrue(!Trends.DayPart.MORNING.has(2))
    }

    @Test
    fun previousChangeMayComeFromEarlierPeriod() {
        val list = listOf(input(d - 30, 82.0), input(d, 80.0))
        val (last, prev) = Trends.lastTwo("weight", list, p, (d - 6)..d)
        assertEquals(80.0, last!!.reading.weight, 0.0)
        assertEquals(82.0, prev!!.reading.weight, 0.0)
        assertNull(Trends.lastTwo("fat", list, p, (d - 6)..d).first)
    }

    @Test
    fun onlyMeasuredMetricsAndScaleValuesWin() {
        val plain = listOf(input(d, 80.0))
        val keys = Trends.available(plain, p).map { it.key }
        assertTrue("weight" in keys && "bmi" in keys)
        assertTrue("fat" !in keys && "heartRate" !in keys)
        val i = input(d, 80.0, fat = 20.0, fatKg = 15.8)
        assertEquals(15.8, Trends.value("fatKg", i, p)!!, 1e-9)
        // Шкала килограммов жира — та же, что в процентах, пересчитанная на вес.
        val pct = Trends.scale("fat", i, p)!!
        val kg = Trends.scale("fatKg", i, p)!!
        assertEquals(pct.zone(20.0), kg.zone(16.0))
        assertNull(Trends.scale("muscleKg", i, p))
    }
}
