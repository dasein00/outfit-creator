package com.dasein.poryadok.logic

import com.dasein.poryadok.data.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class KitchenTest {
    @Test fun bundledIngredientsAreUniqueAndKeepUserEdits() {
        val file = java.io.File("src/main/assets/recipes/ingredients.tsv")
        fun read(existing: List<FoodProduct>) = file.useLines { IngredientCatalog.additions(it, existing) }
        val products = read(emptyList())
        assertEquals(file.readLines().size - 1, products.size)
        assertTrue(products.size >= 1356)
        assertTrue(products.all { p ->
            p.icon == null && p.name.isNotBlank() && p.category in SHOP_CATEGORIES &&
                p.seedKey?.removePrefix("usda:")?.toIntOrNull() != null &&
                listOf(p.kcal, p.protein, p.fat, p.carbs, p.fiber, p.gramsPerUnit).all { it.isFinite() && it >= 0 }
        })
        val cheese = Kitchen.suggestions("бри сыр", products).first()
        assertEquals("Сыр бри", cheese.name)
        assertEquals(334.0, cheese.kcal, 0.01)
        val mine = FoodProduct(name = " МАСЛО СЛИВОЧНОЕ СОЛЕНОЕ ", custom = true)
        val saved = listOf(mine, cheese.copy(name = "Мой бри", icon = "ui:moon"))
        val extra = read(saved)
        assertEquals(products.size - 2, extra.size)
        assertTrue(read(saved + extra).isEmpty())
    }

    private val today = 33L
    private fun line(name: String, n: Double, unit: String) =
        Cooking.ShopLine(Cooking.key(name, unit), name, n, unit, Kitchen.category(name))

    @Test fun purchasesGoToExpectedShelves() {
        assertEquals(0, Kitchen.shelf("Творог 5%"))
        assertEquals(0, Kitchen.shelf("Яйцо куриное"))
        assertEquals(1, Kitchen.shelf("Стейк из лосося"))
        assertEquals(1, Kitchen.shelf("Куриное филе"))
        assertEquals(2, Kitchen.shelf("Яблоки"))
        assertEquals(2, Kitchen.shelf("Морковь"))
        assertEquals(4, Kitchen.shelf("Рис"))
        assertEquals(4, Kitchen.shelf("Гречка"))
        assertEquals(5, Kitchen.shelf("Перец чёрный молотый", "Бакалея"))
        assertEquals(5, Kitchen.shelf("Соль"))
        assertEquals(5, Kitchen.shelf("Хмели-сунели"))
        assertEquals(2, Kitchen.shelf("Перец сладкий"))
        assertEquals(6, Kitchen.shelf("Мука рисовая"))
        assertEquals(6, Kitchen.shelf("Оливковое масло"))
        assertEquals(0, Kitchen.shelf("Сливочное масло"))
        assertEquals(9, Kitchen.shelf("Перец замороженный"))
        assertEquals(5, Kitchen.legacyShelf("Паприка", "Бакалея"))
        assertEquals(3, Kitchen.shelf("Тофу"))
    }

    @Test fun freezerTakesPreparedFoodsAndFrozenPurchases() {
        assertEquals(7, Kitchen.shelf("Фарш куриный", "Мясо"))
        assertEquals(7, Kitchen.shelf("Говяжий фарш"))
        assertEquals(8, Kitchen.shelf("Блины с фаршем"))
        assertEquals(8, Kitchen.shelf("Пельмени домашние"))
        assertEquals(9, Kitchen.shelf("Ягоды", "Заморозка"))
        assertEquals(9, Kitchen.shelf("Заготовки"))
        assertEquals(1, Kitchen.shelf("Филе индейки"))
        assertEquals(7, Kitchen.movedToFreezer("Фарш", "Мясо", 1))
        assertEquals(4, Kitchen.movedToFreezer("Фарш", "Мясо", 4))
    }

    @Test fun dragCanReachSecondRowAndDoesNotReplaceOtherStock() {
        val batch = StockItem(1, "Тофу", 120.0, "г", 3, 42L)
        val rows = listOf(batch, StockItem(2, "Корица", shelf = 5))
        val moved = Kitchen.placement(rows, 1, 3, 8)!!
        assertEquals(batch.copy(position = 8), moved)
        assertEquals(moved, Kitchen.slots(3, listOf(moved))[8])
        assertEquals(batch.copy(position = 1, shelf = 5), Kitchen.placement(rows, 1, 5, 0))
        assertNull(Kitchen.placement(rows, 1, -1, 0))
        assertNull(Kitchen.placement(rows, 1, 8, 5))
        val full = List(5) { StockItem(10L+it, "Ягоды", shelf=9) }
        assertEquals(5, Kitchen.placement(full + batch, 1, 9, 0)?.position)
    }

    @Test fun spicesCanUseBothShelvesFromTheFirstItem() {
        val shelf = Kitchen.shelf("Корица")
        assertEquals(10, Kitchen.capacity(shelf, 0))
        val row = StockItem(1, "Корица", shelf = shelf)
        val moved = Kitchen.placement(listOf(row), row.id, shelf, 9)!!
        assertEquals(moved, Kitchen.slots(shelf, listOf(moved))[9])
        assertEquals(15, Kitchen.capacity(shelf, 11))
    }

    @Test fun fiveSlotsAndExtraShelf() {
        assertEquals(5, Kitchen.capacity(1, 0))
        assertEquals(5, Kitchen.capacity(1, 5))
        assertEquals(10, Kitchen.capacity(1, 6))
        assertEquals(10, Kitchen.capacity(3, 0))
        assertEquals(10, Kitchen.capacity(3, 6))
        assertEquals(15, Kitchen.capacity(3, 11))
    }

    @Test fun ingredientMatchesIgnoreYoAndRankPrefix() {
        val foods = listOf("Свиные рёбрышки", "Рёбрышки говяжьи", "Рёбрышки", "Молоко").map { FoodProduct(name = it) }
        assertEquals(listOf(foods[2], foods[1], foods[0]), Kitchen.suggestions(" РЕБР ", foods))
        assertEquals(listOf(foods[0]), Kitchen.suggestions("ребр свин", foods))
        assertTrue(Kitchen.suggestions("  ", foods).isEmpty())
    }

    @Test fun productIconRoundTripsAndOldBackupsStillLoad() {
        val before = Json.decodeFromString(FoodProduct.serializer(), """{"name":"Гречка"}""")
        assertNull(before.icon)
        val after = before.copy(icon = "dish/protein/13")
        assertEquals(after, Json.decodeFromString(FoodProduct.serializer(), Json.encodeToString(FoodProduct.serializer(), after)))
    }

    @Test fun purchaseCreatesIndependentBatchWithNormalisedUnit() {
        val row = ShoppingItem(name = "Рёбрышки", amount = 1.0, unit = "КГ")
        val batch = Kitchen.batch(row)
        assertEquals(1, batch.shelf)
        assertEquals(0L, batch.id)
        assertEquals(1.0, batch.amount, 0.0)
        assertEquals("кг", batch.unit)
    }

    @Test fun synonymsAndVariantsAreRecognised() {
        assertTrue(Kitchen.matches("Яйца", "Яйцо куриное"))
        assertTrue(Kitchen.matches("Куриная грудка", "Куриное филе"))
        assertTrue(Kitchen.matches("Творог", "Творог 5%"))
        assertTrue(Kitchen.matches("помидоры", "Помидор черри"))
        assertFalse(Kitchen.matches("Курица", "Яйцо куриное"))
        assertFalse(Kitchen.matches("Слива", "Сливки"))
        assertFalse(Kitchen.matches("Творог 2%", "Творог 5%"))
    }

    @Test fun expiryOrderAndDifferentUnitsAreRespectedWhenCooking() {
        val batches = listOf(StockItem(1, "Творог", 0.5, "кг"), StockItem(2, "Творог", 50.0, "г", expires = today),
            StockItem(3, "Творог", 500.0, "г", expires = today - 1))
        val used = Kitchen.allocate(listOf(line("Творог 5%", 230.0, "г")), batches, today)
        assertTrue(used.missing.isEmpty())
        assertEquals(listOf(2L, 1L), used.changes.map { it.id })
        assertEquals(0.0, used.changes[0].amount, 0.0)
        assertEquals(0.32, used.changes[1].amount, 1e-8)
        val missing = Kitchen.shortages(listOf(line("Творог", 1.0, "кг")), batches, today).single()
        assertEquals("г", missing.unit)
        assertEquals(450.0, missing.amount, 0.0)
    }

    @Test fun piecesCanBeComparedToGramsWhenTheRecipeProvidesWeight() {
        val ingredient = Ingr("Томат", 2.0, "шт", 240.0, Macros())
        val stock = listOf(StockItem(1, "Помидоры", 500.0, "г"))
        val used = Kitchen.forRecipe(listOf(ingredient), stock, today, emptyMap())
        assertTrue(used.missing.isEmpty())
        assertEquals(260.0, used.changes.single().amount, 0.001)
        val pieces = listOf(StockItem(2, "Помидор", 2.0, "шт"))
        val missing = Kitchen.forRecipe(listOf(ingredient.copy(amount = 300.0, unit = "г", grams = 300.0)),
            pieces, today, mapOf("Томат" to 120.0)).missing.single()
        assertEquals(60.0, missing.amount, 0.001)
    }

    @Test fun noDoubleUseOfOneBatchForTwoRecipes() {
        val lines = listOf(line("Молоко 1,5%", 150.0, "мл"), line("Молоко 3,2%", 200.0, "мл"))
        val stock = listOf(StockItem(1, "Молоко", 0.25, "л"))
        val missing = Kitchen.shortages(lines, stock, today).single()
        assertEquals(100.0, missing.amount, 0.0)
        assertEquals("Молоко 3,2%", missing.name)
    }

    @Test fun noInferredVolumeFromUnmeasuredItemsOrWeight() {
        val lines = listOf(line("Молоко", 100.0, "мл"))
        val stock = listOf(StockItem(1, "Молоко", 300.0, "г"))
        assertEquals(lines, Kitchen.shortages(lines, stock, today))
        val unmeasured = Kitchen.allocate(lines, listOf(StockItem(name = "Молоко")), today)
        assertTrue(unmeasured.missing.isEmpty())
        assertTrue(unmeasured.changes.isEmpty())
    }

    @Test fun anyAllAndExpiryFilterRealIngredients() {
        val recipes = listOf(Recipe(1,"Омлет"), Recipe(2,"Яичница"), Recipe(3,"Сырники"))
        val rows = mapOf(1L to listOf(RecipeIngredient(recipeId=1, name="Молоко 1,5%", amount=100.0, unit="мл"),
            RecipeIngredient(recipeId=1, name="Яйцо куриное", amount=2.0, unit="шт"),
            RecipeIngredient(recipeId=1, name="Соль", amount=3.0)),
            2L to listOf(RecipeIngredient(recipeId=2, name="Яйцо куриное", amount=3.0, unit="шт")),
            3L to listOf(RecipeIngredient(recipeId=3, name="Творог", amount=200.0)))
        val stock = listOf(StockItem(5, "Яйца", 2.0, "шт."), StockItem(6, "Молоко", 1.0, "л"),
            StockItem(7, "Творог", 300.0, "г", expires=today-1))
        fun suggest(all: Boolean, ids: Set<Long>) = Kitchen.suggest(recipes, rows, stock, ids, all, today)
        assertEquals(1L, suggest(true, setOf(5,6)).single().recipe.id)
        val variants = suggest(false, setOf(5,6))
        assertEquals(listOf(1L,2L), variants.map { it.recipe.id })
        assertTrue(variants[0].missing.isEmpty())
        assertEquals(1.0, variants[1].missing.single().amount, 0.0)
        assertEquals(variants, suggest(true, emptySet()))
        assertTrue(Kitchen.suggest(recipes, rows, emptyList(), emptySet(), true, today).isEmpty())
    }

    @Test fun purchaseLinkSurvivesBackupAndOldRecordsHaveNoLink() {
        val old = Json.decodeFromString(ShoppingItem.serializer(), """{"name":"Творог","bought":true}""")
        assertNull(old.stockId)
        val bought = old.copy(stockId = 32L)
        val data = Json.encodeToString(ShoppingItem.serializer(), bought)
        assertEquals(bought, Json.decodeFromString(ShoppingItem.serializer(), data))
    }

    @Test fun backupsBeforeStockAndCurrentStockRoundTrip() {
        val old = Json.decodeFromString(ExtraBackup.serializer(), "{}")
        assertTrue(old.stock.isEmpty())
        val backup = old.copy(stock = listOf(StockItem(7, "Лосось", 200.0, "г", 1, today)))
        val json = Json.encodeToString(ExtraBackup.serializer(), backup)
        assertEquals(backup, Json.decodeFromString(ExtraBackup.serializer(), json))
    }
}
