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

    private fun mine(n: Int, name: String, dmc: String) = CraftPattern.Thread(CraftPattern.MINE + n, name, 0x336699, dmc)

    @Test
    fun ownStoneShowsNearestDmc() {
        assertEquals("310", CraftPattern.cellCode(mine(3, "Чёрный", "310")))
        assertEquals("DMC 310 · Мой №3", mine(3, "Чёрный", "310").label)
        assertEquals("A12", CraftPattern.cellCode(mine(4, "A12", "310")))
        assertEquals("Код A12 · Мой №4", mine(4, "A12", "310").label)
        assertEquals("3", CraftPattern.cellCode(mine(3, "Чёрный", "")))
    }

    @Test
    fun sameNumberIsNotRepeated() {
        val colors = listOf(mine(1, "Чёрный", "310"), mine(2, "Уголь", "310"), CraftPattern.Thread("321", "Красный", 0xC72B3B))
        assertEquals(listOf("310", "310·2", "321"), CraftPattern.cellCodes(colors))
    }

    @Test
    fun longCodesGetSmallerText() {
        assertEquals(7f, CraftPattern.labelSize(10f, 1), 0.01f)
        assertTrue(CraftPattern.labelSize(10f, 5) * 5 * 0.62f <= 10f)
    }
}
