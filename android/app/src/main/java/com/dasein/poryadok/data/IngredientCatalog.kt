package com.dasein.poryadok.data

import com.dasein.poryadok.logic.Fridge
import com.dasein.poryadok.logic.IngredientIcons

/**
 * Russian names and shopping groups for USDA FoodData Central, SR Legacy (April 2018).
 * https://fdc.nal.usda.gov/download-datasets/ — values per 100 g, keyed by FDC ID.
 */
internal object IngredientCatalog {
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
            FoodProduct(seedKey = key, name = name, category = category, icon = icon)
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
