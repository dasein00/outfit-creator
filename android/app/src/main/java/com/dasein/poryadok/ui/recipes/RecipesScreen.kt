@file:OptIn(ExperimentalLayoutApi::class)

package com.dasein.poryadok.ui.recipes

import com.dasein.poryadok.ui.common.listMotion
import androidx.compose.material.icons.filled.Add
import com.dasein.poryadok.ui.common.cardViewport
import com.dasein.poryadok.ui.common.SectionPager
import com.dasein.poryadok.ui.common.rememberSectionPages
import androidx.compose.foundation.layout.Arrangement
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.HowTo
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import com.dasein.poryadok.ui.common.ConfirmDialog
import com.dasein.poryadok.data.RecipeRepo
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import android.widget.Toast
import com.dasein.poryadok.ui.common.AlertDialog
import com.dasein.poryadok.ui.common.Button
import androidx.compose.material3.CircularProgressIndicator
import com.dasein.poryadok.ui.common.OutlinedButton
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.Recipe
import com.dasein.poryadok.logic.MealType
import com.dasein.poryadok.logic.RECIPE_CATEGORIES
import com.dasein.poryadok.logic.cuisineOf
import com.dasein.poryadok.ui.Routes
import com.dasein.poryadok.ui.common.Empty
import com.dasein.poryadok.ui.common.FullCenter
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.HGap
import com.dasein.poryadok.ui.common.Ic
import com.dasein.poryadok.ui.common.IconAction
import com.dasein.poryadok.ui.common.Pill
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.io
import com.dasein.poryadok.ui.theme.LocalExtra
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import com.dasein.poryadok.logic.Paging
import com.dasein.poryadok.logic.TextQuery
import com.dasein.poryadok.ui.common.Glyph
import com.dasein.poryadok.ui.common.PageBar
import com.dasein.poryadok.ui.common.PageInfo
import com.dasein.poryadok.ui.common.SearchField
import kotlinx.coroutines.launch
import com.dasein.poryadok.logic.Fridge
import com.dasein.poryadok.logic.RecipeFacets
import com.dasein.poryadok.ui.common.FilterOption
import com.dasein.poryadok.ui.common.FilterRow
import com.dasein.poryadok.ui.common.FilterSheet
import com.dasein.poryadok.ui.common.OptionSheet
import com.dasein.poryadok.ui.common.SectionTabs
import com.dasein.poryadok.ui.common.SortFilterBar
import com.dasein.poryadok.ui.common.observe

private const val ALL = "Все"
private const val MINE = "Мои рецепты"
private const val FAV = "Избранное"

private val RECIPE_TABS = listOf("Каталог", "Меню", "Избранное", "Мои", "Черновики", "Архив")
private val RECIPE_TAB_GLYPHS = listOf("ui:book", "ui:calendar", "ui:heart", "ui:notebook", "doc/00", "ui:folder")

@Composable
fun RecipesScreen(nav: NavHostController, initialTab: Int, initialMode: Int, embedded: Boolean = false) {
    var tab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    val book = rememberRecipeBook()
    val ctx0 = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { com.dasein.poryadok.ui.common.io { RecipeDrafts.reload(); RecipeAiQueue.kick(ctx0) } }
    // Один раз: свои иконки, у которых прозрачный фон стал белым, переделываются из сохранённого исходника.
    LaunchedEffect(Unit) {
        val sp = com.dasein.poryadok.Graph.app.getSharedPreferences("ui_state", android.content.Context.MODE_PRIVATE)
        // По порядку: сначала починка белого фона (меняет пути), потом сбор иконок моих блюд в папку «Мои рецепты».
        io {
            if (!sp.getBoolean("recipe_icons_alpha_v1", false)) {
                RecipeIcons.repairWhiteBackgrounds()
                sp.edit().putBoolean("recipe_icons_alpha_v1", true).apply()
            }
            if (!sp.getBoolean("recipe_icons_folder_v1", false)) {
                RecipeIcons.collectMine()
                sp.edit().putBoolean("recipe_icons_folder_v1", true).apply()
            }
        }
    }
    Screen(
        title = "Рецепты",
        onBack = if (embedded) null else ({ nav.popBackStack() }),
        actions = {
            IconAction("ui:fridge", "Холодильник и подбор блюд") { nav.navigate(Routes.FRIDGE) }
            IconAction(Ic.cart, "Список покупок") { nav.navigate(Routes.SHOPPING) }
            IconAction("food/22", "История готовки") { nav.navigate(Routes.COOK_HISTORY) }
            IconAction("food/28", "Шаблоны меню") { nav.navigate(Routes.PRESETS) }
        },
        // «+ Рецепт» поверх списка в «Каталоге» и «Моих» — полупрозрачная, как у упражнений.
        fab = {
            if (tab == 0 || tab == 2 || tab == 3) androidx.compose.material3.ExtendedFloatingActionButton(
                elevation = com.dasein.poryadok.ui.common.fabElevation(), containerColor = com.dasein.poryadok.ui.common.fabColor(),
                contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onPrimary,
                onClick = { nav.navigate(Routes.recipeEdit(0)) },
                icon = { com.dasein.poryadok.ui.common.Icon(androidx.compose.material.icons.Icons.Default.Add, null) },
                text = { Text(btnLabel("Рецепт")) },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Text(
                "Кулинарная книга: ${book.recipes.size} рецептов, меню и планирование питания", fontSize = 13.sp, color = LocalExtra.current.dim,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            val sections = rememberSectionPages(RECIPE_TABS.indices.toList(), tab, { tab = it })
            SectionTabs(
                RECIPE_TABS, RECIPE_TAB_GLYPHS, sections,
                listOf(0, 0, book.recipes.count { it.favorite }, book.recipes.count { it.custom }, RecipeDrafts.list.value.size, book.archived.size),
            )
            if (!book.loaded) {
                FullCenter { CircularProgressIndicator() }
                return@Column
            }
            SectionPager(sections) { page ->
                when (page) {
                    0 -> Catalog(nav, book)
                    1 -> MenuPlanner(nav, book, initialMode)
                    2 -> Catalog(nav, book, FAV)
                    3 -> Catalog(nav, book, MINE)
                    4 -> RecipeDraftsTab(nav)
                    else -> Archive(nav, book)
                }
            }
        }
    }
}

/** Убрать блюдо в архив (или вернуть) одной кнопкой с подсказкой. */
private fun toggleArchive(ctx: android.content.Context, r: Recipe) {
    io { Graph.extra.setArchived(r.id, !r.archived) }
    Toast.makeText(ctx, if (r.archived) "«${r.name}» снова в каталоге" else "«${r.name}» в архиве — вернуть можно на вкладке «Архив»", Toast.LENGTH_SHORT).show()
}

/** Сортировка каталога. */
private enum class RecipeSort(val label: String) {
    NAME("По названию"), FRIDGE("Из холодильника"), FAST("Сначала быстрые"), KCAL("Меньше калорий"), PROTEIN("Больше белка"),
    EASY("Сначала простые"), NEW("Сначала новые"), RELEVANCE("По совпадению"),
}

/** Время приготовления и калорийность порции — варианты фильтров. */
private val TIME_OPTIONS = listOf("15" to "До 15 минут", "30" to "До 30 минут", "45" to "До 45 минут", "60" to "До 1 часа")
private val KCAL_OPTIONS = listOf("300" to "До 300 ккал", "450" to "До 450 ккал", "600" to "До 600 ккал", "800" to "До 800 ккал")

/** Какой лист фильтра открыт. */
private enum class CatalogSheet { SORT, ALL, CATEGORY, CUISINE, TIME, KCAL, FEATURES, FRIDGE, MEAL, BASE, PROTEIN, DIFFICULTY }

/** Каталог рецептов с поиском, сортировкой и фильтрами; [only] — тот же интерфейс для «Избранного» (FAV) и «Моих» (MINE). */
@Composable
private fun Catalog(nav: NavHostController, book: RecipeBook, only: String = ALL) {
    val ctx = LocalContext.current
    var menuFor by remember { mutableStateOf<Recipe?>(null) }
    menuFor?.let { RecipeQuickMenu(nav, it) { menuFor = null } }
    // Настройки (холодильник) — сразу последние известные, чтобы при возврате на экран порядок и фильтр не менялись на ходу.
    val settings by observe(CatalogMemory.settings) { Graph.prefs.settings }
    androidx.compose.runtime.SideEffect { settings?.let { CatalogMemory.settings = it } }
    val fridge = remember(settings?.fridge) { Fridge.decode(settings?.fridge.orEmpty()) }
    var q by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf(ALL) }
    var filters by rememberSaveable { mutableStateOf(setOf<String>()) }
    var cuisine by rememberSaveable { mutableStateOf("") }
    var time by rememberSaveable { mutableStateOf("") }
    var kcal by rememberSaveable { mutableStateOf("") }
    var meal by rememberSaveable { mutableStateOf("") }
    var base by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var diff by rememberSaveable { mutableStateOf("") }
    var prep by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(RecipeSort.NAME) }
    var sheet by remember { mutableStateOf<CatalogSheet?>(null) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var size by rememberSaveable { mutableIntStateOf(20) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val query = remember(q) { TextQuery.parse(q) }
    val inCat: (Recipe, String) -> Boolean = { r, c ->
        when (c) {
            ALL -> true
            MINE -> r.custom
            FAV -> r.favorite
            else -> r.category == c || (c in MEAL_CATEGORY && MEAL_CATEGORY.getValue(c) in MealType.parse(r.meals) && r.category !in RECIPE_CATEGORIES.drop(5))
        }
    }
    val names: (Recipe) -> List<String> = { r -> book.ingredients[r.id].orEmpty().map { it.name } }
    // Вкладки «Избранное» и «Мои» — тот же каталог, но только по своим блюдам.
    val source = remember(book, only) { if (only == ALL) book.recipes else book.recipes.filter { inCat(it, only) } }
    val fits = remember(source, fridge) {
        if (fridge.isEmpty && !fridge.onlyHave) emptyMap() else source.associate { it.id to Fridge.fit(names(it), fridge) }
    }
    val fridgeOn = fits.isNotEmpty()
    // Все фильтры, кроме категории и кухни (по ним считаются числа в списках этих групп).
    val pass: (Recipe, String?) -> Boolean = { r, skip ->
        val m = book.macros(r.id)
        (skip == "features" || filters.all { f -> matches(SmartFilter.valueOf(f), r, m) }) &&
            (skip == "time" || time.isEmpty() || r.totalMin() <= time.toInt()) &&
            (skip == "kcal" || kcal.isEmpty() || m.kcal <= kcal.toInt()) &&
            (skip == "meal" || meal.isEmpty() || meal.toInt() in MealType.parse(r.meals)) &&
            (skip == "base" || RecipeFacets.matchesBase(base, names(r))) &&
            (skip == "protein" || RecipeFacets.matchesProtein(protein, m.protein)) &&
            (skip == "diff" || RecipeFacets.matchesDifficulty(diff, r.difficulty)) &&
            (skip == "fridge" || fits.isEmpty() || fits[r.id]?.ok == true)
    }
    val searched = remember(source, query) { source.filter { r -> searchMatch(query, r, book.ingredients[r.id].orEmpty()) } }
    val matched = remember(searched, filters, time, kcal, fits, meal, base, protein, diff) { searched.filter { pass(it, null) } }
    /** Сколько блюд даст вариант группы при остальных выбранных фильтрах. */
    fun countWith(group: String, test: (Recipe) -> Boolean): Int =
        searched.count { r -> pass(r, group) && inCat(r, cat) && (cuisine.isEmpty() || cuisineOf(r.tags) == cuisine) && test(r) }
    val sorts = RecipeSort.entries.filter { (it != RecipeSort.RELEVANCE || !query.isEmpty) && (it != RecipeSort.FRIDGE || fridgeOn) }
    val sortNow = if (sort in sorts) sort else RecipeSort.NAME
    val list = remember(matched, cat, cuisine, sortNow, fits, prep) {
        val base = matched.filter { r -> inCat(r, cat) && (cuisine.isEmpty() || cuisineOf(r.tags) == cuisine) && (cat != PREP_CATEGORY || prepKindMatches(prep, r)) }
        when (sortNow) {
            RecipeSort.NAME -> base.sortedWith(compareByDescending<Recipe> { it.favorite }.thenBy { it.name })
            RecipeSort.FRIDGE -> base.sortedWith(compareBy<Recipe> { fits[it.id]?.let(Fridge::rank) ?: 0 }.thenBy { it.name })
            RecipeSort.FAST -> base.sortedBy { it.totalMin() }
            RecipeSort.KCAL -> base.sortedBy { book.macros(it.id).kcal }
            RecipeSort.PROTEIN -> base.sortedByDescending { book.macros(it.id).protein }
            RecipeSort.EASY -> base.sortedWith(compareBy<Recipe> { it.difficulty }.thenBy { it.totalMin() })
            RecipeSort.NEW -> base.sortedByDescending { it.createdAt }
            RecipeSort.RELEVANCE -> base.sortedByDescending { TextQuery.score(it.name, it.tags + " " + book.ingredients[it.id].orEmpty().joinToString(" ") { i -> i.name }, query) }
        }
    }
    // Новые условия — с первой страницы. Сравниваем с сохранёнными условиями, а не просто при появлении на экране:
    // экран создаётся заново при каждом возврате из карточки блюда, и сброс «при запуске» уводил на первую страницу.
    val filterKey = if (settings == null) null else
        listOf(q, cat, cuisine, filters.sorted(), sort, time, kcal, settings?.fridge.orEmpty(), meal, base, protein, diff, prep).joinToString("\u0001")
    var lastFilterKey by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(filterKey) {
        if (filterKey == null) return@LaunchedEffect
        if (lastFilterKey != null && lastFilterKey != filterKey) page = 0
        lastFilterKey = filterKey
    }
    val p = Paging.clamp(page, list.size, size)
    val pages = Paging.pages(list.size, size)
    val go: (Int) -> Unit = { page = it; scope.launch { listState.animateScrollToItem(1) } }
    val cuisines = remember(source) { source.mapNotNull { cuisineOf(it.tags) }.distinct().sorted() }
    val active = listOf(
        cat != ALL, cuisine.isNotEmpty(), time.isNotEmpty(), kcal.isNotEmpty(), filters.isNotEmpty(), fridgeOn,
        meal.isNotEmpty(), base.isNotEmpty(), protein.isNotEmpty(), diff.isNotEmpty(),
    ).count { it }
    val mealLabel = meal.toIntOrNull()?.let { MealType.name(it) }
    val baseLabel = RecipeFacets.BASE_OPTIONS.firstOrNull { it.first == base }?.second
    val proteinLabel = RecipeFacets.PROTEIN_OPTIONS.firstOrNull { it.first == protein }?.second?.substringBefore(" (")
    val diffLabel = RecipeFacets.DIFFICULTY_OPTIONS.firstOrNull { it.first == diff }?.second
    val fridgeProducts = remember(source) {
        source.flatMap { r -> names(r).distinct() }.filter { !Fridge.isStaple(it) }
            .groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }
    }
    fun saveFridge(spec: Fridge.Spec) {
        io { Graph.prefs.update { it.copy(fridge = Fridge.encode(spec)) } }
        sort = if (spec.isEmpty && !spec.onlyHave) RecipeSort.NAME else RecipeSort.FRIDGE
    }

    when (sheet) {
        CatalogSheet.SORT -> OptionSheet("Сортировка", sorts.map { FilterOption(it.name, it.label) }, setOf(sortNow.name), onDismiss = { sheet = null }) {
            sort = RecipeSort.valueOf(it.first()); sheet = null
        }
        CatalogSheet.CATEGORY -> OptionSheet(
            "Категория", ((if (only == ALL) listOf(ALL, FAV, MINE) else listOf(ALL)) + RECIPE_CATEGORIES).map { c -> FilterOption(c, c, matched.count { inCat(it, c) }) },
            setOf(cat), onDismiss = { sheet = null },
        ) { cat = it.firstOrNull() ?: ALL; sheet = null }
        CatalogSheet.CUISINE -> OptionSheet(
            "Кухня", listOf(FilterOption("", "Любая", matched.size)) + cuisines.map { c -> FilterOption(c, c, matched.count { cuisineOf(it.tags) == c }) },
            setOf(cuisine), onDismiss = { sheet = null },
        ) { cuisine = it.firstOrNull().orEmpty(); sheet = null }
        CatalogSheet.MEAL -> OptionSheet(
            "Приём пищи",
            listOf(FilterOption("", "Любой", countWith("meal") { true })) +
                MealType.order.map { m -> FilterOption("$m", MealType.name(m), countWith("meal") { m in MealType.parse(it.meals) }) },
            setOf(meal), onDismiss = { sheet = null },
        ) { meal = it.firstOrNull().orEmpty(); sheet = null }
        CatalogSheet.BASE -> OptionSheet(
            "Мясо и основа",
            listOf(FilterOption("", "Все", countWith("base") { true })) +
                RecipeFacets.BASE_OPTIONS.map { (k, l) -> FilterOption(k, l, countWith("base") { RecipeFacets.matchesBase(k, names(it)) }) },
            setOf(base), onDismiss = { sheet = null },
        ) { base = it.firstOrNull().orEmpty(); sheet = null }
        CatalogSheet.PROTEIN -> OptionSheet(
            "Белок на порцию",
            listOf(FilterOption("", "Любой", countWith("protein") { true })) +
                RecipeFacets.PROTEIN_OPTIONS.map { (k, l) -> FilterOption(k, l, countWith("protein") { RecipeFacets.matchesProtein(k, book.macros(it.id).protein) }) },
            setOf(protein), onDismiss = { sheet = null },
        ) { protein = it.firstOrNull().orEmpty(); sheet = null }
        CatalogSheet.DIFFICULTY -> OptionSheet(
            "Сложность",
            listOf(FilterOption("", "Любая", countWith("diff") { true })) +
                RecipeFacets.DIFFICULTY_OPTIONS.map { (k, l) -> FilterOption(k, l, countWith("diff") { RecipeFacets.matchesDifficulty(k, it.difficulty) }) },
            setOf(diff), onDismiss = { sheet = null },
        ) { diff = it.firstOrNull().orEmpty(); sheet = null }
        CatalogSheet.TIME -> OptionSheet(
            "Время приготовления", listOf(FilterOption("", "Любое", countWith("time") { true })) + TIME_OPTIONS.map { (k, l) -> FilterOption(k, l, countWith("time") { it.totalMin() <= k.toInt() }) },
            setOf(time), onDismiss = { sheet = null },
        ) { time = it.firstOrNull().orEmpty(); sheet = null }
        CatalogSheet.KCAL -> OptionSheet(
            "Калорийность порции", listOf(FilterOption("", "Любая", countWith("kcal") { true })) + KCAL_OPTIONS.map { (k, l) -> FilterOption(k, l, countWith("kcal") { book.macros(it.id).kcal <= k.toInt() }) },
            setOf(kcal), onDismiss = { sheet = null },
        ) { kcal = it.firstOrNull().orEmpty(); sheet = null }
        CatalogSheet.FEATURES -> OptionSheet(
            "Особенности", SmartFilter.entries.map { f -> FilterOption(f.name, f.label.replaceFirstChar(Char::uppercase), countWith("features") { matches(f, it, book.macros(it.id)) }) },
            filters, multi = true, onDismiss = { sheet = null },
        ) { filters = it; sheet = null }
        CatalogSheet.FRIDGE -> FridgeSheet(
            fridgeProducts, fridge,
            countFor = { spec -> source.count { Fridge.fit(names(it), spec).ok } },
            onDismiss = { sheet = null },
        ) { saveFridge(it); sheet = null }
        CatalogSheet.ALL -> FilterSheet(
            "Фильтры", { sheet = null },
            onReset = if (active == 0) null else ({
                cat = ALL; cuisine = ""; time = ""; kcal = ""; filters = emptySet(); meal = ""; base = ""; protein = ""; diff = ""
                saveFridge(Fridge.Spec())
            }),
            applyLabel = "Показать: ${list.size}", onApply = { sheet = null },
        ) {
            FilterRow("Из холодильника", if (fridgeOn) fridgeLabel(fridge) else null) { sheet = CatalogSheet.FRIDGE }
            FilterRow("Мясо и основа", baseLabel) { sheet = CatalogSheet.BASE }
            FilterRow("Белок", proteinLabel) { sheet = CatalogSheet.PROTEIN }
            FilterRow("Приём пищи", mealLabel) { sheet = CatalogSheet.MEAL }
            FilterRow("Категория", cat.takeIf { it != ALL }) { sheet = CatalogSheet.CATEGORY }
            FilterRow("Кухня", cuisine.ifEmpty { null }) { sheet = CatalogSheet.CUISINE }
            FilterRow("Время", TIME_OPTIONS.firstOrNull { it.first == time }?.second) { sheet = CatalogSheet.TIME }
            FilterRow("Калории", KCAL_OPTIONS.firstOrNull { it.first == kcal }?.second) { sheet = CatalogSheet.KCAL }
            FilterRow("Сложность", diffLabel) { sheet = CatalogSheet.DIFFICULTY }
            FilterRow("Особенности", featuresLabel(filters)) { sheet = CatalogSheet.FEATURES }
        }
        null -> Unit
    }

    LazyColumn(modifier = Modifier.cardViewport(), state = listState, contentPadding = PaddingValues(bottom = com.dasein.poryadok.ui.common.listBottom(32.dp))) {
        item {
            Gap(8.dp)
            SearchField(q, { q = it }, "Блюдо, ингредиенты, тег: «курица рис -грибы»")
            Gap(8.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { nav.navigate(Routes.FRIDGE) }, Modifier.weight(1f)) { Text(btnLabel("Холодильник")) }
                OutlinedButton(onClick = { nav.navigate(Routes.SHOPPING) }, Modifier.weight(1f)) { Text(btnLabel("Покупки")) }
            }
            Gap(6.dp)
            // «+ Рецепт» — плавающая кнопка внизу, здесь не дублируется. «Создать меню» — в подразделе «Меню».
            // «Что приготовить» — в начале списка и уезжает вместе с ним при прокрутке.
            OutlinedButton(onClick = { nav.navigate(WHAT_TO_COOK_ROUTE) }, Modifier.fillMaxWidth()) { Text("Что приготовить из того, что есть дома?") }
            if (only == MINE) { Gap(8.dp); RecipeShareButtons(source.sortedByDescending { it.createdAt })
                MissingIngredientIcons(book)
            }
            Gap(4.dp)
        }
        item {
            SortFilterBar(sortNow.label, { sheet = CatalogSheet.SORT }, active) { sheet = CatalogSheet.ALL }
            if (cat == PREP_CATEGORY) {
                Gap(6.dp)
                KitchenPick("Способ", PREP_KINDS.firstOrNull { it.first == prep }?.second ?: "Все",
                    listOf("Все") + PREP_KINDS.map { it.second }) { choice ->
                    prep = PREP_KINDS.firstOrNull { it.second == choice }?.first.orEmpty()
                }
            }
            PageInfo(list.size, p, size, { size = it; page = 0 }, "рецептов")
            PageBar(p, pages, go)
            Text("Значок архива рядом с сердечком убирает блюдо из каталога", fontSize = 12.sp, color = LocalExtra.current.dim, modifier = Modifier.padding(top = 6.dp))
            Gap(6.dp)
        }
        if (list.isEmpty() && source.isEmpty() && only == FAV) item {
            Empty(Ic.heart, "Избранного пока нет", "Отмечайте сердечком блюда, которые готовите чаще всего, — они будут под рукой и первыми в подборе меню.")
        } else if (list.isEmpty() && source.isEmpty() && only == MINE) item {
            Empty(Ic.notebook, "Своих рецептов пока нет", "Добавьте блюдо: ингредиенты из базы продуктов, шаги — КБЖУ посчитается автоматически.")
        } else if (list.isEmpty()) item {
            Empty(Ic.search, "Ничего не нашлось", if (fridgeOn) "Отметьте в холодильнике больше продуктов или выключите «Только если всё есть»." else "Измените запрос или фильтры — или добавьте свой рецепт.")
        }
        items(Paging.slice(list, p, size), key = { it.id }) { r ->
            Column(listMotion()) {
                RecipeCard(r, book.macros(r.id), onClick = { nav.navigate(Routes.recipe(r.id)) }, onFavorite = { io { Graph.extra.setFavorite(r.id, !r.favorite) } }, onLongClick = { menuFor = r }, onArchive = { toggleArchive(ctx, r) })
                fits[r.id]?.let { f ->
                    Text(
                        if (f.lacking.isEmpty()) "✓ Всё есть дома" else "Не хватает: " + f.lacking.take(4).joinToString(", ") + if (f.lacking.size > 4) " и ещё ${f.lacking.size - 4}" else "",
                        fontSize = 12.sp, color = if (f.lacking.isEmpty()) MaterialTheme.colorScheme.primary else LocalExtra.current.dim,
                        modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 6.dp),
                    )
                }
            }
        }
        item { Gap(4.dp); PageBar(p, pages, go) }
        item { HowTo("recipes") }
    }
}

private fun fridgeLabel(f: Fridge.Spec): String = when {
    f.main.isNotEmpty() -> f.main.first() + if (f.count > 1) " +${f.count - 1}" else ""
    f.have.isNotEmpty() -> "Есть: ${f.have.size}"
    f.missing.isNotEmpty() -> "Без ${f.missing.size} прод."
    else -> "Всё есть"
}

private fun featuresLabel(f: Set<String>): String? = when (f.size) {
    0 -> null
    1 -> SmartFilter.valueOf(f.first()).label.replaceFirstChar(Char::uppercase)
    else -> "Особенности: ${f.size}"
}

/** Архив: блюда, которые не понравились. Они не попадают в каталог и подбор меню, но их можно вернуть. */
@Composable
private fun Archive(nav: NavHostController, book: RecipeBook) {
    val ctx = LocalContext.current
    var q by rememberSaveable { mutableStateOf("") }
    var confirmAll by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Recipe?>(null) }
    var deleteOne by remember { mutableStateOf<Recipe?>(null) }
    menuFor?.let { RecipeQuickMenu(nav, it) { menuFor = null } }
    deleteOne?.let { r ->
        ConfirmDialog("Удалить рецепт навсегда?", "«${r.name}» исчезнет из архива и базы. Уже запланированные блюда останутся в меню.", onDismiss = { deleteOne = null }) {
            io { RecipeRepo.deleteRecipe(r.id) }
        }
    }
    val query = remember(q) { TextQuery.parse(q) }
    val list = book.archived.filter { searchMatch(query, it, book.ingredients[it.id].orEmpty()) }.sortedBy { it.name }
    if (confirmAll) AlertDialog(
        onDismissRequest = { confirmAll = false },
        title = { Text(btnLabel("Вернуть все рецепты?")) },
        text = { Text("Все ${book.archived.size} рецептов из архива снова появятся в каталоге и подборе меню.") },
        confirmButton = {
            TextButton(onClick = {
                val ids = book.archived.map { it.id }
                io { ids.forEach { Graph.extra.setArchived(it, false) } }
                confirmAll = false
            }) { Text(btnLabel("Вернуть")) }
        },
        dismissButton = { TextButton(onClick = { confirmAll = false }) { Text(btnLabel("Отмена")) } },
    )
    LazyColumn(modifier = Modifier.cardViewport(), contentPadding = PaddingValues(bottom = com.dasein.poryadok.ui.common.listBottom(32.dp))) {
        item {
            Text(
                "Сюда попадают блюда, которые вам не понравились: они не видны в каталоге и не попадают в подбор меню. " +
                    "Убрать в архив — удержать рецепт в каталоге или кнопка «Убрать в архив» на странице рецепта. Отсюда рецепт можно вернуть или удалить навсегда.",
                fontSize = 13.sp, color = LocalExtra.current.dim,
            )
            Gap(8.dp)
            if (book.archived.size > 5) {
                SearchField(q, { q = it }, "Поиск в архиве")
                Gap(8.dp)
            }
            if (book.archived.size > 1) OutlinedButton(onClick = { confirmAll = true }, Modifier.fillMaxWidth()) { Text(btnLabel("Вернуть все в каталог")) }
            Gap(8.dp)
        }
        if (book.archived.isEmpty()) item {
            Empty(Ic.archive, "Архив пуст", "Не понравилось блюдо? Нажмите значок архива рядом с сердечком — оно перестанет попадаться.")
        }
        items(list, key = { it.id }) { r ->
            Column(listMotion()) {
                RecipeCard(r, book.macros(r.id), onClick = { nav.navigate(Routes.recipe(r.id)) }, onFavorite = { io { Graph.extra.setFavorite(r.id, !r.favorite) } }, onLongClick = { menuFor = r }, onArchive = { toggleArchive(ctx, r) })
                Row(Modifier.padding(bottom = 4.dp)) {
                    TextButton(onClick = {
                        io { Graph.extra.setArchived(r.id, false) }
                        Toast.makeText(ctx, "«${r.name}» снова в каталоге", Toast.LENGTH_SHORT).show()
                    }) { Text(btnLabel("Вернуть в каталог")) }
                    TextButton(onClick = { deleteOne = r }) { Text(btnLabel("Удалить навсегда"), color = LocalExtra.current.danger) }
                }
            }
        }
        item { HowTo("recipes") }
    }
}

/** Категории-приёмы пищи ищут и по отметкам «подходит для». */
private val MEAL_CATEGORY = mapOf("Завтраки" to MealType.BREAKFAST, "Обеды" to MealType.LUNCH, "Ужины" to MealType.DINNER, "Перекусы" to MealType.SNACK)

private val FAV_FILTERS = listOf("Все", "Завтраки", "Обеды", "Ужины", "Перекусы", "Быстрые", "Высокобелковые", "Низкокалорийные")

@Composable
private fun Favorites(nav: NavHostController, book: RecipeBook) {
    val ctx = LocalContext.current
    var menuFor by remember { mutableStateOf<Recipe?>(null) }
    menuFor?.let { RecipeQuickMenu(nav, it) { menuFor = null } }
    var f by rememberSaveable { mutableStateOf("Все") }
    val list = book.recipes.filter { it.favorite }.filter { r ->
        val m = book.macros(r.id)
        when (f) {
            "Быстрые" -> matches(SmartFilter.FAST20, r, m)
            "Высокобелковые" -> matches(SmartFilter.HIGHPROTEIN, r, m)
            "Низкокалорийные" -> matches(SmartFilter.LOWCAL, r, m)
            "Все" -> true
            else -> r.category == f || MEAL_CATEGORY[f]?.let { it in MealType.parse(r.meals) } == true
        }
    }
    LazyColumn(modifier = Modifier.cardViewport(), contentPadding = PaddingValues(bottom = com.dasein.poryadok.ui.common.listBottom(32.dp))) {
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FAV_FILTERS.forEach { Pill(it, it == f) { f = it } }
            }
            Gap(10.dp)
        }
        if (list.isEmpty()) item {
            Empty(Ic.heart, "Избранного пока нет", "Отмечайте сердечком блюда, которые готовите чаще всего, — они будут под рукой и первыми в подборе меню.")
        }
        items(list, key = { it.id }) { r ->
            Column(listMotion()) {
                RecipeCard(r, book.macros(r.id), onClick = { nav.navigate(Routes.recipe(r.id)) }, onFavorite = { io { Graph.extra.setFavorite(r.id, false) } }, onLongClick = { menuFor = r }, onArchive = { toggleArchive(ctx, r) })
            }
        }
        item { HowTo("recipes") }
    }
}

@Composable
private fun Mine(nav: NavHostController, book: RecipeBook) {
    val ctx = LocalContext.current
    var menuFor by remember { mutableStateOf<Recipe?>(null) }
    menuFor?.let { RecipeQuickMenu(nav, it) { menuFor = null } }
    val list = book.recipes.filter { it.custom }.sortedByDescending { it.createdAt }
    LazyColumn(modifier = Modifier.cardViewport(), contentPadding = PaddingValues(bottom = com.dasein.poryadok.ui.common.listBottom(32.dp))) {
        item {
            Button(onClick = { nav.navigate(Routes.recipeEdit(0)) }, Modifier.fillMaxWidth()) { Text(btnLabel("+ Добавить рецепт")) }
            Gap(8.dp)
            RecipeShareButtons(list)
            Gap(10.dp)
        }
        if (list.isEmpty()) item {
            Empty(Ic.notebook, "Своих рецептов пока нет", "Добавьте блюдо: ингредиенты из базы продуктов, шаги — КБЖУ посчитается автоматически.")
        }
        items(list, key = { it.id }) { r ->
            Column(listMotion()) {
                RecipeCard(r, book.macros(r.id), onClick = { nav.navigate(Routes.recipe(r.id)) }, onFavorite = { io { Graph.extra.setFavorite(r.id, !r.favorite) } }, onLongClick = { menuFor = r }, onArchive = { toggleArchive(ctx, r) })
            }
        }
        item { HowTo("recipes") }
    }
}

@Composable
internal fun CenterNote(text: String) {
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = LocalExtra.current.dim, fontSize = 13.sp)
    }
}

/** Меню по долгому нажатию на рецепт: открыть, изменить, поделиться, избранное, архив (из архива — удалить). */
@Composable
private fun RecipeQuickMenu(nav: NavHostController, r: Recipe, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var share by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var icon by remember { mutableStateOf(false) }
    if (share) { ShareRecipesDialog(listOf(r), setOf(r.id)) { share = false; onDismiss() }; return }
    if (icon) { RecipeIconDialog(r) { icon = false; onDismiss() }; return }
    if (delete) {
        ConfirmDialog("Удалить рецепт навсегда?", "«${r.name}» исчезнет из архива и базы. Уже запланированные блюда останутся в меню.", onDismiss = { delete = false; onDismiss() }) {
            io { RecipeRepo.deleteRecipe(r.id) }
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(r.name) },
        text = {
            Column {
                TextButton(onClick = { onDismiss(); nav.navigate(Routes.recipe(r.id)) }, Modifier.fillMaxWidth()) { Text(btnLabel("Открыть рецепт")) }
                TextButton(onClick = { onDismiss(); nav.navigate(Routes.recipeEdit(r.id)) }, Modifier.fillMaxWidth()) { Text(btnLabel("Изменить рецепт")) }
                TextButton(onClick = { icon = true }, Modifier.fillMaxWidth()) { Text(btnLabel("Сменить иконку")) }
                TextButton(onClick = { share = true }, Modifier.fillMaxWidth()) { Text(btnLabel("Поделиться рецептом (файл)")) }
                TextButton(onClick = { io { Graph.extra.setFavorite(r.id, !r.favorite) }; onDismiss() }, Modifier.fillMaxWidth()) {
                    Text(if (r.favorite) "Убрать из избранного" else "В избранное")
                }
                TextButton(onClick = {
                    io { Graph.extra.setArchived(r.id, !r.archived) }
                    Toast.makeText(ctx, if (r.archived) "Рецепт возвращён в каталог" else "Рецепт в архиве — вернуть можно на вкладке «Архив»", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }, Modifier.fillMaxWidth()) { Text(if (r.archived) "Вернуть из архива" else "Убрать в архив") }
                if (r.archived) TextButton(onClick = { delete = true }, Modifier.fillMaxWidth()) {
                    Text(btnLabel("Удалить навсегда"), color = LocalExtra.current.danger)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(btnLabel("Закрыть")) } },
    )
}

private const val PREP_CATEGORY = "Заготовки"

/** Способы заготовки: ключ-тег, подпись и слова в названии или тегах, по которым узнаём и старые рецепты. */
private val PREP_KINDS = listOf(
    Triple("заморозка", "Заморозка", listOf("заморозк", "полуфабрикат")),
    Triple("засолка", "Засолка", listOf("засол", "посол", "солён", "солен", "малосол", "квашен", "маринов")),
    Triple("копчение", "Копчение", listOf("копч", "копти")),
    Triple("вяление", "Вяление", listOf("вялен", "джерки", "сушён")),
)

private fun prepKindMatches(kind: String, r: Recipe): Boolean {
    if (kind.isEmpty()) return true
    val words = PREP_KINDS.firstOrNull { it.first == kind }?.third ?: return true
    val text = (r.name + " " + r.tags).lowercase()
    return words.any { it in text } || r.tags.split(',').any { it.trim().equals(kind, ignoreCase = true) }
}

/** Последние настройки для каталога — чтобы при возврате на экран не ждать их загрузки. */
private object CatalogMemory {
    var settings: com.dasein.poryadok.data.Settings? = null
}

@Composable
private fun MissingIngredientIcons(book: RecipeBook) {
    var show by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { show = true }) { Text("Ингредиенты без иконок") }
    if (!show) return
    var mine by rememberSaveable { mutableStateOf(true) }
    val products by observe(emptyList()) { Graph.extra.products() }
    val ctx = LocalContext.current
    val names = remember(book, products, mine) {
        val assigned = products.filterNot { it.icon.isNullOrBlank() }.mapTo(hashSetOf()) { Fridge.norm(it.name) }
        book.recipes.asSequence().filter { !mine || it.custom }
            .flatMap { book.ingredients[it.id].orEmpty().asSequence() }
            .map { it.name.trim() }.filter { it.isNotBlank() }
            .distinctBy { Fridge.norm(it) }
            .filter { Fridge.norm(it) !in assigned && com.dasein.poryadok.logic.IngredientIcons.find(it) == null }
            .sortedBy { Fridge.norm(it) }.toList()
    }
    AlertDialog(
        onDismissRequest = { show = false },
        title = { Text("Без отдельных иконок · ${names.size}") },
        text = {
            Column {
                Text(if (mine) "Мои рецепты" else "Все рецепты без архива")
                TextButton(onClick = { mine = !mine }) {
                    Text(if (mine) "Показать все рецепты" else "Только мои рецепты")
                }
                if (names.isEmpty()) Text("В выбранных рецептах таких ингредиентов нет.")
                else LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(names) { Text(it, modifier = Modifier.padding(vertical = 4.dp)) }
                }
            }
        },
        dismissButton = {
            if (names.isNotEmpty()) TextButton(onClick = {
                ctx.getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("Ингредиенты", names.joinToString("\n")))
                android.widget.Toast.makeText(ctx, "Список скопирован", android.widget.Toast.LENGTH_SHORT).show()
            }) { Text("Скопировать") }
        },
        confirmButton = { TextButton(onClick = { show = false }) { Text("Закрыть") } },
    )
}
