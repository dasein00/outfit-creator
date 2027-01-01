package com.dasein.poryadok.logic

import com.dasein.poryadok.data.FoodProduct
import com.dasein.poryadok.data.IngredientCatalog
import com.dasein.poryadok.ui.recipes.matchProduct
import com.dasein.poryadok.ui.recipes.mentionedExtra
import org.junit.Assert.*
import org.junit.Test

class RecipeCatalogTest {
    @Test fun correctionsAreExactAndIdempotent() {
        val cabbage = FoodProduct(name = "Капуста пекинская")
        val cheese = FoodProduct(name = "Рикотта")
        val products = listOf(cabbage, cheese)
        assertEquals(cabbage, matchProduct("Пикинская капуста", products))
        assertEquals(cheese, matchProduct("риккота   ", products))
        val fixed = IngredientCatalog.correct("Я ещё добавила  мятый картофель.")
        assertEquals("Картофельное пюре", fixed)
        assertEquals(fixed, IngredientCatalog.correct(fixed))
        assertNull(matchProduct(fixed, listOf(FoodProduct(name = "Картофель"))))
    }

    @Test fun preferArtworkForEquivalentTermsOnly() {
        val plain = FoodProduct(name = "масла сливочного")
        val butter = FoodProduct(name = "Масло сливочное")
        val other = FoodProduct(name = "Масло из авокадо")
        assertEquals(butter, matchProduct(plain.name, listOf(plain, butter)))
        assertEquals(other, matchProduct(other.name, listOf(butter, other)))
        assertNull(matchProduct("Масло из авокадо", listOf(butter)))
        assertNull(matchProduct("Сливки 20%", listOf(FoodProduct(name = "Сливки 10%"))))
    }

    @Test fun newPacksAreSearchableButNotAddedFromOneWord() {
        val cards = IngredientCatalog.missingIllustrated(emptyList())
        val rice = cards.single { it.icon!!.endsWith("/rice_krasnodar_uvelka_pack") }
        assertEquals(rice, matchProduct("Рис Краснодарский", cards))
        assertTrue(mentionedExtra("Добавьте рис", emptyList(), listOf(rice)).isEmpty())
    }
}
