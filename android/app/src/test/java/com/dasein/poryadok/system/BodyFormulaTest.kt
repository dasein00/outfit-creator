package com.dasein.poryadok.system

import org.junit.Assert.assertEquals
import org.junit.Test

class BodyFormulaTest {
    @Test fun matchesScaleDisplay() {
        // экран весов: 78,6 кг → жир 24,8 %, мышцы 71,6 %, вода 53,4 %
        val r = BodyFormula.wla07(78.58, 172, 536.0, 30, true)
        assertEquals(24.8, r.fat, 0.001)
        assertEquals(71.6, r.muscle, 0.001)
        assertEquals(53.4, r.water, 0.001)
    }

    @Test fun matchesFitdays() {
        // Fitdays: 77,6 кг → жир 24,4 %, вода 53,6 %, кость 2,8 кг
        val r = BodyFormula.wla07(77.6, 172, 540.0, 30, true)
        assertEquals(24.4, r.fat, 0.001)
        assertEquals(53.6, r.water, 0.001)
        assertEquals(2.8, r.bone, 0.001)
    }
}
