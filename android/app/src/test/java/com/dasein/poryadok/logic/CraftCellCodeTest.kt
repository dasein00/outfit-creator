package com.dasein.poryadok.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CraftCellCodeTest {
    private fun code(code: String, name: String) = CraftPattern.cellCode(CraftPattern.Thread(code, name, 0x336699))

    @Test
    fun catalogShowsDmcNumber() {
        assertEquals("3865", code("3865", "Зимний белый"))
        assertEquals("blanc", code("blanc", "Белый"))
    }

    @Test
    fun ownStoneShowsItsCodeOrNumber() {
        assertEquals("3", code(CraftPattern.MINE + "3", "Чёрный"))
        assertEquals("3", code(CraftPattern.MINE + "3", "Мой цвет 3"))
        assertEquals("A12", code(CraftPattern.MINE + "3", "A12"))
    }

    @Test
    fun longCodesGetSmallerText() {
        assertEquals(7f, CraftPattern.labelSize(10f, 1), 0.01f)
        assertTrue(CraftPattern.labelSize(10f, 5) * 5 * 0.62f <= 10f)
    }
}
