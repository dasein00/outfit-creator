@file:OptIn(ExperimentalLayoutApi::class)

package com.dasein.poryadok.ui.health

import com.dasein.poryadok.ui.common.swipeTabs
import com.dasein.poryadok.ui.common.tabSlide
import com.dasein.poryadok.ui.common.swipeTabsOf
import com.dasein.poryadok.ui.common.HowTo
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.Hint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.ui.text.style.TextOverflow
import com.dasein.poryadok.ui.recipes.rememberRecipeBook
import com.dasein.poryadok.data.toIngr
import com.dasein.poryadok.logic.Plate
import com.dasein.poryadok.logic.Macros
import com.dasein.poryadok.ui.common.Glyphs
import com.dasein.poryadok.ui.common.Glyph
import com.dasein.poryadok.ui.common.Ic
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import com.dasein.poryadok.ui.common.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.dasein.poryadok.ui.common.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.BodyProfile
import com.dasein.poryadok.data.DayLog
import com.dasein.poryadok.data.FoodEntry
import com.dasein.poryadok.data.Measurement
import com.dasein.poryadok.data.ProgressPhoto
import com.dasein.poryadok.data.WeightEntry
import com.dasein.poryadok.data.Workout
import com.dasein.poryadok.logic.ACTIVITY_LEVELS
import com.dasein.poryadok.logic.BodyInput
import com.dasein.poryadok.logic.CalorieGoal
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.Intensity
import com.dasein.poryadok.logic.Nutrition
import com.dasein.poryadok.logic.NutritionPlan
import com.dasein.poryadok.data.PlanStatus
import com.dasein.poryadok.data.RecipeRepo
import com.dasein.poryadok.logic.MealType
import com.dasein.poryadok.ui.Routes
import com.dasein.poryadok.logic.plural
import com.dasein.poryadok.ui.common.Bar
import com.dasein.poryadok.ui.common.BarChart
import com.dasein.poryadok.ui.common.ConfirmDialog
import com.dasein.poryadok.ui.common.DatePickDialog
import com.dasein.poryadok.ui.common.Empty
import com.dasein.poryadok.ui.common.FieldButton
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.Images
import com.dasein.poryadok.ui.common.LineChart
import com.dasein.poryadok.ui.common.chartNumber
import com.dasein.poryadok.ui.common.NumberField
import com.dasein.poryadok.ui.common.Pill
import com.dasein.poryadok.ui.common.ProgressRing
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.SectionTitle
import com.dasein.poryadok.ui.common.Segments
import com.dasein.poryadok.ui.common.Series
import com.dasein.poryadok.ui.common.Stat
import com.dasein.poryadok.ui.common.TextInput
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.io
import com.dasein.poryadok.ui.common.num
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.common.plain
import com.dasein.poryadok.ui.common.rememberImage
import com.dasein.poryadok.ui.theme.LocalExtra
import com.dasein.poryadok.ui.theme.Palette
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Названия приёмов пищи по индексу записи; порядок в течение дня — MealType.order. */
val MEALS = MealType.names
val WORKOUT_TYPES: List<String> = Glyphs.WORKOUTS.keys.toList()

fun BodyProfile.input(weight: Double) = BodyInput(
    male, heightCm, age, weight, activity,
    runCatching { CalorieGoal.valueOf(goal) }.getOrDefault(CalorieGoal.DEFICIT),
    runCatching { Intensity.valueOf(intensity) }.getOrDefault(Intensity.STANDARD),
    proteinPerKg, fatPerKg,
)

@Composable
fun HealthScreen(nav: NavHostController, initialTab: Int) {
    var tab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    val dao = Graph.dao
    val profileOrNull by observe(null) { dao.profile() }
    val weights by observe(emptyList()) { dao.weights() }
    LaunchedEffect(initialTab) { if (initialTab == 3) nav.navigate(com.dasein.poryadok.ui.Routes.training(4)) }
    LaunchedEffect(profileOrNull) {
        if (profileOrNull == null && dao.profileNow() == null) dao.upsertProfile(BodyProfile(startDay = Dates.weekStart(Dates.today())))
    }
    val profile = profileOrNull ?: BodyProfile()
    val current = weights.lastOrNull()?.kg ?: profile.startWeight
    val plan = Nutrition.plan(profile.input(current))
    Screen(title = "Здоровье и тело", onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).swipeTabsOf(listOf(0, 1, 2, 5), tab) { tab = it }) {
            // Калькулятор КБЖУ убран из вкладок; норма калорий по-прежнему считается по «Замерам».
            if (tab == 4) tab = 0
            // «Тренировки» переехали в раздел «Тренировки» → «Журнал»; старые ссылки ведут туда.
            if (tab == 3) tab = 1
            val tabs = listOf(0 to "Питание", 1 to "Вес", 2 to "Замеры", 5 to "Прогресс")
            ScrollableTabRow(selectedTabIndex = tabs.indexOfFirst { it.first == tab }.coerceAtLeast(0), edgePadding = 12.dp, containerColor = MaterialTheme.colorScheme.background) {
                tabs.forEach { (i, t) -> Tab(tab == i, onClick = { tab = i }, text = { Text(t) }) }
            }
            Column(Modifier.tabSlide(tabs.indexOfFirst { it.first == tab }).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                if (profileOrNull == null) Text(btnLabel("Загрузка…"), Modifier.padding(16.dp), color = LocalExtra.current.dim)
                else when (tab) {
                    0 -> FoodTab(nav, plan, profile)
                    1 -> BodyTab(nav, profile, weights)
                    2 -> MeasureTab(nav, profileOrNull, current, plan)
                    3 -> WorkoutTab(nav)
                    4 -> CalcTab(profile, current, plan) { tab = 2 }
                    5 -> ProgressTab(weights)
                }
                if (profileOrNull != null) HowTo(listOf("food", "weight", "measure", "workout_tab", "calc", "progress")[tab])
                Gap(80.dp)
            }
        }
    }
}

@Composable
private fun CalcTab(p: BodyProfile, current: Double, plan: NutritionPlan, onEditParams: () -> Unit) {
    val extra = LocalExtra.current
    fun upd(b: BodyProfile) = io { Graph.dao.upsertProfile(b) }
    var start by remember(p.id) { mutableStateOf(p.startWeight.plain()) }
    var change by remember(p.id) { mutableStateOf(p.changeKg.plain()) }
    var protein by remember(p.id) { mutableStateOf(p.proteinPerKg.plain()) }
    var fat by remember(p.id) { mutableStateOf(p.fatPerKg.plain()) }
    var water by remember(p.id) { mutableStateOf(p.waterGoalMl.toString()) }
    var steps by remember(p.id) { mutableStateOf(p.stepsGoal.toString()) }

    Gap(8.dp)
    Tile(onClick = onEditParams) {
        Text("${if (p.male) "Мужчина" else "Женщина"}, ${p.age} лет, рост ${p.heightCm.plain()} см", fontWeight = FontWeight.SemiBold)
        Text(ACTIVITY_LEVELS.firstOrNull { it.first == p.activity }?.second ?: "активность ×${p.activity}", fontSize = 13.sp, color = extra.dim)
        Text(btnLabel("Изменить во вкладке «Замеры» →"), fontSize = 13.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
    }
    Gap(8.dp)
    NumberField(start, { start = it; it.num()?.let { v -> upd(p.copy(startWeight = v)) } }, "Стартовый вес", suffix = "кг")
    Text("Текущий вес: ${"%.1f".format(current)} кг (из последнего взвешивания)", fontSize = 12.sp, color = extra.dim)
    SectionTitle("Цель по калориям")
    Segments(CalorieGoal.entries.map { it.name to it.label }, p.goal, { upd(p.copy(goal = it)) })
    Gap(8.dp)
    Segments(Intensity.entries.map { it.name to it.label }, p.intensity, { upd(p.copy(intensity = it)) })
    Gap(8.dp)
    NumberField(change, { change = it; it.num()?.let { v -> upd(p.copy(changeKg = v)) } }, "Изменить за 3 месяца", suffix = "кг")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        NumberField(protein, { protein = it; it.num()?.let { v -> upd(p.copy(proteinPerKg = v)) } }, "Белок", Modifier.weight(1f), "г/кг")
        NumberField(fat, { fat = it; it.num()?.let { v -> upd(p.copy(fatPerKg = v)) } }, "Жир", Modifier.weight(1f), "г/кг")
    }
    Hint("calc_macros", "Белок: 1.6 минимум · 1.8 стандарт на дефиците · 2.0–2.2 при силовых. Жир: 0.7–1.0 г/кг.", title = "Как считаются белки, жиры и углеводы")

    SectionTitle("Ваша норма")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat("${plan.bmr.roundToInt()}", "базовый обмен", Modifier.weight(1f))
        Stat("${plan.tdee.roundToInt()}", "расход в день", Modifier.weight(1f))
        Stat("${plan.targetKcal}", "цель, ккал", Modifier.weight(1f), MaterialTheme.colorScheme.primary)
    }
    Gap(8.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat("${plan.proteinG} г", "белки", Modifier.weight(1f))
        Stat("${plan.fatG} г", "жиры", Modifier.weight(1f))
        Stat("${plan.carbsG} г", "углеводы", Modifier.weight(1f))
    }
    Gap(8.dp)
    Tile {
        val d = plan.deltaKcal.roundToInt()
        Text(
            if (d == 0) "Поддержание веса: едим на уровне расхода."
            else "${if (d < 0) "Дефицит" else "Профицит"} ${kotlin.math.abs(d)} ккал в день. " +
                "Реалистично за 3 месяца: ≈ ${"%.1f".format(plan.realisticKgPer12Weeks)} кг.",
        )
        Hint("calc_note", "У всех по-разному — ориентируйтесь на самочувствие и реальные замеры, а не только на цифры.", title = "Важно")
    }
    SectionTitle("Другие цели")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField(water, { water = it; it.toIntOrNull()?.let { v -> upd(p.copy(waterGoalMl = v)) } }, "Вода", Modifier.weight(1f), "мл", decimal = false)
        NumberField(steps, { steps = it; it.toIntOrNull()?.let { v -> upd(p.copy(stepsGoal = v)) } }, "Шаги", Modifier.weight(1f), decimal = false)
    }
    TextButton(onClick = { water = Nutrition.waterGoalMl(current).toString(); upd(p.copy(waterGoalMl = Nutrition.waterGoalMl(current))) }) {
        Text(btnLabel("Рассчитать воду по весу (30 мл/кг)"))
    }
}

@Composable
private fun FoodTab(nav: NavHostController, plan: NutritionPlan, profile: BodyProfile) {
    val dao = Graph.dao
    val extra = LocalExtra.current
    var day by rememberSaveable { mutableStateOf(Dates.today()) }
    val food by observe(emptyList()) { dao.food() }
    val dayLogs by observe(emptyList()) { dao.dayLogs() }
    var edit by remember { mutableStateOf<FoodEntry?>(null) }
    val entries = food.filter { it.day == day }
    val kcal = entries.sumOf { it.kcal }
    val p = entries.sumOf { it.protein }
    val f = entries.sumOf { it.fat }
    val c = entries.sumOf { it.carbs }
    val pct = if (plan.targetKcal > 0) kcal * 100 / plan.targetKcal else 0
    val levelColor = when (Nutrition.level(pct)) { Nutrition.Level.OK -> extra.ok; Nutrition.Level.WARN -> extra.warn; Nutrition.Level.BAD -> extra.danger }
    val log = dayLogs.firstOrNull { it.day == day } ?: DayLog(day)

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { day-- }) { Icon(Icons.Default.ChevronLeft, "Раньше") }
        Text("${Dates.weekdayShort(day)}, ${Dates.label(day)}", Modifier.weight(1f), textAlign = TextAlign.Center)
        IconButton(onClick = { if (day < Dates.today()) day++ }) { Icon(Icons.Default.ChevronRight, "Позже") }
    }
    Tile {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(kcal / plan.targetKcal.coerceAtLeast(1).toFloat(), levelColor, size = 96.dp, stroke = 9.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$kcal", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    Text("из ${plan.targetKcal}", fontSize = 11.sp, color = extra.dim)
                }
            }
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                MacroBar("Белки", p, plan.proteinG, Palette.item(2))
                MacroBar("Жиры", f, plan.fatG, Palette.item(0))
                MacroBar("Углеводы", c, plan.carbsG, Palette.item(1))
            }
        }
        Text(
            when (Nutrition.level(pct)) {
                Nutrition.Level.OK -> "$pct% от плана — в норме"
                Nutrition.Level.WARN -> "$pct% от плана — " + if (pct < 100) "небольшой недобор" else "немного больше плана"
                Nutrition.Level.BAD -> "$pct% от плана — " + if (pct < 100) "сильно недоели" else "переели"
            },
            fontSize = 13.sp, color = levelColor, modifier = Modifier.padding(top = 8.dp),
        )
    }
    val planAll by observe(emptyList()) { Graph.extra.plan() }
    val planned = planAll.filter { it.day == day && it.status == PlanStatus.PLANNED }
    if (planned.isNotEmpty()) {
        Text(
            "В меню ещё ${planned.size} ${plural(planned.size, "блюдо", "блюда", "блюд")} на ${planned.sumOf { it.kcal * it.servings }.roundToInt()} ккал — отметьте «Съедено», и они перейдут в факт.",
            fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 8.dp),
        )
    }
    TextButton(onClick = { nav.navigate(Routes.recipes(1)) }) { Text(btnLabel("Меню и рецепты →")) }
    MealType.order.forEach { mi ->
        val meal = MEALS[mi]
        val list = entries.filter { it.meal == mi }
        val plannedHere = planned.filter { it.meal == mi }
        if (list.isEmpty() && plannedHere.isEmpty() && mi in listOf(MealType.BRUNCH, MealType.AFTERNOON)) return@forEach
        SectionTitle("$meal  ${list.sumOf { it.kcal }} ккал", action = "+ Добавить") { edit = FoodEntry(day = day, meal = mi, name = "") }
        plannedHere.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.title, color = extra.dim)
                    Text("по плану · ${(p.kcal * p.servings).roundToInt()} ккал", fontSize = 11.sp, color = extra.dim)
                }
                TextButton(onClick = { io { RecipeRepo.markEaten(p) } }) { Text(btnLabel("Съедено")) }
            }
        }
        list.forEach { e ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { edit = e }.padding(vertical = 6.dp, horizontal = 4.dp),
            ) {
                Text(e.name, Modifier.weight(1f))
                Text("${e.kcal} ккал", color = extra.dim, fontSize = 13.sp)
            }
        }
    }
    SectionTitle("Шаги и активность")
    var stepsText by remember(day, log.steps) { mutableStateOf(if (log.steps > 0) log.steps.toString() else "") }
    var act by remember(day, log.activity) { mutableStateOf(log.activity) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField(stepsText, { stepsText = it; io { dao.upsertDayLog(log.copy(steps = it.toIntOrNull() ?: 0)) } }, "Шаги", Modifier.weight(1f), decimal = false)
        TextInput(act, { act = it; io { dao.upsertDayLog(log.copy(activity = it)) } }, "Доп. активность", Modifier.weight(1.4f))
    }
    if (log.steps > 0) Bar(log.steps / profile.stepsGoal.coerceAtLeast(1).toFloat(), extra.ok, Modifier.padding(top = 8.dp))

    edit?.let { FoodDialog(it, food) { edit = null } }
}

@Composable
private fun MacroBar(label: String, v: Double, target: Int, color: androidx.compose.ui.graphics.Color) {
    Row { Text(label, Modifier.weight(1f), fontSize = 12.sp); Text("${v.roundToInt()}/$target г", fontSize = 12.sp, color = LocalExtra.current.dim) }
    Bar((v / target.coerceAtLeast(1)).toFloat(), color, Modifier.padding(top = 2.dp, bottom = 6.dp), height = 6.dp)
}

@Composable
private fun FoodDialog(e0: FoodEntry, history: List<FoodEntry>, onDismiss: () -> Unit) {
    var e by remember { mutableStateOf(e0) }
    var kcal by remember { mutableStateOf(if (e0.kcal > 0) e0.kcal.toString() else "") }
    var p by remember { mutableStateOf(if (e0.protein > 0) e0.protein.plain() else "") }
    var f by remember { mutableStateOf(if (e0.fat > 0) e0.fat.plain() else "") }
    var c by remember { mutableStateOf(if (e0.carbs > 0) e0.carbs.plain() else "") }
    val frequent = remember(history) { history.groupBy { it.name.lowercase() }.values.sortedByDescending { it.size }.map { it.first() }.take(12) }
    val book = rememberRecipeBook()
    val products by observe(emptyList()) { Graph.extra.products() }
    var per100 by remember { mutableStateOf<Macros?>(null) }
    var picked by remember { mutableStateOf("") }
    var grams by remember { mutableStateOf("") }
    var plate by remember { mutableStateOf(0) }
    val q = e.name.trim()
    val suggestions = remember(q, book, products) {
        if (q.length < 2 || q == picked) emptyList() else {
            val w = q.lowercase().replace('ё', 'е')
            fun hit(n: String) = n.lowercase().replace('ё', 'е').contains(w)
            book.recipes.filter { hit(it.name) }.take(5).mapNotNull { r ->
                Plate.per100(book.ingredients[r.id].orEmpty().map { it.toIngr() })?.let { Triple(r.name, it, Plate.recipeGrams(r.category)) to r.photo }
            } + products.filter { hit(it.name) }.take(5).map { pr ->
                Triple(pr.name, Macros(pr.kcal, pr.protein, pr.fat, pr.carbs, pr.fiber), Plate.productGrams(pr.category)) to ""
            }
        }
    }
    LaunchedEffect(per100, grams, plate) {
        val m = per100 ?: return@LaunchedEffect
        val g = grams.num()?.takeIf { it > 0 } ?: plate.toDouble()
        val k = m * (g / 100.0)
        kcal = k.kcal.roundToInt().toString(); p = k.protein.plain1(); f = k.fat.plain1(); c = k.carbs.plain1()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(MEALS[e.meal]) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TextInput(e.name, { e = e.copy(name = it); if (it.trim() != picked) { per100 = null; picked = "" } }, "Что съели: блюдо, рецепт, продукт")
                if (suggestions.isNotEmpty()) Column(
                    Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(12.dp)).background(LocalExtra.current.cardHigh),
                ) {
                    suggestions.forEach { (t, photo) ->
                        val (name, m, g) = t
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                picked = name; e = e.copy(name = name); per100 = m; plate = g; grams = ""
                            }.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (photo.startsWith("dish/")) Glyph(photo, 28.dp, badge = false) else Glyph(if (photo.isEmpty() && book.recipes.none { it.name == name }) "food/12" else "food/00", 22.dp)
                            Column(Modifier.padding(start = 8.dp).weight(1f)) {
                                Text(name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${m.kcal.roundToInt()} ккал / 100 г · тарелка ≈ $g г", fontSize = 11.sp, color = LocalExtra.current.dim)
                            }
                        }
                    }
                }
                if (per100 != null) {
                    Gap(6.dp)
                    NumberField(grams, { grams = it }, "Граммовка (пусто — тарелка ≈ $plate г)", suffix = "г", decimal = false)
                    Hint("food_plate", "Без граммовки считается порция на обычной гарвардской тарелке: ½ — овощи, ¼ — белок, ¼ — гарнир.", title = "Если не указать граммы")
                }
                if (e0.id == 0L && frequent.isNotEmpty()) {
                    Text(btnLabel("Часто едите:"), fontSize = 12.sp, color = LocalExtra.current.dim, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        frequent.forEach { fr ->
                            Pill(fr.name, false) {
                                e = e.copy(name = fr.name)
                                kcal = fr.kcal.toString(); p = fr.protein.plain(); f = fr.fat.plain(); c = fr.carbs.plain()
                            }
                        }
                    }
                }
                Gap(8.dp)
                NumberField(kcal, { kcal = it }, "Калории", suffix = "ккал", decimal = false)
                Gap(8.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumberField(p, { p = it }, "Б", Modifier.weight(1f))
                    NumberField(f, { f = it }, "Ж", Modifier.weight(1f))
                    NumberField(c, { c = it }, "У", Modifier.weight(1f))
                }
                if (kcal.isBlank() && (p.num() != null || f.num() != null || c.num() != null)) {
                    val est = ((p.num() ?: 0.0) * 4 + (f.num() ?: 0.0) * 9 + (c.num() ?: 0.0) * 4).roundToInt()
                    TextButton(onClick = { kcal = est.toString() }) { Text("Посчитать по БЖУ: $est ккал") }
                }
                Gap(8.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MealType.order.forEach { i -> Pill(MEALS[i], e.meal == i) { e = e.copy(meal = i) } }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (e.name.isNotBlank()) {
                    val g = grams.num()?.takeIf { it > 0 }?.roundToInt() ?: plate
                    val cur = e.copy(
                        name = if (per100 != null) "${e.name.trim()} · $g г" else e.name.trim(), kcal = kcal.toIntOrNull() ?: 0,
                        protein = p.num() ?: 0.0, fat = f.num() ?: 0.0, carbs = c.num() ?: 0.0,
                    )
                    io { Graph.dao.upsertFood(cur) }
                }
                onDismiss()
            }) { Text(btnLabel("Сохранить")) }
        },
        dismissButton = {
            com.dasein.poryadok.ui.common.ButtonsRow {
                if (e0.id != 0L) TextButton(onClick = { io { Graph.dao.deleteFood(e0) }; onDismiss() }) { Text(btnLabel("Удалить"), color = LocalExtra.current.danger) }
                TextButton(onClick = onDismiss) { Text(btnLabel("Отмена")) }
            }
        },
    )
}


private fun Double.plain1() = ((this * 10).roundToInt() / 10.0).plain()

private val MEASURE_FIELDS = listOf(
    "head" to "Голова",
    "neck" to "Шея",
    "shoulder" to "Плечо",
    "chest" to "Грудь",
    "waist" to "Талия",
    "hips" to "Бёдра",
    "leftArm" to "Л. рука",
    "rightArm" to "Пр. рука",
    "leftThigh" to "Л. бедро",
    "rightThigh" to "Пр. бедро",
    "leftCalf" to "Л. голень",
    "rightCalf" to "Пр. голень",
    "belly" to "Низ живота",
    "arm" to "Бицепс",
)

private fun Measurement.get(k: String): Double? = when (k) {
    "head" -> head
    "neck" -> neck
    "shoulder" -> shoulder
    "chest" -> chest
    "waist" -> waist
    "hips" -> hips
    "leftArm" -> leftArm
    "rightArm" -> rightArm
    "leftThigh" -> leftThigh
    "rightThigh" -> rightThigh
    "leftCalf" -> leftCalf
    "rightCalf" -> rightCalf
    "belly" -> belly
    "arm" -> arm
    else -> null
}

private fun measurement(day: Long, v: Map<String, Double?>) = Measurement(
    day = day,
    head = v["head"],
    neck = v["neck"],
    shoulder = v["shoulder"],
    chest = v["chest"],
    waist = v["waist"],
    hips = v["hips"],
    leftArm = v["leftArm"],
    rightArm = v["rightArm"],
    leftThigh = v["leftThigh"],
    rightThigh = v["rightThigh"],
    leftCalf = v["leftCalf"],
    rightCalf = v["rightCalf"],
    belly = v["belly"],
    arm = v["arm"],
)

/**
 * Все физические параметры на одной странице: пол, возраст, рост, активность и обхваты.
 * Сохраняются одной кнопкой — в общий профиль и в замер за сегодня; от них считаются калькулятор калорий, ИМТ и все индексы.
 */
@Composable
private fun BodyParamsForm(nav: NavHostController, p: BodyProfile, current: Double, plan: NutritionPlan, latest: Measurement?, todayM: Measurement?) {
    val extra = LocalExtra.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun s(v: Double?) = v?.plain() ?: ""
    var male by remember { mutableStateOf(p.male) }
    var age by remember { mutableStateOf(p.age.toString()) }
    var height by remember { mutableStateOf(p.heightCm.plain()) }
    var activity by remember { mutableStateOf(p.activity) }
    var activityOpen by remember { mutableStateOf(false) }
    val base = todayM ?: latest
    val girths = remember { MEASURE_FIELDS.associate { (k, _) -> k to mutableStateOf(s(base?.get(k))) } }
    val ageV = age.toIntOrNull()?.takeIf { it in 10..110 }
    val heightV = height.num()?.takeIf { it in 100.0..250.0 }
    val changed = male != p.male || ageV != p.age || heightV != p.heightCm || activity != p.activity ||
        MEASURE_FIELDS.any { (k, _) -> girths.getValue(k).value.num() != base?.get(k) }

    fun save() {
        if (ageV == null || heightV == null) {
            android.widget.Toast.makeText(ctx, "Проверьте возраст (10–110) и рост (100–250 см)", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (girths.values.any { it.value.isNotBlank() && it.value.num()?.let { n -> n in 10.0..300.0 } != true }) {
            android.widget.Toast.makeText(ctx, "Обхват должен быть от 10 до 300 см", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val v = girths.mapValues { it.value.value.num() }
        io {
            Graph.dao.upsertProfile(p.copy(male = male, age = ageV, heightCm = heightV, activity = activity))
            if (v.values.any { it != null }) {
                val today = Dates.today()
                Graph.dao.upsertMeasurement(measurement(today, v))
            }
        }
        android.widget.Toast.makeText(ctx, "Сохранено — все показатели пересчитаны", android.widget.Toast.LENGTH_SHORT).show()
    }

    Tile {
        Text(btnLabel("Мои параметры"), fontWeight = FontWeight.SemiBold)
        Text("Вводятся только здесь и используются везде: калькулятор калорий, ИМТ, талия/рост, процент жира, базовый обмен.", fontSize = 12.sp, color = extra.dim)
        Gap(8.dp)
        Segments(listOf(false to "Женщина", true to "Мужчина"), male, { male = it })
        Gap(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(age, { age = it }, "Возраст", Modifier.weight(1f), "лет", decimal = false)
            NumberField(height, { height = it }, "Рост", Modifier.weight(1f), "см")
        }
        Gap(8.dp)
        FieldButton("Активность", ACTIVITY_LEVELS.firstOrNull { it.first == activity }?.second ?: "×$activity", Modifier.fillMaxWidth()) { activityOpen = !activityOpen }
        if (activityOpen) ACTIVITY_LEVELS.forEach { (k, label) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { activity = k; activityOpen = false }
                    .background(if (activity == k) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                    .padding(10.dp),
            ) {
                Text("×$k", Modifier.size(width = 56.dp, height = 20.dp), color = extra.dim, fontSize = 13.sp)
                Text(label, fontSize = 14.sp)
            }
        }
        Text(btnLabel("Обхваты, см") + (base?.let { " · последние от ${Dates.label(it.day)}" } ?: ""), fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (side in 0..1) {
                if (side == 1) Image(
                    androidx.compose.ui.res.painterResource(com.dasein.poryadok.R.drawable.measure_body),
                    "Схема окружностей тела", Modifier.weight(0.8f).aspectRatio(0.29f),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MEASURE_FIELDS.take(12).chunked(2).forEach { pair ->
                        val (k, label) = pair[side]
                        NumberField(girths.getValue(k).value, { girths.getValue(k).value = it }, label, suffix = "см")
                    }
                }
            }
        }
        val waist = girths.getValue("waist").value.num()
        val hips = girths.getValue("hips").value.num()
        Text("Талия / бёдра · " + if (waist != null && waist > 0 && hips != null && hips > 0) "%.2f".format(waist / hips) else "—")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MEASURE_FIELDS.drop(12).forEach { (k, label) ->
                NumberField(girths.getValue(k).value, { girths.getValue(k).value = it }, label, Modifier.weight(1f), "см")
            }
        }
        Text("Вес ${"%.1f".format(current).replace('.', ',')} кг — из последнего взвешивания (вкладка «Вес»).", fontSize = 12.sp, color = extra.dim)
        Gap(8.dp)
        Button(onClick = { save() }, enabled = changed, modifier = Modifier.fillMaxWidth()) { Text(if (changed) "Сохранить" else "Сохранено") }
    }
    Gap(10.dp)
    val facts = com.dasein.poryadok.logic.BodyFacts(
        male = p.male, age = p.age, heightCm = p.heightCm, weightKg = current,
        waistCm = latest?.waist, hipCm = latest?.hips, neckCm = latest?.neck, activity = p.activity,
    )
    val b = com.dasein.poryadok.logic.BodyScience.bmi(current, p.heightCm)
    val (fat, method) = com.dasein.poryadok.logic.BodyScience.bestFat(facts)
    val bmiLabel = com.dasein.poryadok.logic.BodyScience.BMI_SCALE.let { it.labels[it.zone(b)] }
    Tile {
        Text(btnLabel("Рассчитано по сохранённым параметрам"), fontWeight = FontWeight.SemiBold)
        Gap(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("%.1f".format(b).replace('.', ','), "ИМТ · $bmiLabel", Modifier.weight(1f))
            if (latest?.waist != null) Stat("%.2f".format(latest.waist / p.heightCm).replace('.', ','), "талия / рост", Modifier.weight(1f))
            Stat("%.0f%%".format(fat), "жир · $method", Modifier.weight(1f))
        }
        Gap(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("${plan.bmr.roundToInt()}", "базовый обмен", Modifier.weight(1f))
            Stat("${plan.tdee.roundToInt()}", "расход в день", Modifier.weight(1f))
            Stat("${plan.targetKcal}", "норма, ккал", Modifier.weight(1f), MaterialTheme.colorScheme.primary)
        }
        TextButton(onClick = { nav.navigate(com.dasein.poryadok.ui.Routes.BODY_SCIENCE) }) { Text(btnLabel("Все показатели и источники")) }
    }
}

@Composable
private fun MeasureTab(nav: NavHostController, profile: BodyProfile?, current: Double, plan: NutritionPlan) {
    val extra = LocalExtra.current
    val msOrNull by observe<List<Measurement>?>(null) { Graph.dao.measurements() }
    val ms = msOrNull.orEmpty()
    var edit by remember { mutableStateOf<Measurement?>(null) }
    Gap(8.dp)
    if (profile == null || msOrNull == null) {
        Text(btnLabel("Загрузка…"), color = extra.dim)
        return
    }
    var history by rememberSaveable { mutableStateOf(false) }
    Segments(listOf(false to "Окружности тела", true to "История"), history, { history = it })
    Gap(8.dp)
    val today = Dates.today()
    // Форма пересоздаётся после сохранения, чтобы показать новые значения.
    if (!history) key(profile, ms) {
        BodyParamsForm(nav, profile, current, plan, ms.maxByOrNull { it.day }, ms.firstOrNull { it.day == today })
    }
    Gap(10.dp)
    if (!history) {
        Hint("measure_how", "Измеряйте окружности сантиметровой лентой в одинаковых условиях. Левую и правую стороны записывайте отдельно.", Modifier.padding(vertical = 8.dp), title = "Как измерять")
        return
    }
    if (ms.size >= 2) {
        SectionTitle("Талия и бёдра")
        Tile {
            LineChart(
                listOf(
                    Series(ms.map { it.waist?.toFloat() }, MaterialTheme.colorScheme.primary, name = "талия"),
                    Series(ms.map { it.hips?.toFloat() }, Palette.item(3), name = "бёдра"),
                ),
                pointLabels = ms.map { Dates.short(it.day) }, format = { chartNumber(it) + " см" },
            )
            Row(Modifier.padding(top = 6.dp)) {
                Text(btnLabel("● талия"), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                Text(btnLabel("   ● бёдра"), fontSize = 12.sp, color = Palette.item(3))
            }
        }
    }
    SectionTitle("Записи")
    if (ms.isEmpty()) Empty(Ic.stats, "Замеров пока нет", "Сантиметры часто показывают прогресс раньше весов.")
    ms.reversed().forEach { m ->
        Tile(Modifier.padding(bottom = 8.dp), onClick = { edit = m }) {
            Text(Dates.full(m.day), fontWeight = FontWeight.Medium)
            Text(MEASURE_FIELDS.joinToString(" · ") { (k, l) -> "$l ${m.get(k)?.plain() ?: "—"}" }, fontSize = 12.sp, color = extra.dim)
        }
    }
    edit?.let { m0 ->
        val values = remember(m0) { MEASURE_FIELDS.associate { (k, _) -> k to mutableStateOf(m0.get(k)?.plain() ?: "") } }
        var day by remember(m0) { mutableStateOf(m0.day) }
        var pick by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(btnLabel("Замеры, см")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    FieldButton("Дата", Dates.label(day), Modifier.fillMaxWidth()) { pick = true }
                    MEASURE_FIELDS.forEachIndexed { i, (k, l) ->
                        Gap(6.dp)
                        NumberField(values.getValue(k).value, { values.getValue(k).value = it }, "${i + 1}. $l", suffix = "см")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    // Ноль и отрицательные обхваты не сохраняем: с талией 0 оценка жира (RFM) уходит в бесконечность.
                    val v = values.mapValues { it.value.value.num()?.takeIf { x -> x in 10.0..300.0 } }
                    val m = measurement(day, v)
                    io { if (day != m0.day) Graph.dao.deleteMeasurement(m0); Graph.dao.upsertMeasurement(m) }
                    edit = null
                }) { Text(btnLabel("Сохранить")) }
            },
            dismissButton = {
                com.dasein.poryadok.ui.common.ButtonsRow {
                    TextButton(onClick = { io { Graph.dao.deleteMeasurement(m0) }; edit = null }) { Text(btnLabel("Удалить"), color = extra.danger) }
                    TextButton(onClick = { edit = null }) { Text(btnLabel("Отмена")) }
                }
            },
        )
        if (pick) DatePickDialog(day, onDismiss = { pick = false }, onPick = { it?.let { d -> day = d } }, allowClear = false)
    }
}

/** Журнал тренировок: быстрая запись, неделя, 8 недель, список. Живёт в разделе «Тренировки» → «Журнал». */
@Composable
internal fun WorkoutTab(nav: NavHostController, inTraining: Boolean = false) {
    val extra = LocalExtra.current
    val list by observe(emptyList()) { Graph.dao.workouts() }
    var edit by remember { mutableStateOf<Workout?>(null) }
    val today = Dates.today()
    val weekStart = Dates.weekStart(today)
    val thisWeek = list.filter { it.day >= weekStart }
    Gap(8.dp)
    if (!inTraining) Tile(onClick = { nav.navigate(com.dasein.poryadok.ui.Routes.training(0)) }, color = MaterialTheme.colorScheme.primary.copy(alpha = .12f)) {
        Text(btnLabel("Программы, подходы и прогрессия"), fontWeight = FontWeight.SemiBold)
        Text("Силовые с весом и повторами, фото и видео техники, таймер отдыха, рост нагрузки по дням", fontSize = 12.sp, color = extra.dim)
    }
    Gap(8.dp)
    Button(onClick = { edit = Workout(day = today, type = WORKOUT_TYPES.first()) }, modifier = Modifier.fillMaxWidth()) { Text(btnLabel("+ Быстрая запись тренировки")) }
    Gap(8.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat("${thisWeek.size}", "на этой неделе", Modifier.weight(1f))
        Stat("${thisWeek.sumOf { it.minutes }}", "минут", Modifier.weight(1f))
        Stat("${thisWeek.sumOf { it.kcal }}", "ккал", Modifier.weight(1f))
    }
    SectionTitle("8 недель")
    Tile {
        val weeks = (7 downTo 0).map { weekStart - it * 7L }
        BarChart(weeks.map { w -> list.count { it.day in w..(w + 6) }.toFloat() }, weeks.map { Dates.short(it) }, MaterialTheme.colorScheme.primary, highlight = 7)
    }
    SectionTitle("Журнал")
    if (list.isEmpty()) Empty(Ic.dumbbell, "Тренировок пока нет", "Записывайте каждую — и смотрите, как растёт регулярность.")
    list.forEach { w ->
        Tile(Modifier.padding(bottom = 8.dp), onClick = { edit = w }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(Glyphs.workout(w.type), 20.dp)
                Text(btnLabel("  ") + Glyphs.stripEmoji(w.type), Modifier.weight(1f), fontWeight = FontWeight.Medium)
                Text(Dates.label(w.day), color = extra.dim, fontSize = 13.sp)
            }
            Text(listOfNotNull(
                if (w.minutes > 0) "${w.minutes} мин" else null,
                if (w.kcal > 0) "${w.kcal} ккал" else null,
                w.note.takeIf { it.isNotBlank() },
            ).joinToString(" · "), fontSize = 12.sp, color = extra.dim)
            if (w.exercises.isNotBlank()) Text(w.exercises, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
    edit?.let { w0 ->
        var w by remember(w0) { mutableStateOf(w0) }
        var minutes by remember(w0) { mutableStateOf(if (w0.minutes > 0) w0.minutes.toString() else "") }
        var kcal by remember(w0) { mutableStateOf(if (w0.kcal > 0) w0.kcal.toString() else "") }
        var pick by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(btnLabel("Тренировка")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        WORKOUT_TYPES.forEach { t -> Pill(t, Glyphs.stripEmoji(w.type) == t, glyph = Glyphs.workout(t)) { w = w.copy(type = t) } }
                    }
                    Gap(8.dp)
                    FieldButton("Дата", Dates.label(w.day), Modifier.fillMaxWidth()) { pick = true }
                    Gap(8.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(minutes, { minutes = it }, "Минут", Modifier.weight(1f), decimal = false)
                        NumberField(kcal, { kcal = it }, "Ккал", Modifier.weight(1f), decimal = false)
                    }
                    Gap(8.dp)
                    TextInput(w.exercises, { w = w.copy(exercises = it) }, "Упражнения (жим 3×10 50 кг…)", singleLine = false, minLines = 3)
                    Gap(8.dp)
                    TextInput(w.note, { w = w.copy(note = it) }, "Заметка")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cur = w.copy(minutes = minutes.toIntOrNull() ?: 0, kcal = kcal.toIntOrNull() ?: 0)
                    io { Graph.dao.upsertWorkout(cur) }
                    edit = null
                }) { Text(btnLabel("Сохранить")) }
            },
            dismissButton = {
                com.dasein.poryadok.ui.common.ButtonsRow {
                    if (w0.id != 0L) TextButton(onClick = { io { Graph.dao.deleteWorkout(w0) }; edit = null }) { Text(btnLabel("Удалить"), color = extra.danger) }
                    TextButton(onClick = { edit = null }) { Text(btnLabel("Отмена")) }
                }
            },
        )
        if (pick) DatePickDialog(w.day, onDismiss = { pick = false }, onPick = { it?.let { d -> w = w.copy(day = d) } }, allowClear = false)
    }
}

@Composable
private fun ProgressTab(weights: List<WeightEntry>) {
    val extra = LocalExtra.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ms by observe(emptyList()) { Graph.dao.measurements() }
    val photos by observe(emptyList()) { Graph.dao.photos() }
    var pose by remember { mutableStateOf("Анфас") }
    var open by remember { mutableStateOf<ProgressPhoto?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            Images.importUri(ctx, uri, "progress")?.let { path ->
                Graph.dao.insertPhoto(ProgressPhoto(day = Dates.today(), path = path, pose = pose))
            }
        }
    }
    SectionTitle("Старт и сейчас")
    Tile {
        val rows = buildList {
            add(Triple("Вес, кг", weights.firstOrNull()?.kg, weights.lastOrNull()?.kg))
            MEASURE_FIELDS.forEach { (k, l) ->
                val with = ms.filter { it.get(k) != null }.sortedBy { it.day }
                add(Triple("$l, см", with.firstOrNull()?.get(k), with.lastOrNull()?.get(k)))
            }
        }
        Row(Modifier.padding(bottom = 4.dp)) {
            Text(btnLabel("Показатель"), Modifier.weight(1.4f), fontSize = 12.sp, color = extra.dim)
            Text(btnLabel("Старт"), Modifier.weight(1f), fontSize = 12.sp, color = extra.dim, textAlign = TextAlign.End)
            Text(btnLabel("Сейчас"), Modifier.weight(1f), fontSize = 12.sp, color = extra.dim, textAlign = TextAlign.End)
            Text(btnLabel("Разница"), Modifier.weight(1f), fontSize = 12.sp, color = extra.dim, textAlign = TextAlign.End)
        }
        rows.forEach { (label, s, n) ->
            Row(Modifier.padding(vertical = 4.dp)) {
                Text(label, Modifier.weight(1.4f), fontSize = 14.sp)
                Text(s?.plain() ?: "—", Modifier.weight(1f), textAlign = TextAlign.End)
                Text(n?.plain() ?: "—", Modifier.weight(1f), textAlign = TextAlign.End)
                val d = if (s != null && n != null) n - s else null
                // Талия, живот, бёдра и вес — меньше лучше; грудь, плечо и шея — нейтрально (может расти мышцами).
                val downIsGood = label.startsWith("Вес") || label.startsWith("Талия") || label.startsWith("Низ живота") || label.startsWith("Бёдра")
                Text(
                    d?.let { (if (it > 0) "+" else "") + "%.1f".format(it).replace('.', ',') } ?: "—", Modifier.weight(1f), textAlign = TextAlign.End,
                    color = when { d == null || d == 0.0 || !downIsGood -> extra.dim; d < 0 -> extra.ok; else -> extra.warn },
                )
            }
        }
    }
    SectionTitle("Фото до/после")
    Hint("photo_how", "Раз в месяц, в одно время суток, при одинаковом свете и в той же одежде.", title = "Как фотографировать")
    Gap(8.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Анфас", "Профиль", "Со спины").forEach { p -> Pill(p, pose == p) { pose = p } }
    }
    Gap(8.dp)
    OutlinedButton(
        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Добавить фото «$pose»") }
    Gap(8.dp)
    photos.groupBy { it.day }.forEach { (day, list) ->
        Text("${Dates.full(day)} · ${list.size} ${plural(list.size, "фото", "фото", "фото")}", fontSize = 13.sp, color = extra.dim, modifier = Modifier.padding(vertical = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            list.take(3).forEach { ph ->
                val img by rememberImage(ph.path, 400)
                Box(Modifier.weight(1f).aspectRatio(.75f).clip(RoundedCornerShape(12.dp)).background(extra.card).clickable { open = ph }) {
                    img?.let { Image(it, ph.pose, Modifier.fillMaxWidth().aspectRatio(.75f), contentScale = ContentScale.Crop) }
                    Text(ph.pose, fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomStart).padding(6.dp))
                }
            }
            repeat(3 - list.take(3).size) { Box(Modifier.weight(1f)) }
        }
    }
    open?.let { ph ->
        var confirm by remember { mutableStateOf(false) }
        val big by rememberImage(ph.path, 1600)
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text("${ph.pose}, ${Dates.full(ph.day)}") },
            text = { big?.let { Image(it, null, Modifier.fillMaxWidth(), contentScale = ContentScale.Fit) } },
            confirmButton = { TextButton(onClick = { open = null }) { Text(btnLabel("Закрыть")) } },
            dismissButton = { TextButton(onClick = { confirm = true }) { Text(btnLabel("Удалить"), color = extra.danger) } },
        )
        if (confirm) ConfirmDialog("Удалить фото?", "", onDismiss = { confirm = false }) {
            io { java.io.File(ph.path).delete(); Graph.dao.deletePhoto(ph) }
            open = null
        }
    }
}
