package com.dasein.poryadok.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodRangeTest {
    @Test
    fun lastDaysEndToday() {
        assertEquals(listOf(8L, 9L, 10L), PeriodRange.days(3, 0, 0, 10))
    }

    @Test
    fun customRangeIsOrderedAndNotInFuture() {
        assertEquals(listOf(5L, 6L, 7L), PeriodRange.days(0, 7, 5, 10))
        assertEquals(listOf(9L, 10L), PeriodRange.days(0, 9, 50, 10))
    }

    @Test
    fun customRangeIsLimited() {
        assertEquals(PeriodRange.MAX, PeriodRange.days(0, 0, 1000, 1000).size)
    }
}
