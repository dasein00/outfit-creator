package com.dasein.poryadok.logic

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class IngredientIconsTest {
    @Test fun lookupUsesTheWholeName() {
        assertEquals("dish/ingredients/chicken_thighs", IngredientIcons.find("Куриные бедра без кожи"))
        assertEquals("dish/ingredients/chocolate_hazelnut_spread", IngredientIcons.find(" Nutella "))
        assertEquals("dish/ingredients/cottage_cheese", IngredientIcons.find("Творог 5%"))
        assertNull(IngredientIcons.find("Яблочный сок"))
    }

    @Test fun ingredientsArePackaged() {
        val folder = File("src/main/assets/dishes/ingredients")
        assertTrue(folder.listFiles()!!.size >= 267)
        File("src/main/assets/recipes/ingredients.tsv").readLines().drop(1).forEach {
            val name = it.split('\t')[1]
            val key = IngredientIcons.find(name) ?: return@forEach
            assertTrue(name, File(folder, key.substringAfterLast('/') + ".webp").isFile)
        }
    }
}
