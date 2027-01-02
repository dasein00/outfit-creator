@file:OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.dasein.poryadok.ui.recipes

import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.dasein.poryadok.ui.common.pressFeedback
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.Glyph
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.dasein.poryadok.ui.common.AlertDialog
import androidx.compose.material3.MaterialTheme
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.BodyProfile
import com.dasein.poryadok.data.Recipe
import com.dasein.poryadok.data.RecipeIngredient
import com.dasein.poryadok.data.RecipeRepo
import com.dasein.poryadok.logic.Cooking
import com.dasein.poryadok.logic.Macros
import com.dasein.poryadok.logic.MealType
import com.dasein.poryadok.logic.Nutrition
import com.dasein.poryadok.logic.NutritionPlan
import com.dasein.poryadok.ui.common.favoritePulse
import com.dasein.poryadok.ui.common.AppIcon
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.Ic
import com.dasein.poryadok.ui.common.NumberField
import com.dasein.poryadok.ui.common.Pill
import com.dasein.poryadok.ui.common.TextInput
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.io
import com.dasein.poryadok.ui.common.num
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.common.rememberImage
import com.dasein.poryadok.ui.health.input
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlin.math.roundToInt

/** Все рецепты с ингредиентами и КБЖУ на порцию — одним объектом для экранов. */
data class RecipeBook(
    val loaded: Boolean,
    /** Все рецепты, кроме архивных, — для каталога, подбора и поиска. */
    val recipes: List<Recipe>,
    val ingredients: Map<Long, List<RecipeIngredient>>,
    val perServing: Map<Long, Macros>,
    val archived: List<Recipe> = emptyList(),
) {
    fun macros(id: Long?): Macros = perServing[id] ?: Macros()
    fun byId(id: Long?): Recipe? = recipes.firstOrNull { it.id == id } ?: archived.firstOrNull { it.id == id }
}

/**
 * Последняя загруженная книга рецептов. Экран, на который вернулись (из карточки блюда назад), сразу получает
 * готовые данные, а не пустой список на время загрузки из базы: иначе список на мгновение пуст — номер страницы
 * и место прокрутки не на что восстановить, и каталог сбрасывается на первую страницу.
 */
private object RecipeBookCache {
    var recipes: List<Recipe>? = null
    var ingredients: List<RecipeIngredient>? = null
    var book: RecipeBook? = null
}

@Composable
fun rememberRecipeBook(): RecipeBook {
    val recipes by observe(RecipeBookCache.recipes) { Graph.extra.recipes() }
    val ingredients by observe(RecipeBookCache.ingredients) { Graph.extra.ingredients() }
    return remember(recipes, ingredients) {
        val cached = RecipeBookCache.book
        if (cached != null && recipes === RecipeBookCache.recipes && ingredients === RecipeBookCache.ingredients) return@remember cached
        val grouped = ingredients.orEmpty().groupBy { it.recipeId }
        val list = recipes.orEmpty()
        // Готово, когда пришли и рецепты, и продукты: фильтры «Мясо», «Белок», «Из холодильника» смотрят на продукты.
        RecipeBook(
            recipes != null && ingredients != null, list.filter { !it.archived }, grouped,
            list.associate { it.id to RecipeRepo.macros(grouped[it.id].orEmpty(), it) }, list.filter { it.archived },
        ).also { if (it.loaded) { RecipeBookCache.recipes = recipes; RecipeBookCache.ingredients = ingredients; RecipeBookCache.book = it } }
    }
}

/** Цель по калориям из калькулятора в разделе «Здоровье». */
@Composable
fun rememberNutritionPlan(): NutritionPlan {
    val profile by observe(null) { Graph.dao.profile() }
    val weights by observe(emptyList()) { Graph.dao.weights() }
    val p = profile ?: BodyProfile()
    return remember(p, weights) { Nutrition.plan(p.input(weights.lastOrNull()?.kg ?: p.startWeight)) }
}

fun categoryIcon(cat: String): String = when (cat) {
    "Завтраки" -> "food/08"
    "Обеды" -> "food/10"
    "Ужины" -> "food/09"
    "Перекусы" -> "food/11"
    "Кухни мира" -> "dish/caucasus/14"
    "Супы" -> "dish/healthy/18"
    "Салаты" -> "food/12"
    "Гарниры" -> "food/03"
    "Десерты" -> "fest/30"
    "Напитки" -> "sleep/08"
    "Выпечка" -> "fest/00"
    "Заготовки" -> "food/30"
    else -> "food/02"
}

fun kcal(v: Double) = "${v.roundToInt()} ккал"
fun g(v: Double) = "${Cooking.amount(v)} г"
fun minutes(m: Int) = if (m >= 60) "${m / 60} ч ${if (m % 60 > 0) "${m % 60} мин" else ""}".trim() else "$m мин"
fun Recipe.totalMin() = prepMin + cookMin
fun Recipe.tagList() = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }

@Composable
fun RecipeThumb(r: Recipe, size: Dp) {
    if (r.photo.startsWith("dish/") || r.photo.startsWith("u:")) {
        // Удержание иконки здесь не включает общую замену картинки: одна иллюстрация бывает у многих рецептов,
        // и замена меняла бы её у всех. Своя иконка рецепта меняется через «Сменить иконку» — только у него.
        androidx.compose.runtime.CompositionLocalProvider(com.dasein.poryadok.ui.common.LocalIconEditable provides false) {
            Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                Glyph(r.photo, size * .92f, badge = false)
            }
        }
        return
    }
    val img by rememberImage(r.photo.takeIf { it.isNotBlank() }, 400)
    val bmp = img
    if (bmp != null && RecipeIcons.isIcon(r.photo)) {
        // Своя иконка с прозрачным фоном — как иконки из набора: целиком, без подложки.
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Image(bmp, null, Modifier.size(size * .92f), contentScale = ContentScale.Fit)
        }
    } else if (bmp != null) {
        Image(bmp, null, Modifier.size(size).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
    } else if (r.photo.isBlank()) {
        // Без картинки — иконка блюда нового стиля по названию (или похожего блюда).
        val key = remember(r.name, r.category) { DishIcons.match(r.name, r.category) }
        androidx.compose.runtime.CompositionLocalProvider(com.dasein.poryadok.ui.common.LocalIconEditable provides false) {
            Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                Glyph(key, if (key.startsWith("dish/")) size * .92f else size * .55f, badge = false)
            }
        }
    } else {
        Box(
            Modifier.size(size),
            contentAlignment = Alignment.Center,
        ) { Glyph(categoryIcon(r.category), size * .55f, badge = false) }
    }
}

/** One layout for the saved recipe and the editor's live preview. */
@Composable
internal fun RecipeSummary(r: Recipe, m: Macros, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    val extra = LocalExtra.current
    Row(modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RecipeThumb(r, 88.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 6.dp)) {
            val time = if (r.totalMin() > 0) "  ·  ${minutes(r.totalMin())}" else ""
            Text(r.category + time, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary)
            Text(r.name.ifBlank { "Без названия" }, fontSize = 17.sp, lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 4.dp))
            val portion = if (r.portionGrams > 0) g(r.portionGrams) else "порцию"
            Text(if (m.kcal > 0) "${kcal(m.kcal)} на $portion" else "${r.servings} порц.",
                fontSize = 13.sp, lineHeight = 17.sp, color = extra.dim)
        }
        actions()
    }
    androidx.compose.material3.HorizontalDivider(color = extra.line)
}

@Composable
fun RecipeCard(r: Recipe, m: Macros, onClick: () -> Unit, onFavorite: () -> Unit, onLongClick: (() -> Unit)? = null, onArchive: (() -> Unit)? = null) {
    val interaction = remember { MutableInteractionSource() }
    RecipeSummary(r, m, Modifier.clip(RoundedCornerShape(12.dp)).pressFeedback(interaction, .984f)
        .combinedClickable(interactionSource = interaction, indication = LocalIndication.current,
            onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Действия с рецептом")) {
        Column {
            androidx.compose.material3.IconButton(onClick = onFavorite, modifier = Modifier.favoritePulse(r.favorite)
                .semantics { contentDescription = if (r.favorite) "Убрать из избранного" else "В избранное" }) {
                AppIcon(Ic.heart, 22.dp, badge = false, dimmed = !r.favorite)
            }
            if (onArchive != null) androidx.compose.material3.IconButton(onClick = onArchive,
                modifier = Modifier.semantics { contentDescription = if (r.archived) "Вернуть из архива" else "В архив" }) {
                AppIcon(Ic.archive, 19.dp, badge = false, dimmed = !r.archived)
            }
        }
    }
}

/** Фильтры, которые можно комбинировать с поиском и категориями. */
enum class SmartFilter(val label: String) {
    KCAL500("до 500 ккал"),
    PROTEIN30("от 30 г белка"),
    FAST20("до 20 мин"),
    LOWCAL("низкокалорийные"),
    HIGHPROTEIN("высокобелковые"),
    NO_COOK("без готовки"),
}

fun matches(f: SmartFilter, r: Recipe, m: Macros): Boolean = when (f) {
    SmartFilter.KCAL500 -> m.kcal <= 500
    SmartFilter.PROTEIN30 -> m.protein >= 30
    SmartFilter.FAST20 -> r.totalMin() <= 20
    SmartFilter.LOWCAL -> m.kcal <= 300
    SmartFilter.HIGHPROTEIN -> m.protein >= 25 || "высокобелков" in r.tags.lowercase()
    SmartFilter.NO_COOK -> r.cookMin == 0
}

fun searchMatch(q: String, r: Recipe, ing: List<RecipeIngredient>): Boolean = searchMatch(com.dasein.poryadok.logic.TextQuery.parse(q), r, ing)

/** Поиск по названию, категории, тегам, приёмам пищи и ингредиентам; поддерживает "фразы", -исключения и «или». */
fun searchMatch(q: com.dasein.poryadok.logic.TextQuery.Query, r: Recipe, ing: List<RecipeIngredient>): Boolean {
    if (q.isEmpty) return true
    val hay = buildString {
        append(r.name); append(' '); append(r.category); append(' '); append(r.tags); append(' ')
        MealType.parse(r.meals).forEach { append(MealType.name(it)); append(' ') }
        ing.forEach { append(it.name); append(' ') }
    }
    return com.dasein.poryadok.logic.TextQuery.matches(hay, q)
}

/** Выбор рецепта из базы с поиском — для меню, шаблонов и повторов. */
@Composable
fun RecipePickerDialog(book: RecipeBook, title: String = "Выберите блюдо", mealHint: Int? = null, onDismiss: () -> Unit, onPick: (Recipe, Double) -> Unit) {
    var q by remember { mutableStateOf("") }
    var onlyMeal by remember { mutableStateOf(mealHint != null) }
    var servings by remember { mutableStateOf("1") }
    val extra = LocalExtra.current
    val list = book.recipes.filter { r ->
        searchMatch(q, r, book.ingredients[r.id].orEmpty()) && (!onlyMeal || mealHint == null || mealHint in MealType.parse(r.meals))
    }.sortedWith(compareByDescending<Recipe> { it.favorite }.thenBy { it.name })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                com.dasein.poryadok.ui.common.OrbitSearch(q, { q = it }, "Поиск: название, продукт, тег")
                Gap(6.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (mealHint != null) Pill("Для: ${MealType.name(mealHint).lowercase()}", onlyMeal) { onlyMeal = !onlyMeal }
                    Box(Modifier.weight(1f))
                    NumberField(servings, { servings = it }, "Порций", Modifier.width(110.dp))
                }
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(list, key = { it.id }) { r ->
                        val m = book.macros(r.id)
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .clickable { onPick(r, servings.num()?.takeIf { it > 0 } ?: 1.0); onDismiss() }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RecipeThumb(r, 36.dp)
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(r.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${kcal(m.kcal)} · Б ${m.protein.roundToInt()} г · ${minutes(r.totalMin())}", fontSize = 12.sp, color = extra.dim)
                            }
                        }
                    }
                    if (list.isEmpty()) item { Text(btnLabel("Ничего не нашлось"), color = extra.dim, modifier = Modifier.padding(12.dp)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(btnLabel("Закрыть")) } },
    )
}

/** Выбор приёмов пищи (несколько). */
@Composable
fun MealTypeChips(selected: Set<Int>, onChange: (Set<Int>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MealType.order.forEach { m ->
            Pill(MealType.name(m), m in selected) { onChange(if (m in selected) selected - m else selected + m) }
        }
    }
}

@Composable
fun MacroLine(m: Macros, modifier: Modifier = Modifier, showFiber: Boolean = false) {
    val extra = LocalExtra.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOfNotNull(
            "Ккал" to m.kcal.roundToInt().toString(),
            "Белки" to g(m.protein),
            "Жиры" to g(m.fat),
            "Углеводы" to g(m.carbs),
            if (showFiber) "Клетчатка" to g(m.fiber) else null,
        ).forEach { (label, v) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(v, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(label, fontSize = 11.sp, color = extra.dim)
            }
        }
    }
}


@Composable
fun ScrollColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.verticalScroll(rememberScrollState())) { content() }
}


/**
 * «Сменить иконку» одного рецепта: своё фото (с кадрированием) или иллюстрация из набора.
 * Сохраняется в самом рецепте — у других рецептов иконки не меняются.
 */
@Composable
fun RecipeIconDialog(r: Recipe, onDismiss: () -> Unit) {
    var pickIllustration by remember { mutableStateOf(false) }
    // PNG — чтобы у картинок с прозрачным фоном он и остался прозрачным (в JPEG он становился белым).
    val pickPhoto = com.dasein.poryadok.ui.common.rememberImagePickerWithCrop(1f, "recipes", png = true) { path ->
        io {
            val out = RecipeIcons.finish(path)
            com.dasein.poryadok.Graph.extra.upsertRecipe(r.copy(photo = out))
            RecipeIcons.addToFolder(out)
        }
        onDismiss()
    }
    // Горизонтальная обложка сверху карточки блюда.
    val pickCover = com.dasein.poryadok.ui.common.rememberImagePickerWithCrop(16f / 9f, "recipes", outW = 1600) { path ->
        io { com.dasein.poryadok.Graph.extra.upsertRecipe(r.copy(cover = path)) }
        onDismiss()
    }
    if (pickIllustration) {
        com.dasein.poryadok.ui.common.GlyphPickerDialog(r.photo, { pickIllustration = false; onDismiss() }, dishes = true) { key ->
            io { com.dasein.poryadok.Graph.extra.upsertRecipe(r.copy(photo = key)) }
            pickIllustration = false; onDismiss()
        }
        return
    }
    com.dasein.poryadok.ui.common.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(btnLabel("Иконка и обложка")) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RecipeThumb(r, 56.dp)
                    Text("  Меняется только у «${r.name}».", fontSize = 13.sp, color = LocalExtra.current.dim)
                }
                com.dasein.poryadok.ui.common.Gap(12.dp)
                com.dasein.poryadok.ui.common.OutlinedButton(onClick = { pickPhoto() }, Modifier.fillMaxWidth()) { Text(btnLabel("Своё фото или иконка")) }
                com.dasein.poryadok.ui.common.OutlinedButton(onClick = { pickIllustration = true }, Modifier.fillMaxWidth()) { Text(btnLabel("Иллюстрация из набора")) }
                com.dasein.poryadok.ui.common.OutlinedButton(onClick = { pickCover() }, Modifier.fillMaxWidth()) {
                    Text(btnLabel(if (r.cover.isBlank()) "Обложка сверху карточки" else "Заменить обложку"))
                }
                if (r.cover.isNotBlank()) com.dasein.poryadok.ui.common.TextButton(onClick = {
                    io { com.dasein.poryadok.Graph.extra.upsertRecipe(r.copy(cover = "")) }; onDismiss()
                }, Modifier.fillMaxWidth()) { Text(btnLabel("Убрать обложку")) }
            }
        },
        confirmButton = { com.dasein.poryadok.ui.common.TextButton(onClick = onDismiss) { Text(btnLabel("Закрыть")) } },
    )
}
