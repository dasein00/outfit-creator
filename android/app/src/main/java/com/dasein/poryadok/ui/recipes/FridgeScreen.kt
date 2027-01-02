@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dasein.poryadok.ui.recipes

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.*
import com.dasein.poryadok.logic.Cooking
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.ui.Routes
import com.dasein.poryadok.ui.common.*
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FridgeScreen(nav: NavHostController) {
    val stock by observe<List<StockItem>?>(null) { Graph.extra.stock() }
    val products by observe(emptyList()) { Graph.extra.products() }
    val book = rememberRecipeBook()
    val ctx = LocalContext.current
    val today = Dates.today()
    val scope = rememberCoroutineScope()
    val extra = LocalExtra.current
    val scroll = rememberLazyListState()
    var edit by remember { mutableStateOf<StockItem?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var selection by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var requireAll by rememberSaveable { mutableStateOf(true) }
    var onlyReady by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf<Recipe?>(null) }
    val rows = stock.orEmpty()
    val motion = LocalMotion.current
    val usable = rows.filterNot { it.expired(today) }
    val selected = usable.map { it.id }.intersect(selection.toSet())
    val matches by produceState<List<Kitchen.Suggestion>?>(null, book, stock, selected, requireAll, today, products) {
        value = null
        if (book.loaded && stock != null) value = withContext(Dispatchers.Default) {
            Kitchen.suggest(book.recipes, book.ingredients, rows, selected, requireAll, today,
                products.associate { it.name to it.gramsPerUnit })
        }
    }
    val results = matches.orEmpty().filter { !onlyReady || it.missing.isEmpty() }
    Screen("Холодильник", onBack = { nav.popBackStack() }, actions = {
        KitchenAction("Меню") { nav.navigate(Routes.recipes(1)) }
        IconAction(Ic.cart, "Покупки") { if (!nav.popBackStack(Routes.SHOPPING, false)) nav.navigate(Routes.SHOPPING) }
    }) { pad ->
        ShelfViewport(scroll, products, Modifier.padding(pad), { edit = it }) { drag ->
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), state = scroll,
                contentPadding = PaddingValues(bottom = 48.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(when {
                            rows.isEmpty() -> "Нажмите + на полке"
                            editing -> "Выберите, что изменить"
                            else -> "Выберите продукты для блюда"
                        }, Modifier.weight(1f), fontSize = 14.sp, color = extra.dim)
                        if (rows.isNotEmpty()) KitchenAction(if (editing) "Готово" else "Изменить") { editing = !editing }
                        else KitchenAction("Покупки") { nav.navigate(Routes.SHOPPING) }
                    }
                }
                item {
                    Text("Удержите и потяните на полку. Для правки держите дольше.",
                        fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(bottom = 8.dp))
                    ColdShelves(rows, selected, today, editing, onAdd = { shelf, position ->
                        edit = StockItem(name = "", shelf = shelf, position = position)
                    },
                        onEdit = { edit = it }, onPick = { item ->
                            selection = if (item.id in selected) selection - item.id else selection + item.id
                        }, products = products, drag = drag)
                }
                item {
                    Gap(12.dp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { scope.launch { if (motion) scroll.animateScrollToItem(3) else scroll.scrollToItem(3) } },
                            modifier = Modifier.weight(1f), enabled = usable.isNotEmpty()) {
                            Text(btnLabel("Что приготовить" + (matches?.let { " · ${results.size}" } ?: "")))
                        }
                        if (selected.isNotEmpty()) TextButton(onClick = { selection = emptyList() }) { Text(btnLabel("Сбросить")) }
                    }
                }
                item {
                    SectionTitle(if (selected.isEmpty()) "Из запасов" else "По выбранным продуктам")
                    if (usable.isEmpty()) {
                        Text(if (rows.isEmpty()) "Добавьте продукты на полки или перенесите их из корзины в «Покупках»."
                            else "У продуктов на полках истёк срок годности. Они исключены из подбора.",
                            color = extra.dim, fontSize = 14.sp)
                    } else {
                        if (selected.isNotEmpty()) {
                            Text(rows.filter { it.id in selected }.joinToString(", ") { it.name },
                                fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Gap(6.dp)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (selected.size > 1) {
                                Pill("Все выбранные", requireAll) { requireAll = true }
                                Pill("Любой", !requireAll) { requireAll = false }
                            }
                            Pill("Всё есть", onlyReady) { onlyReady = !onlyReady }
                        }
                        Gap(8.dp)
                        Text("На весь рецепт. Воду, соль, сахар, растительное масло и специи считаем базовыми. Без меры учитываем наличие.",
                            color = extra.dim, fontSize = 12.sp)
                        Gap(10.dp)
                        if (matches == null) Text("Подбираем блюда…")
                        else if (results.isEmpty()) Text(if (onlyReady) "Снимите «Всё есть», чтобы увидеть блюда с недостающими продуктами."
                            else "Подходящих блюд нет. Попробуйте выбрать другие продукты.")
                    }
                }
                items(results, key = { it.recipe.id }) { result ->
                    val r = result.recipe
                    Tile(Modifier.padding(bottom = 10.dp), onClick = { nav.navigate(Routes.recipe(r.id)) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RecipeThumb(r, 54.dp)
                            HGap(12.dp)
                            Column(Modifier.weight(1f)) {
                                Text(r.name, fontWeight = FontWeight.SemiBold)
                                Text(listOfNotNull(r.totalMin().takeIf { it > 0 }?.let { "$it мин" }, "Порций · ${r.servings}")
                                    .joinToString("   "), fontSize = 12.sp, color = extra.dim)
                            }
                        }
                        Gap(8.dp)
                        if (result.missing.isNotEmpty()) Text("Докупить · " + result.missing.joinToString(", ") {
                            "${it.name.lowercase()} ${Cooking.amount(it.amount)} ${it.unit}".trim()
                        }, fontSize = 13.sp, color = extra.dim)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            if (result.missing.isEmpty()) Text("Всё есть", fontSize = 14.sp, color = extra.ok)
                            else TextButton(onClick = {
                                scope.launch {
                                    val n = Kitchen.addMissing(result.missing, r.name)
                                    Toast.makeText(ctx, if (n == 0) "Уже в покупках" else "Добавлено в покупки · $n", Toast.LENGTH_SHORT).show()
                                }
                            }) { Text(btnLabel("Докупить")) }
                            TextButton(onClick = { menu = r }) { Text(btnLabel("В меню")) }
                        }
                    }
                }
                item {
                    OutlinedButton(onClick = { nav.navigate(WHAT_TO_COOK_ROUTE) }, Modifier.fillMaxWidth()) {
                        Text(btnLabel("Подобрать вручную"))
                    }
                }
            }
        }
    }
    edit?.let { StockDialog(it, products) { edit = null } }
    menu?.let { recipe ->
        AddToMenuDialog(recipe.id, recipe.meals, onDismiss = { menu = null }) { msg ->
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun StockDialog(initial: StockItem, products: List<FoodProduct>, close: () -> Unit) {
    var item by remember { mutableStateOf(initial) }
    var amount by remember { mutableStateOf(if (item.amount == 0.0) "" else Cooking.amount(item.amount)) }
    var date by remember { mutableStateOf(false) }
    var manualShelf by remember { mutableStateOf(initial.id != 0L || initial.shelf == Kitchen.SPICES || initial.shelf >= Kitchen.FREEZER) }
    val valid = item.name.isNotBlank() && (amount.isBlank() || amount.num()?.let { it > 0 && it.isFinite() } == true)
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (initial.id == 0L) "На полку" else "Продукт") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                IngredientField(item.name, "Название", products, { input ->
                    item = item.copy(name = input)
                }) { product ->
                    item = item.copy(name = product.name,
                        shelf = if (manualShelf) item.shelf else Kitchen.shelf(product.name, product.category))
                }
                KitchenAmount(amount, item.unit, { amount = it }, { item = item.copy(unit = it) })
                FieldButton("Годен до", item.expires?.let { Dates.short(it) } ?: "Не указано", Modifier.fillMaxWidth()) { date = true }
                KitchenPick("Полка", Kitchen.shelves.getOrElse(item.shelf) { "Прочее" },
                    Kitchen.shelves.take(Kitchen.CABINET) + Kitchen.shelves.drop(Kitchen.FREEZER) +
                        Kitchen.shelves.subList(Kitchen.CABINET, Kitchen.FREEZER)) {
                    manualShelf = true
                    item = item.copy(shelf = Kitchen.shelves.indexOf(it), position = null)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val matched = products.firstOrNull { it.name.equals(item.name.trim(), true) }
                val autoShelf = Kitchen.shelf(item.name, matched?.category.orEmpty())
                val shelf = if (!manualShelf && (matched != null || autoShelf != 3)) autoShelf else item.shelf
                val row = item.copy(name = com.dasein.poryadok.data.IngredientCatalog.correct(item.name.trim()), shelf = shelf,
                    position = item.position.takeIf { shelf == initial.shelf },
                    amount = amount.num() ?: 0.0, unit = Kitchen.unit(item.unit))
                io { Graph.extra.upsertStock(row) }
                close()
            }, enabled = valid) { Text(btnLabel("Сохранить")) }
        },
        dismissButton = {
            ButtonsRow {
                if (initial.id != 0L) TextButton(onClick = {
                    io { Graph.extra.deleteStock(initial) }
                    close()
                }) { Text(btnLabel("Убрать"), color = LocalExtra.current.danger) }
                TextButton(onClick = close) { Text(btnLabel("Отмена")) }
            }
        },
    )
    if (date) DatePickDialog(item.expires, { date = false }, { item = item.copy(expires = it) })
}
