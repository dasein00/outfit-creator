package com.dasein.poryadok.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ManualDateTest {
    @Test fun typedDates() {
        val day = LocalDate.of(1990, 3, 5).toEpochDay()
        for (s in listOf("05.03.1990", "5.3.1990", "5/3/1990", "5-3-1990", "5,3,1990", "05031990", " 5 3 1990 ")) assertEquals(s, day as Any, ManualDate.parse(s))
        assertEquals("05.03.1990", ManualDate.format(day))
    }

    @Test fun wrongDates() {
        for (s in listOf("", "31.02.2026", "29.02.2027", "5.3.90", "0503", "05.13.2026", "01.01.1800", "завтра")) assertNull(s, ManualDate.parse(s))
    }
}
