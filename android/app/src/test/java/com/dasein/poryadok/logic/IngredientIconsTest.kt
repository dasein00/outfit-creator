package com.dasein.poryadok.logic

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class IngredientIconsTest {
    @Test fun lookupUsesTheWholeName() {
        assertEquals("dish/ingredients/chicken_thighs", IngredientIcons.find("Куриные бедра без кожи"))
        assertEquals("dish/ingredients/chocolate_hazelnut_spread", IngredientIcons.find(" Nutella "))
        assertEquals("dish/ingredients/cottage_cheese", IngredientIcons.find("Творог 5%"))
        assertEquals("dish/ingredients/table_vinegar_9", IngredientIcons.find("Уксус 9%"))
        assertEquals("dish/ingredients/doctor_sausage_green_label", IngredientIcons.find("Колбаса Докторская"))
        assertEquals("dish/ingredients/wholegrain_lavash_pack", IngredientIcons.find("Лаваш цельнозерновой"))
        assertEquals("dish/ingredients/mixed_pork_beef_mince", IngredientIcons.find("Фарш свино-говяжий"))
        assertEquals("dish/ingredients/mixed_fresh_herbs", IngredientIcons.find("Зелень"))
        assertEquals("dish/ingredients/powdered_sugar_haas_pack", IngredientIcons.find("Сахарная пудра"))
        assertNull(IngredientIcons.find("Яблочный сок"))
    }

    @Test fun ingredientsArePackaged() {
        val folder = File("src/main/assets/dishes/ingredients")
        assertTrue(folder.listFiles()!!.size >= 343)
        File("src/main/assets/recipes/ingredients.tsv").readLines().drop(1).forEach {
            val name = it.split('\t')[1]
            val key = IngredientIcons.find(name) ?: return@forEach
            assertTrue(name, File(folder, key.substringAfterLast('/') + ".webp").isFile)
        }
    }
}
