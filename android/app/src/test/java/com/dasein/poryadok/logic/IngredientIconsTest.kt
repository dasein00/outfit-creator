package com.dasein.poryadok.logic

import java.io.File
import com.dasein.poryadok.data.FoodProduct
import com.dasein.poryadok.data.IngredientCatalog
import com.dasein.poryadok.data.Kitchen
import org.junit.Assert.*
import org.junit.Test

class IngredientIconsTest {
    @Test fun shorterLabelsKeepArtworkAndPercentages() {
        val examples = mapOf(
            "Сыр Landkaas Гауда 45% 300 г" to "Сыр Гауда 45%",
            "Сливки Магнит стерилизованные 20% 500 мл" to "Сливки стерилизованные 20%",
            "Клубника Green Ribbon быстрозамороженная 300 г" to "Клубника быстрозамороженная",
            "Макароны Barilla Улитки Пипе Ригате 450 г" to "Макароны улитки",
        )
        for ((old, short) in examples) {
            assertEquals(short, IngredientCatalog.correct(old))
            assertNotNull(IngredientIcons.find(short))
            assertEquals(IngredientIcons.find(old), IngredientIcons.find(short))
        }
        for (name in IngredientIcons.products.values) assertEquals(name, IngredientCatalog.correct(name))
        assertEquals("Творог 5%", IngredientCatalog.correct("Творог 5% 200 г"))
    }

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

    @Test fun atlas36AddsProductsAndReusesPreviousArtwork() {
        val cards = IngredientCatalog.missingIllustrated(emptyList())
        val atlas = listOf(
            "Масло сливочное Магнит Крестьянское 72,5% 180 г" to "butter_72_5_my_price_green_pack",
            "Зелёный лук М Свежесть 50 г" to "green_onion_photo_variant",
            "Петрушка М Свежесть 50 г" to "fresh_parsley",
            "Укроп М Свежесть 50 г" to "fresh_dill",
            "Кинза М Свежесть 50 г" to "fresh_cilantro",
            "Мюсли ОГО! запечённые с малиной и черникой" to "muesli_raspberry_blueberry_ogo_pack",
            "Шоколадный маффин" to "chocolate_muffin",
            "Продукт рассольный Сиртаки Original 55% 200 г" to "sirtaki_original_55_pack",
            "Макароны Barilla спирали Джирандоле 450 г" to "girandole_barilla_pack",
            "Макароны Barilla Улитки Пипе Ригате 450 г" to "pipe_rigate_barilla_pack",
            "Виноград Шайн Мускат без косточки" to "shine_muscat_grapes",
        )
        atlas.forEach { (name, slug) ->
            val icon = "dish/ingredients/$slug"
            assertEquals(icon, IngredientIcons.find(name))
            assertEquals(icon, Kitchen.pickerProducts(name, cards).first().icon)
            assertEquals(1, cards.count { it.icon == icon })
        }
        assertEquals(setOf("green_onion_photo_variant", "fresh_parsley", "fresh_dill", "fresh_cilantro"),
            Kitchen.pickerProducts("М Свежесть 50 г", cards).map { it.icon!!.substringAfterLast('/') }.toSet())
        assertEquals("Крупы", Kitchen.category("Мюсли ОГО! запечённые с малиной и черникой"))
    }

    @Test fun atlas35AndEarlierIllustrationsComeFirst() {
        val cards = IngredientCatalog.missingIllustrated(emptyList())
        val names = listOf(
            "Форель Premiere Of Taste стейк свежемороженый 500 г" to "trout_steak_frozen_premiere_of_taste_pack",
            "Колбаса Черкизово полукопчёная Варшавская традиционная 350 г" to "warsaw_smoked_sausage_cherkizovo_pack",
            "Сельдь Северная Гавань филе-кусочки в масле 150 г" to "herring_in_oil_pack",
            "Сыр Landkaas Гауда 45% 300 г" to "gouda_landkaas_green_pack",
            "Сыр Landkaas Голландский 45% 300 г" to "dutch_cheese_landkaas_orange_pack",
            "Сыр Landkaas Тильзитер 45% 300 г" to "tilsiter_landkaas_burgundy_pack",
            "Колбаски сырокопчёные Дымов Пиколини Бекон 50 г" to "picolini_bacon_smoked_sausage_pack",
            "Колбаса Останкино Пресижн сырокопчёная 250 г" to "presizhn_ostankino_dry_smoked_sausage_pack",
            "Чечевица Premiere Of Taste красная колотая 450 г" to "red_split_lentils_premiere_of_taste_pack",
            "Соус Heinz чесночный 200 г" to "garlic_sauce_heinz_pouch",
        )
        for ((label, slug) in names) {
            val icon = "dish/ingredients/$slug"
            assertEquals(icon, IngredientIcons.find(label))
            assertEquals(1, cards.count { it.icon == icon })
        }
        assertEquals("dish/ingredients/garlic_sauce_heinz_pouch",
            Kitchen.suggestions("Хайнц чесночный", cards).first().icon)
        assertEquals(setOf("canned_tuna_severnaya_gavan_pack", "herring_in_oil_pack",
            "lightly_salted_trout_severnaya_gavan_pack", "roe_salmon_sauce_severnaya_gavan_pack"),
            Kitchen.suggestions("Северная Гавань", cards).map { it.icon!!.substringAfterLast('/') }.toSet())
        assertEquals("dish/ingredients/herring_in_oil_pack",
            Kitchen.suggestions("Северная Гавань сельдь", cards).single().icon)
        assertEquals(3, Kitchen.suggestions("Ландкаас", cards).size)
        val custom = FoodProduct(name = "Сыр домашний тестовый", custom = true)
        val older = FoodProduct(name = "Сыр Бри")
        val gouda = cards.single { it.icon == "dish/ingredients/gouda_landkaas_green_pack" }
        val renamed = gouda.copy(name = "Сыр с новым названием", icon = "/own.webp")
        assertEquals(renamed, Kitchen.suggestions("сыр", listOf(custom, renamed)).first())
        assertEquals(renamed, Kitchen.suggestions("Гауда Landkaas", listOf(renamed)).single())
        val mixed = listOf(custom, older, gouda)
        for (query in listOf("", "сыр")) {
            assertEquals(listOf(older, gouda, custom), Kitchen.pickerProducts(query, mixed))
        }
        assertEquals(listOf(older, gouda, custom), Kitchen.suggestions("сыр", mixed))
        assertEquals(listOf(gouda), Kitchen.suggestions("зелёная упаковка", mixed))
        assertEquals(listOf(older, gouda, custom), IngredientIcons.preferred(mixed, "сыр") { it.name })
    }

    @Test fun ingredientsArePackaged() {
        val folder = File("src/main/assets/dishes/ingredients")
        assertTrue(folder.listFiles()!!.size >= 403)
        File("src/main/assets/recipes/ingredients.tsv").readLines().drop(1).forEach {
            val name = it.split('\t')[1]
            val key = IngredientIcons.find(name) ?: return@forEach
            assertTrue(name, File(folder, key.substringAfterLast('/') + ".webp").isFile)
        }
    }
}
