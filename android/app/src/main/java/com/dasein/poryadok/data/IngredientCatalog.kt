package com.dasein.poryadok.data

import com.dasein.poryadok.logic.Macros
import com.dasein.poryadok.logic.Fridge
import com.dasein.poryadok.logic.IngredientIcons

/**
 * Russian names and shopping groups for USDA FoodData Central, SR Legacy (April 2018).
 * https://fdc.nal.usda.gov/download-datasets/ — values per 100 g, keyed by FDC ID.
 */
internal object IngredientCatalog {
    // Astra 42 / 43, nutrition_import.csv per 100 g. Only seed new cards.
    private val nutrition = mapOf(
        "milk_whole_33_6_svetaevo_pack" to Macros(60.0, 3.0, 3.3, 4.7),
        "milk_25_svetaevo_bottle_pack" to Macros(55.0, 3.0, 2.5, 4.7),
        "cream_10_svetaevo_pack" to Macros(118.0, 2.6, 10.0, 4.5),
        "processed_cheeseburger_cheese_svetaevo_pack" to Macros(280.0, 14.0, 23.0, 4.0),
        "milk_uht_32_svetaevo_pack" to Macros(60.0, 3.0, 3.2, 4.7),
        "milk_uht_15_svetaevo_pack" to Macros(44.0, 3.0, 1.5, 4.7),
        "cream_33_svetaevo_pack" to Macros(320.0, 2.2, 33.0, 3.0),
        "milk_lactose_free_18_svetaevo_pack" to Macros(47.0, 3.0, 1.8, 4.7),
        "sour_cream_10_svetaevo_pack" to Macros(117.0, 2.8, 10.0, 3.9),
        "sour_cream_20_svetaevo_pack" to Macros(202.0, 2.5, 20.0, 3.1),
        "sour_cream_15_svetaevo_pack" to Macros(158.0, 2.6, 15.0, 3.2),
        "tvorog_9_svetaevo_180g_pack" to Macros(150.0, 15.0, 9.0, 3.0),
        "tvorog_5_svetaevo_180g_pack" to Macros(120.0, 15.0, 5.0, 3.0),
        "tvorog_rustic_5_svetaevo_pack" to Macros(115.0, 16.0, 5.0, 1.5),
        "tvorog_soft_5_svetaevo_pack" to Macros(87.0, 8.0, 5.0, 2.5),
        "tvorog_soft_05_svetaevo_pack" to Macros(52.0, 8.0, 0.5, 3.8),
        "tvorog_crumbly_5_svetaevo_pack" to Macros(120.0, 16.0, 5.0, 3.0),
        "tvorog_crumbly_9_svetaevo_pack" to Macros(160.0, 16.0, 9.0, 3.0),
        "kefir_25_svetaevo_pack" to Macros(50.0, 3.0, 2.5, 4.0),
        "ryazhenka_4_svetaevo_pack" to Macros(65.0, 3.0, 4.0, 4.2),
        "snezhok_25_svetaevo_pack" to Macros(80.0, 2.8, 2.5, 11.2),
        "baked_milk_4_svetaevo_pack" to Macros(65.0, 3.0, 4.0, 4.7),
        "condensed_milk_cooked_85_svetaevo_pack" to Macros(320.0, 7.0, 8.5, 54.0),
        "condensed_milk_85_svetaevo_pack" to Macros(330.0, 7.0, 8.5, 56.0),
        "cream_20_svetaevo_pack" to Macros(206.0, 2.5, 20.0, 4.0),
        "butter_825_svetaevo_pack" to Macros(750.0, 0.6, 82.5, 0.8),
        "yogurt_strawberry_2_svetaevo_pack" to Macros(95.0, 3.2, 2.0, 16.1),
        "glazed_curd_bar_20_svetaevo_pack" to Macros(382.3, 7.5, 23.1, 36.1),
        "ice_cream_cone_vanilla_13_svetaevo_pack" to Macros(275.0, 3.9, 14.3, 33.0),
        "ice_cream_wafer_vanilla_14_svetaevo_pack" to Macros(230.0, 3.5, 14.0, 23.0),
        "liquid_egg_whites_grovo_pack" to Macros(52.0, 13.0, 0.0, 1.0),
    )
    private val spaces = Regex("\\s+")
    fun correct(name: String): String = when (Fridge.norm(name).trimEnd('.', ',', '!', ':').replace(spaces, " ")) {
        "пикинская капуста", "капуста пикинская" -> "Капуста пекинская"
        "риккота", "риккотта", "рикота" -> "Рикотта"
        "сыр риккота", "сыр риккотта", "сыр рикота" -> "Рикотта"
        "я еще добавила мятый картофель", "я добавила мятый картофель", "мятый картофель" -> "Картофельное пюре"
        else -> IngredientIcons.displayName(name)
    }

    // Only merge redundant cards. Preserve distinct photos, weights and nutrition.
    suspend fun repair(db: ExtraDao, saved: List<FoodProduct>) {
        // Fill previously empty Astra cards on upgrade without overwriting edited macros.
        for (product in saved) {
            val seed = product.seedKey?.takeIf { it.startsWith("astra:") } ?: continue
            val m = nutrition[seed.removePrefix("astra:")] ?: continue
            if (product.kcal == 0.0 && product.protein == 0.0 && product.fat == 0.0 && product.carbs == 0.0) {
                db.upsertProduct(product.copy(kcal = m.kcal, protein = m.protein, fat = m.fat, carbs = m.carbs))
            }
        }
        val replacements = mutableMapOf<Long, Long>()
        val renamed = mutableMapOf<Long, String>()
        val names = saved.associateBy { Fridge.norm(it.name) }.toMutableMap()
        for (old in saved) {
            val label = correct(old.name)
            if (label == old.name) continue
            val key = Fridge.norm(label)
            val target = names[key]
            val empty = old.icon == null && old.gramsPerUnit == 0.0 && old.kcal == 0.0 &&
                old.protein == 0.0 && old.fat == 0.0 && old.carbs == 0.0 && old.fiber == 0.0
            if (target != null && old.seedKey == null && (empty ||
                    old.copy(id = target.id, name = label, custom = target.custom, seedKey = target.seedKey) == target)) {
                replacements[old.id] = target.id
            } else {
                var unique = label
                var suffix = 1
                while (Fridge.norm(unique) in names) unique = "$label (свой ${suffix++})"
                val fixed = old.copy(name = unique)
                db.upsertProduct(fixed)
                renamed[old.id] = unique
                names[Fridge.norm(unique)] = fixed
            }
        }
        val updates = db.ingredientsNow().mapNotNull { row ->
            val clean = correct(row.name)
            val label = if (clean != row.name) renamed[row.productId] ?: clean else clean
            val id = replacements[row.productId] ?: if (label != row.name) names[Fridge.norm(label)]?.id else row.productId
            if (label == row.name && id == row.productId) null else row.copy(name = label, productId = id)
        }
        if (updates.isNotEmpty()) db.putIngredients(updates)
        saved.filter { it.id in replacements }.forEach { db.deleteProduct(it) }
        db.shoppingNow().forEach {
            val label = correct(it.name)
            if (label != it.name) db.upsertShopping(it.copy(name = label,
                key = com.dasein.poryadok.logic.Cooking.key(label, it.unit)))
        }
        db.stockNow().forEach { if (correct(it.name) != it.name) db.upsertStock(it.copy(name = correct(it.name))) }
    }

    /** Run after the recipe and USDA seeds. Keep edited names, photos and nutritional values. */
    fun missingIllustrated(saved: Collection<FoodProduct>): List<FoodProduct> {
        val represented = saved.mapNotNullTo(hashSetOf()) { IngredientIcons.find(it.name) }
        val seeds = saved.mapNotNullTo(hashSetOf()) { it.seedKey }
        return IngredientIcons.products.mapNotNull { (icon, name) ->
            val key = "astra:" + icon.substringAfterLast('/')
            if (icon in represented || key in seeds) return@mapNotNull null
            val category = if (name.startsWith("Чебуп")) "Заморозка" else Kitchen.category(name)
            val m = nutrition[icon.substringAfterLast('/')]
            FoodProduct(seedKey = key, name = name, category = category, icon = icon,
                kcal = m?.kcal ?: 0.0, protein = m?.protein ?: 0.0, fat = m?.fat ?: 0.0, carbs = m?.carbs ?: 0.0)
        }
    }

    fun additions(lines: Sequence<String>, saved: Collection<FoodProduct>): List<FoodProduct> {
        val keys = saved.mapNotNullTo(HashSet()) { it.seedKey }
        val names = saved.mapTo(HashSet()) { Fridge.norm(it.name) }
        return lines.drop(1).filterNot { it.isBlank() }.mapNotNull { line ->
            // Check the stable key before parsing numbers so edits survive a restart.
            val key = "usda:" + line.substringBefore('\t')
            if (!keys.add(key)) return@mapNotNull null
            val row = line.split('\t')
            if (!names.add(Fridge.norm(row[1]))) return@mapNotNull null
            FoodProduct(
                seedKey = key, name = row[1], category = row[2],
                kcal = row[3].toDouble(), protein = row[4].toDouble(), fat = row[5].toDouble(),
                carbs = row[6].toDouble(), fiber = row[7].ifEmpty { "0" }.toDouble(),
                gramsPerUnit = row[8].toDouble(),
            )
        }.toList()
    }
}
