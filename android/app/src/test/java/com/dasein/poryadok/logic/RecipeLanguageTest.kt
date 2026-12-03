package com.dasein.poryadok.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeLanguageTest {
    @Test fun foreignRecipes() {
        assertTrue(RecipeLanguage.needsTranslation("Pancakes", listOf("flour", "milk", "eggs"), listOf("Mix and fry.")))
        assertTrue(RecipeLanguage.needsTranslation("Блины", listOf("мука", "молоко"), listOf("Whisk everything together and fry on both sides.")))
        assertTrue(RecipeLanguage.needsTranslation("麻婆豆腐", listOf("豆腐", "辣椒酱"), listOf("切豆腐，炒熟。")))
        assertTrue(RecipeLanguage.needsTranslation("Խորոված", listOf("միս", "սոխ"), listOf("Խորովել կրակի վրա։")))
    }

    @Test fun russianRecipes() {
        assertFalse(RecipeLanguage.needsTranslation("Паста Barilla", listOf("спагетти Barilla", "пармезан"), listOf("Отварите пасту al dente и смешайте с сыром.")))
        assertFalse(RecipeLanguage.needsTranslation("Омлет", listOf("яйца", "молоко"), listOf("Взбейте и обжарьте.")))
        assertFalse(RecipeLanguage.needsTranslation("", emptyList(), emptyList()))
    }
}
