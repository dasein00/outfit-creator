package com.dasein.poryadok.data

import com.dasein.poryadok.logic.Fridge

/**
 * Russian names and shopping groups for USDA FoodData Central, SR Legacy (April 2018).
 * https://fdc.nal.usda.gov/download-datasets/ — values per 100 g, keyed by FDC ID.
 */
internal object IngredientCatalog {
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
