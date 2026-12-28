package com.dasein.poryadok.logic

import java.io.File
import com.dasein.poryadok.data.FoodProduct
import com.dasein.poryadok.data.IngredientCatalog
import com.dasein.poryadok.data.Kitchen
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
        assertEquals("dish/ingredients/crispbread_cereal_mix_dr_korner", IngredientIcons.find("Хлебцы хрустящие Dr. Korner злаковый микс"))
        assertEquals("dish/ingredients/coffee_monarch_caramel_4in1_sachet", IngredientIcons.find("Кофе Монарх карамель 4 в 1"))
        assertNull(IngredientIcons.find("Яблочный сок"))
    }

    @Test fun eachIllustrationHasASearchableCardAndSeedIsRepeatable() {
        val cards = IngredientCatalog.missingIllustrated(emptyList())
        val files = File("src/main/assets/dishes/ingredients").listFiles()!!.filter { it.extension == "webp" }
        assertEquals(files.map { it.readBytes().contentHashCode() }.toSet(),
            cards.map { File("src/main/assets/dishes/ingredients/" + it.icon!!.substringAfterLast('/') + ".webp").readBytes().contentHashCode() }.toSet())
        cards.forEach { assertEquals(it.name, it.icon, IngredientIcons.find(it.name)) }
        assertEquals(2, Kitchen.suggestions("чебупелли", cards).size)
        assertEquals(2, Kitchen.suggestions("Чебупицца", cards).size)
        assertTrue(IngredientCatalog.missingIllustrated(cards.map { it.copy(name = "Переименовано") }).isEmpty())
        val custom = FoodProduct(name = "Чебупели с мясом", icon = "/own.png", kcal = 222.0)
        val powder = FoodProduct(name = "Сахарная пудра")
        assertEquals(powder, Kitchen.suggestions("Haas", listOf(powder)).single())
        val added = IngredientCatalog.missingIllustrated(listOf(custom))
        assertEquals(cards.size - 1, added.size)
        assertTrue(IngredientCatalog.missingIllustrated(added + custom).isEmpty())
    }

    @Test fun ingredientsArePackaged() {
        val folder = File("src/main/assets/dishes/ingredients")
        assertTrue(folder.listFiles()!!.size >= 395)
        File("src/main/assets/recipes/ingredients.tsv").readLines().drop(1).forEach {
            val name = it.split('\t')[1]
            val key = IngredientIcons.find(name) ?: return@forEach
            assertTrue(name, File(folder, key.substringAfterLast('/') + ".webp").isFile)
        }
    }
}
