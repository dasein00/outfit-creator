package com.dasein.poryadok.logic

import com.dasein.poryadok.data.IngredientCatalog
import org.junit.Assert.*
import org.junit.Test

class Astra416Test {
    @Test fun nutritionFromBothArchives() {
        val added = IngredientCatalog.missingIllustrated(emptyList()).filter {
            it.icon.orEmpty().endsWith("_svetaevo_pack") || it.icon.orEmpty().endsWith("_grovo_pack") ||
                it.icon.orEmpty().contains("_svetaevo_")
        }
        assertEquals(31, added.size)
        assertTrue(added.all { it.kcal > 0 && it.protein > 0 && it.carbs > 0 })
        val cream = added.single { it.name == "Сливки ультрапастеризованные 33%" }
        assertEquals(listOf(320.0,2.2,33.0,3.0), listOf(cream.kcal,cream.protein,cream.fat,cream.carbs))
        assertEquals(52.0, added.single { it.name.startsWith("Белок яичный") }.kcal, 0.0)
    }

    @Test fun cleanAnswersWithoutChangingCodeOrArithmetic() {
        assertEquals("План\n• Шаг 1\n2*3 и #спорт", AiProse.clean("## **План**\n* *Шаг 1*\n2*3 и #спорт"))
        val code = "`**a**`\n```py\n# comment\na ** b\n```"
        assertEquals(code, AiProse.clean(code))
    }
}
