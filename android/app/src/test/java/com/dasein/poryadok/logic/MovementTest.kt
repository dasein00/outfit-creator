package com.dasein.poryadok.logic

import com.dasein.poryadok.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementTest {
    private val date = Dates.today()

    @Test fun paceChangesEnergyForSameStepCount() {
        fun energy(cadence: Int): Int {
            val s = Settings(
                sensorHours = StepHours.add("", date, 9, 1800),
                sensorCadence = Movement.sensorInterval("", date, 9, 1800, cadence),
            )
            return Movement.day(s, date, 1800, 76.0, 172.0).kcal
        }
        assertTrue(energy(180) > energy(135))
        assertTrue(energy(135) > energy(100))
        assertNull(Movement.cadence(150, 900_000L))
        assertEquals(180, Movement.cadence(60, 20_000L))
        assertEquals(160, Movement.cadence(2400, 900_000L))
    }

    @Test fun repeatedSyncAndShiftedSourcesCountEachStepOnce() {
        val minutes = IntArray(1440)
        minutes[480] = 100
        val first = Movement.saveMinutes("", date, minutes)
        val s = Settings(
            hcMinutes = Movement.saveMinutes(first, date, minutes),
            sensorHours = StepHours.add("", date, 9, 160),
            sensorCadence = Movement.sensorInterval("", date, 9, 160, 120),
        )
        val day = Movement.day(s, date, 160, 70.0, 175.0)
        assertEquals(160, day.steps.sum())
        assertEquals(100, day.steps[8])
        assertEquals(60, day.steps[9])
        val hourly = Movement.hourly(750, 0.5, day)
        assertEquals(750 + day.kcal, hourly.sum().toInt())
        assertTrue(hourly.drop(12).all { it == 0f })
    }

    @Test fun manualStepsStayOutOfHourlyChart() {
        val day = Movement.day(Settings(), date, 7000, 70.0, null)
        assertEquals(184, day.kcal)
        assertEquals(0, day.steps.sum())
        assertEquals(0, Movement.hourly(0, 0.0, day).sum().toInt())
        assertEquals(364, Movement.hourly(364, 0.22, day).sum().toInt())
    }
}
