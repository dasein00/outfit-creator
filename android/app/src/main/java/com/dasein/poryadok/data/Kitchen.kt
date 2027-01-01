package com.dasein.poryadok.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.withTransaction
import com.dasein.poryadok.Graph
import com.dasein.poryadok.logic.Cooking
import com.dasein.poryadok.logic.Fridge
import com.dasein.poryadok.logic.Ingr
import com.dasein.poryadok.logic.IngredientIcons
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "kitchen_stock")
data class StockItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amount: Double = 0.0,
    val unit: String = "",
    val shelf: Int = 0,
    val expires: Long? = null,
    val position: Int? = null,
) {
    fun expired(today: Long) = expires != null && expires < today
}

object Kitchen {
    const val CABINET = 4
    const val SPICES = 5
    const val FREEZER = 7
    const val SLOTS = 5
    val shelves = listOf("Молочное и яйца", "Мясо и рыба", "Овощи и фрукты", "Прочее",
        "Крупы и макароны", "Специи и приправы", "Бакалея",
        "Фарш и мясо", "Блины и полуфабрикаты", "Другие заготовки")

    fun capacity(index: Int, count: Int) = maxOf(if (index == 3 || index == SPICES) 2 else 1, (count + SLOTS - 1) / SLOTS) * SLOTS

    /** A manually placed batch keeps its slot even when other batches are consumed. */
    fun slots(index: Int, rows: List<StockItem>): List<StockItem?> {
        val count = capacity(index, rows.size)
        val slots = MutableList<StockItem?>(count) { null }
        val loose = mutableListOf<StockItem>()
        for (row in rows.sortedBy { it.id }) {
            val p = row.position
            if (p != null && p in slots.indices && slots[p] == null) slots[p] = row
            else loose += row
        }
        val rest = loose.iterator()
        for (i in slots.indices) if (slots[i] == null && rest.hasNext()) slots[i] = rest.next()
        return slots
    }

    fun placement(stock: List<StockItem>, id: Long, shelf: Int, position: Int): StockItem? {
        val item = stock.firstOrNull { it.id == id } ?: return null
        if (shelf !in shelves.indices) return null
        val target = slots(shelf, stock.filter { it.shelf == shelf })
        if (position !in target.indices || target[position]?.id == id) return null
        val slot = if (target[position] == null) position else target.indices
            .filter { target[it] == null }
            .minByOrNull { kotlin.math.abs(it / SLOTS - position / SLOTS) * SLOTS + kotlin.math.abs(it % SLOTS - position % SLOTS) }
            ?: if (item.shelf != shelf) target.size else return null
        return item.copy(shelf = shelf, position = slot)
    }

    suspend fun move(id: Long, shelf: Int, position: Int) = Graph.extraDb.withTransaction {
        val db = Graph.extra
        placement(db.stockNow(), id, shelf, position)?.let { db.upsertStock(it) }
        Unit
    }

    private val frozenMeat = Regex("""(?:^|[^а-я])фарш(?:$|[ауы]|[^а-я])""")
    private val prepared = Regex("""(?:^|[^а-я])(блин(?:ы|чики|чик|ца|а|ов)?|пельмен[ьи]|вареник[и]?|манты|сырники|котлет[аы]|тефтел[ьи]|фрикадельк[аи]|голубц[ыа])(?:$|[^а-я])""")

    private val spices = Regex("""специ[ияй]|приправ|паприк|лавров|ванилин|куркум|кориандр|хмели|молот[аыо]я? (перец|специ)|перец молот|кориц|мускатн|орегано|карри|душист|сушен[а-я]* (чеснок|укроп|базилик|петрушка)|зира|кумин|шафран|розмарин|перец (черн|горош)|черный перец|^соль( |$)""")
    private val grains = Regex("""^(рис( |$)|мюсли|греч|овсян|пшен[ои]|круп|булгур|киноа|перлов|кускус|макарон|спагетти|вермишел|лапша|чечевиц|манка|ячнев|хлопья)""")
    private val dry = Regex("""консерв|мука|крахмал|сухар|хлеб|лаваш|печенье|сахар|разрыхл|уксус|орех|миндал|семена|семечки|шоколад|какао|дрожжи|^сода|^мед( |$)|^(чай|кофе)( |$)|масло (растител|оливк)|(растител|оливк|подсолнечн|кунжутн)[а-я]* масло""")
    private val categories = listOf(
        "Молочные продукты" to Regex("молок|творог|йогурт|сыр|сметан|кефир|яйц|сливк|ряжен|моцарел|рикотт|сливочное|сиртаки|сулугуни|маскарпоне|пармезан|брынза|яичн"),
        "Рыба" to Regex("рыб|минтай|треск|лосос|хек|форел|семг|кревет|тунец|тунц|скумбр|кальмар|селед"),
        "Мясо" to Regex("ребрыш|ребра|ребер|корейк|вырезк|кури|курят|фарш|мяс|говяж|говяд|свин|индей|баран|теля|бекон|колбас|сосиск|грудк|стейк|окорок|филе"),
        "Фрукты" to Regex("яблок|груш|банан|лимон|ягод|смородин|черник|малин|ежевик|голубик|клубник|манго|апельсин|киви|виноград|персик|мандарин|слива|вишн|арбуз"),
        "Овощи" to Regex("помидор|томат|горошек|морков|огур|карто|лук|зелень|укроп|петруш|салат|брокколи|капуст|кабач|перец|свекл|авокад|гриб|шампин|чеснок|шпинат|баклаж"),
    )

    fun category(name: String): String {
        val n = Fridge.norm(name)
        if (n.contains("заморож")) return "Заморозка"
        if (spices.containsMatchIn(n)) return "Специи и приправы"
        if (dry.containsMatchIn(n)) return "Бакалея"
        if (grains.containsMatchIn(n)) return "Крупы"
        return categories.firstOrNull { it.second.containsMatchIn(n) }?.first ?: "Другое"
    }

    fun shelf(name: String, category: String = ""): Int {
        val n = Fridge.norm(name)
        if (prepared.containsMatchIn(n)) return FREEZER + 1
        if (frozenMeat.containsMatchIn(n)) return FREEZER
        val inferred = Kitchen.category(name)
        if (category == "Заморозка" || inferred == "Заморозка" || "заготовк" in n || "полуфабрикат" in n)
            return if (categories.first { it.first == "Мясо" }.second.containsMatchIn(n) && "заготовк" !in n) FREEZER else FREEZER + 2
        return when (category.takeUnless { it.isBlank() || it == "Другое" } ?: inferred) {
            "Молочные продукты" -> 0
            "Мясо", "Рыба" -> 1
            "Овощи", "Фрукты" -> 2
            "Крупы" -> 4
            "Специи и приправы" -> SPICES
            "Бакалея" -> when (inferred) {
                "Специи и приправы" -> SPICES
                "Крупы" -> 4
                else -> 6
            }
            else -> 3
        }
    }

    fun movedToFreezer(name: String, category: String, previous: Int): Int {
        val destination = shelf(name, category)
        return if (previous in 0..3 && destination >= FREEZER) destination else previous
    }

    fun legacyShelf(name: String, category: String): Int =
        shelf(name, category).takeIf { it >= CABINET } ?: 3

    internal fun FoodProduct.atlasIcon() =
        seedKey?.takeIf { it.startsWith("astra:") }?.let { "dish/ingredients/" + it.substringAfter(':') }
            ?: icon?.takeIf { it in IngredientIcons.products } ?: IngredientIcons.find(name)

    fun pickerProducts(query: String, products: List<FoodProduct>): List<FoodProduct> {
        if (query.isNotBlank()) return suggestions(query, products, includeCategory = true)
        val (illustrated, rest) = products.partition { it.atlasIcon() != null }
        return illustrated.sortedByDescending { it.custom } + rest.sortedByDescending { it.custom }
    }

    fun suggestions(query: String, products: List<FoodProduct>, includeCategory: Boolean = false): List<FoodProduct> {
        val key = Fridge.norm(query).replace("чебупелл", "чебупел")
        if (key.isEmpty()) return emptyList()
        val words = key.split(' ').filter(String::isNotEmpty)
        val matchingIcons = IngredientIcons.matching(key)
        return products.mapNotNull { product ->
            val n = Fridge.norm(product.name).replace("чебупелл", "чебупел")
            val icon = product.atlasIcon()
            val rank = when {
                n == key -> 0
                n.startsWith(key) -> 1
                words.all { it in n } -> 2
                icon != null && icon in matchingIcons -> 3
                includeCategory && key in Fridge.norm(product.category) -> 4
                else -> return@mapNotNull null
            }
            (if (icon == null) rank + 5 else rank) to product
        }.sortedWith(compareBy({ it.first }, { it.second.name.length }, { it.second.name })).map { it.second }
    }

    // Keep references and snapshots consistent while retaining the original seed key.
    suspend fun saveProduct(product: FoodProduct): FoodProduct? = Graph.extraDb.withTransaction {
        val db = Graph.extra
        val products = db.productsNow()
        val old = products.firstOrNull { it.id == product.id }
        val name = IngredientCatalog.correct(product.name.trim())
        if (name.isBlank() || products.any { it.id != product.id && Fridge.norm(it.name) == Fridge.norm(name) })
            return@withTransaction null
        val saved = product.copy(name = name)
        val id = db.upsertProduct(saved)
        if (old == null) return@withTransaction saved.copy(id = id)
        if (old.copy(icon = saved.icon) == saved) return@withTransaction saved
        fun same(n: String) = Fridge.norm(n) == Fridge.norm(old.name)
        val updates = db.ingredientsNow().filter { it.productId == old.id && same(it.name) }.map {
            it.copy(name = name, shopCategory = saved.category,
                kcal100 = if (old.kcal != saved.kcal) saved.kcal else it.kcal100,
                protein100 = if (old.protein != saved.protein) saved.protein else it.protein100,
                fat100 = if (old.fat != saved.fat) saved.fat else it.fat100,
                carbs100 = if (old.carbs != saved.carbs) saved.carbs else it.carbs100,
                fiber100 = if (old.fiber != saved.fiber) saved.fiber else it.fiber100)
        }
        if (updates.isNotEmpty()) db.putIngredients(updates)
        if (old.name != name || old.category != saved.category) {
            db.shoppingNow().filter { same(it.name) }.forEach {
                db.upsertShopping(it.copy(name = name, key = Cooking.key(name, it.unit),
                    category = if (old.category != saved.category) saved.category else it.category))
            }
            db.stockNow().filter { same(it.name) }.forEach {
                db.upsertStock(it.copy(name = name, shelf = if (it.position == null && it.shelf == shelf(old.name, old.category))
                    shelf(name, saved.category) else it.shelf))
            }
        }
        saved
    }

    fun unit(raw: String): String = when (raw.trim().lowercase().removeSuffix(".")) {
        "г", "гр", "грамм", "граммов" -> "г"
        "шт", "штука", "штук", "штуки" -> "шт"
        "кг", "килограмм" -> "кг"
        "мл", "миллилитров" -> "мл"
        "л", "литр", "литра", "литров" -> "л"
        else -> raw.trim()
    }

    private fun factor(unit: String) = if (unit == "л" || unit == "кг") 1000.0 else 1.0

    // Покупки разделены по партиям, чтобы отмена не затрагивала прежние запасы.
    fun batch(item: ShoppingItem) = StockItem(name = item.name, amount = item.amount,
        unit = unit(item.unit), shelf = shelf(item.name, item.category))

    suspend fun markBought(id: Long, bought: Boolean) = Graph.extraDb.withTransaction {
        val db = Graph.extra
        val row = db.shoppingById(id) ?: return@withTransaction
        if (row.bought == bought) return@withTransaction
        val stockId = if (bought) db.upsertStock(batch(row)) else {
            row.stockId?.let { db.removeBatch(it) }
            null
        }
        db.upsertShopping(row.copy(bought = bought, stockId = stockId))
        Unit
    }

    suspend fun saveItem(item: ShoppingItem) = Graph.extraDb.withTransaction {
        val db = Graph.extra
        if (item.id == 0L) db.upsertShopping(item)
        else {
            val current = db.shoppingById(item.id) ?: return@withTransaction
            current.stockId?.let { db.stockById(it) }?.let { stock ->
                val updated = batch(item)
                val sameMeasure = stock.unit == unit(current.unit) && updated.unit == stock.unit
                val remaining = if (sameMeasure && current.amount > 0 && item.amount > 0)
                    (stock.amount + item.amount - current.amount).coerceAtLeast(0.0) else item.amount
                if (remaining <= 0.0 && item.amount > 0) db.deleteStock(stock)
                else db.upsertStock(updated.copy(id = stock.id, amount = remaining, expires = stock.expires,
                    shelf = if (stock.position != null || current.category == item.category && current.name == item.name) stock.shelf else updated.shelf,
                    position = stock.position))
            }
            db.upsertShopping(item.copy(bought = current.bought, stockId = current.stockId))
        }
        Unit
    }

    data class Allocation(val missing: List<Cooking.ShopLine>, val changes: List<StockItem>)

    // Для штук берём массу из конкретного рецепта или из карточки продукта.
    private fun weights(ingredients: List<Ingr>, products: Map<String, Double>) = buildMap {
        for (i in ingredients) {
            val grams = if (i.unit == "шт" && i.amount > 0 && i.grams > 0) i.grams / i.amount
                else products[i.name] ?: continue
            if (grams.isFinite() && grams > 0) put(i.name, grams)
        }
    }

    fun forRecipe(ingredients: List<Ingr>, stock: List<StockItem>, today: Long, products: Map<String, Double>) =
        allocate(Cooking.mergeShopping(ingredients, roundUp = false), stock, today, weights(ingredients, products))

    // Сначала берём партии с ближайшим сроком. Неизвестное количество не списываем.
    fun allocate(
        lines: List<Cooking.ShopLine>, stock: List<StockItem>, today: Long,
        gramsPerPiece: Map<String, Double> = emptyMap(),
    ): Allocation {
        val available = stock.filterNot { it.expired(today) }.sortedBy { it.expires ?: Long.MAX_VALUE }
        val left = available.map { it.amount * factor(unit(it.unit)) }.toMutableList()
        val missing = lines.mapNotNull { line ->
            val measure = unit(line.unit)
            var need = line.amount * factor(measure)
            var unmeasured = false
            for ((i, item) in available.withIndex()) {
                if (!matches(item.name, line.name)) continue
                val u = unit(item.unit)
                if (item.amount == 0.0 || u.isBlank()) {
                    unmeasured = true
                    continue
                }
                val grams = gramsPerPiece[line.name]
                val ratio = when {
                    Cooking.key("", u) == Cooking.key("", measure) -> 1.0
                    grams == null -> continue
                    u == "шт" && measure in listOf("г", "кг") -> grams
                    measure == "шт" && u in listOf("г", "кг") -> 1.0 / grams
                    else -> continue
                }
                val used = minOf(left[i] * ratio, need)
                need -= used
                left[i] = (left[i] - used / ratio).coerceAtLeast(0.0)
                if (need <= 1e-6) return@mapNotNull null
            }
            if (unmeasured) return@mapNotNull null
            val outUnit = when {
                need >= 1000 -> measure
                measure == "кг" -> "г"
                measure == "л" -> "мл"
                else -> measure
            }
            line.copy(amount = Cooking.buyable(need / factor(outUnit), outUnit), unit = outUnit)
        }
        val changes = available.mapIndexedNotNull { i, item ->
            val remaining = left[i] / factor(unit(item.unit))
            if (remaining < item.amount - 1e-9) item.copy(amount = remaining) else null
        }
        return Allocation(missing, changes)
    }

    fun shortages(lines: List<Cooking.ShopLine>, stock: List<StockItem>, today: Long) =
        allocate(lines, stock, today).missing

    internal suspend fun consume(ingredients: List<Ingr>, today: Long) {
        val dao = Graph.extra
        val changes = forRecipe(ingredients, dao.stockNow(), today, dao.productsNow().associate { it.name to it.gramsPerUnit }).changes
        changes.forEach { if (it.amount <= 1e-9) dao.deleteStock(it) else dao.upsertStock(it) }
    }

    private val aliases = mapOf(
        "курица" to "куриное филе", "куриная грудка" to "куриное филе", "куриные грудки" to "куриное филе",
        "яйца" to "яйцо", "томаты" to "помидор", "томат" to "помидор", "помидоры" to "помидор",
        "картошка" to "картофель", "картофелины" to "картофель", "овсянка" to "овсяные хлопья",
        "огурцы" to "огурец", "яблоки" to "яблоко", "бананы" to "банан", "морковка" to "морковь",
        "индейка" to "филе индейки", "греческий йогурт" to "йогурт греческий",
    )
    private fun canonical(name: String) = Fridge.norm(name).let {
        aliases[it] ?: if (it.startsWith("помидоры ")) "помидор " + it.substringAfter(' ') else it
    }
    fun matches(a: String, b: String): Boolean {
        val x = canonical(a)
        val y = canonical(b)
        return x == y || x.startsWith("$y ") || y.startsWith("$x ")
    }

    data class Suggestion(val recipe: Recipe, val used: Int, val missing: List<Cooking.ShopLine>)

    fun suggest(
        recipes: List<Recipe>, ingredients: Map<Long, List<RecipeIngredient>>, stock: List<StockItem>,
        selected: Set<Long>, requireAll: Boolean, today: Long, products: Map<String, Double> = emptyMap(),
    ): List<Suggestion> {
        val fresh = stock.filterNot { it.expired(today) }
        val picks = fresh.filter { it.id in selected }
        val names = picks.ifEmpty { fresh }.map { canonical(it.name) }.distinct()
        if (names.isEmpty()) return emptyList()
        return recipes.mapNotNull { recipe ->
            val rows = ingredients[recipe.id].orEmpty()
            val used = names.count { name -> rows.any { matches(it.name, name) } }
            if (used == 0 || (requireAll && picks.isNotEmpty() && used < names.size)) return@mapNotNull null
            val food = rows.filterNot { Fridge.isStaple(it.name) }.map { it.toIngr() }
            Suggestion(recipe, used, forRecipe(food, fresh, today, products).missing)
        }.sortedWith(compareBy<Suggestion> { it.missing.size }.thenByDescending { it.used }
            .thenBy { it.recipe.prepMin + it.recipe.cookMin })
    }

    suspend fun addMissing(lines: List<Cooking.ShopLine>, note: String) = Graph.extraDb.withTransaction {
        val db = Graph.extra
        val existing = db.shoppingNow().filterNot { it.bought }.map { Cooking.key(it.name, it.unit) }.toMutableSet()
        var count = 0
        for (line in lines) if (existing.add(line.key)) {
            db.upsertShopping(ShoppingItem(name = line.name, amount = line.amount, unit = line.unit,
                category = line.category, key = line.key, note = note))
            count++
        }
        count
    }
}
