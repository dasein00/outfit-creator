package com.dasein.poryadok.ui.today

import com.dasein.poryadok.ui.common.activityBounds
import com.dasein.poryadok.ui.common.AnimatedNumber
import com.dasein.poryadok.ui.common.evenCell
import com.dasein.poryadok.ui.common.evenRow
import com.dasein.poryadok.ui.common.cardViewport
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.systemBars
import com.dasein.poryadok.ui.common.FitText
import com.dasein.poryadok.ui.common.btnLabel
import androidx.compose.foundation.background
import com.dasein.poryadok.ui.common.HowTo
import com.dasein.poryadok.ui.common.MoodFace
import com.dasein.poryadok.ui.common.Glyphs
import com.dasein.poryadok.ui.common.Glyph
import com.dasein.poryadok.ui.common.IconAction
import com.dasein.poryadok.ui.common.Ic
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import com.dasein.poryadok.ui.common.Icon
import com.dasein.poryadok.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.Repo
import com.dasein.poryadok.data.DayLog
import com.dasein.poryadok.data.MoodEntry
import com.dasein.poryadok.data.Settings
import com.dasein.poryadok.data.TxnType
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.Energy
import com.dasein.poryadok.logic.Movement
import com.dasein.poryadok.logic.HabitSchedule
import com.dasein.poryadok.logic.Money
import com.dasein.poryadok.logic.plural
import com.dasein.poryadok.ui.Routes
import com.dasein.poryadok.data.HomeLayout
import com.dasein.poryadok.ui.goTab
import com.dasein.poryadok.data.PlanStatus
import com.dasein.poryadok.logic.MealType
import com.dasein.poryadok.ui.common.AppIcon
import kotlin.math.roundToInt
import com.dasein.poryadok.ui.calendar.eventsOn
import com.dasein.poryadok.ui.calendar.remindersOn
import com.dasein.poryadok.ui.common.Bar
import com.dasein.poryadok.ui.common.CheckDot
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.ProgressRing
import com.dasein.poryadok.ui.common.SectionTitle
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.io
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.health.MOODS
import com.dasein.poryadok.ui.productivity.QuickAddSheet
import com.dasein.poryadok.ui.productivity.TaskRow
import com.dasein.poryadok.ui.theme.LocalExtra
import com.dasein.poryadok.ui.theme.Palette
import java.time.YearMonth

val QUOTES = listOf(
    "Маленькие шаги каждый день дают большие результаты.",
    "Сделай сегодня то, за что завтра скажешь себе спасибо.",
    "Дисциплина — это мост между целями и достижениями.",
    "Не жди идеального момента — возьми момент и сделай его идеальным.",
    "Порядок снаружи помогает порядку внутри.",
    "Лучшее время посадить дерево было 20 лет назад. Следующее лучшее — сейчас.",
    "Мотивация помогает начать. Привычка помогает продолжать.",
    "Одна задача за раз. Одна привычка за раз. Один день за раз.",
    "Ты не обязан быть великим, чтобы начать, но должен начать, чтобы стать великим.",
    "Отдых — тоже часть плана.",
    "Прогресс важнее совершенства.",
    "Что измеряется, то улучшается.",
)

@Composable
fun TodayScreen(nav: NavHostController, settings: Settings) {
    val dao = Graph.dao
    val today = Dates.today()
    val extra = LocalExtra.current
    val tasks by observe(emptyList()) { dao.tasks() }
    val projects by observe(emptyList()) { dao.projects() }
    val subtasks by observe(emptyList()) { dao.subtasks() }
    val habits by observe(emptyList()) { dao.habits() }
    val logs by observe(emptyList()) { dao.habitLogs() }
    val events by observe(emptyList()) { dao.events() }
    val reminders by observe(emptyList()) { dao.reminders() }
    val dayLogs by observe(emptyList()) { dao.dayLogs() }
    val moods by observe(emptyList()) { dao.moods() }
    val goals by observe(emptyList()) { dao.goals() }
    val profile by observe(null) { dao.profile() }
    val plan by observe(emptyList()) { Graph.extra.plan() }
    val weightsAll by observe(emptyList()) { dao.weights() }
    val workoutsAll by observe(emptyList()) { dao.workouts() }
    val energyAll by observe(emptyList()) { Graph.extra.dayEnergy() }
    var quickAdd by remember { mutableStateOf(false) }

    val todayTasks = tasks.filter { !it.done && it.dueDay != null && it.dueDay <= today }
    val doneToday = tasks.filter { it.done && it.doneAt != null && Dates.dayOf(it.doneAt) == today }
    val habitsToday = habits.filter { HabitSchedule(it.daysMask, it.timesPerWeek).isScheduled(today) }
    val logToday = logs.filter { it.day == today }.associateBy { it.habitId }
    val habitsDone = habitsToday.count { h -> (logToday[h.id]?.value ?: 0) >= h.target }
    val water = dayLogs.firstOrNull { it.day == today }
    val waterGoal = profile?.waterGoalMl ?: 2000
    val moodToday = moods.firstOrNull { it.day == today }
    val ym = YearMonth.now()
    val todayEvents = eventsOn(events, today)
    val todayReminders = remindersOn(reminders, today).filter { !it.done }
    val taskProgressTotal = todayTasks.size + doneToday.size

    // Новогодний снег под карточками — как в общем Screen.
    val backdrop = com.dasein.poryadok.ui.common.hasBackdrop()
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().let { if (backdrop) it.background(MaterialTheme.colorScheme.background) else it }) {
    com.dasein.poryadok.ui.common.HolidayBackdrop()
    Scaffold(
        containerColor = if (backdrop) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
        // Отступ снизу — и от кнопок Android, и от клавиатуры (как в общем Screen).
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets.systemBars.union(androidx.compose.foundation.layout.WindowInsets.ime),
    ) { pad ->
        val layout = HomeLayout.state.value
        val homeRows = HomeLayout.rows(layout)
        HomeList(
            // Отступ от строки состояния уже в pad — второй не нужен (иначе сверху пустая полоса).
            Modifier.fillMaxSize().padding(pad).cardViewport().then(com.dasein.poryadok.ui.common.SantaCorridor.viewport()),
            contentPadding = PaddingValues(top = 4.dp, bottom = com.dasein.poryadok.ui.common.listBottom(8.dp)),
            // В Хэллоуин над плашками торчат холмики — место под них добавляет сама плашка, здесь небольшой запас.
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(if (com.dasein.poryadok.ui.theme.Halloween.active) 6.dp else 0.dp),
        ) {
            // Системные кнопки стоят на месте блока «Кнопки» (по умолчанию — между весом и погодой); если блок скрыт — сверху.
            if (homeRows.none { layout[it.first()].id == "greeting" }) item(key = "buttons") { HomeButtons(nav) { quickAdd = true } }
            homeRows.forEach { row ->
                val e = layout[row.first()]
                if (HomeLayout.isShortcut(e.id)) {
                    item(key = "row_" + e.id) { ShortcutRow(nav, row.map { layout[it] }) }
                    return@forEach
                }
                when (e.id) {
                    "activity" -> item(key = "activity") {
                            val weightKg = weightsAll.lastOrNull()?.kg ?: profile?.startWeight ?: 70.0
                            val stepsNow = water?.steps ?: 0
                            val stepsGoalNow = profile?.stepsGoal ?: 8000
                            val bmrNow by observe(null) { Graph.extra.lastBmrFlow() }
                            val burned = Energy.burned(
                                stepsNow, weightKg, workoutsAll.filter { it.day == today }.sumOf { it.kcal }, energyAll.firstOrNull { it.day == today }?.activeKcal, profile?.heightCm, settings.walkPace,
                                profile?.let { Energy.restDay(bmrNow, it.male, it.heightCm, it.age, weightKg) } ?: 0.0, Energy.dayFractionNow(),
                                movement = Movement.day(settings, today, stepsNow, weightKg, profile?.heightCm),
                            )
                            Row(Modifier.fillMaxWidth().evenRow(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Tile(Modifier.weight(1f).evenCell().activityBounds(Routes.STEPS), onClick = { nav.navigate(Routes.STEPS) }, padding = 12.dp, caps = false) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ProgressRing(stepsNow / stepsGoalNow.coerceAtLeast(1).toFloat(), extra.ok, size = 54.dp, stroke = 6.dp) { com.dasein.poryadok.ui.common.EclipseSymbol("sport/19", Modifier.size(24.dp), label = "Шаги") }
                                        Column(Modifier.padding(start = 10.dp)) {
                                            AnimatedNumber(String.format(java.util.Locale.US, "%,d", stepsNow).replace(',', ' ')) { FitText(it, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) }
                                            Text("шагов из ${String.format(java.util.Locale.US, "%,d", stepsGoalNow).replace(',', ' ')}", fontSize = 11.sp, color = extra.dim, maxLines = 1)
                                        }
                                    }
                                }
                                Tile(Modifier.weight(1f).evenCell().activityBounds(Routes.METABOLISM), onClick = { nav.navigate(Routes.METABOLISM) }, padding = 12.dp, caps = false) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ProgressRing(burned.total / (burned.restDay + 600f), Palette.item(0), size = 54.dp, stroke = 6.dp) { Glyph("sport/22", 24.dp, badge = false) }
                                        Column(Modifier.padding(start = 10.dp)) {
                                            AnimatedNumber("${burned.total}") { FitText(it, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) }
                                            Text(
                                                "ккал сожжено",
                                                fontSize = 11.sp, color = extra.dim, maxLines = 2,
                                            )
                                        }
                                    }
                                }
                            }
                        Gap(8.dp)
                    }
                    "weight" -> item(key = "weight") {
                            val body = com.dasein.poryadok.ui.health.rememberBodyData()
                            if (body.readings.isNotEmpty()) {
                                com.dasein.poryadok.ui.health.WeekWeightCard(body.readings, { nav.navigate(Routes.health(1)) }, profile = body.profile)
                                Gap(8.dp)
                            }
                    }
                    // Вместо приветствия — только системные кнопки, без слов.
                    "greeting" -> item(key = "greeting") { HomeButtons(nav) { quickAdd = true } }
                    "weather" -> item(key = "weather") { com.dasein.poryadok.ui.weather.WeatherTile(nav) }
                    "holiday" -> item(key = "holiday") { com.dasein.poryadok.ui.calendar.HolidayBanner(nav) }
                    "tutor" -> item(key = "tutor") { Gap(10.dp); com.dasein.poryadok.ui.tutor.HomeWordCard(nav) }
                    "history" -> item(key = "history") { Gap(10.dp); com.dasein.poryadok.ui.calendar.HomeHistoryCard(nav) }
                    "culture" -> item(key = "culture") { Gap(10.dp); com.dasein.poryadok.ui.calendar.HomeCultureCard(nav) }
                    "rings" -> item(key = "rings") {
                        Gap(14.dp)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                RingStat(
                                    Modifier.weight(1f), if (taskProgressTotal == 0) 0f else doneToday.size / taskProgressTotal.toFloat(),
                                    MaterialTheme.colorScheme.primary, "${doneToday.size}/$taskProgressTotal", "задачи",
                                ) { nav.goTab(Routes.plan(1)) }
                                RingStat(
                                    Modifier.weight(1f), if (habitsToday.isEmpty()) 0f else habitsDone / habitsToday.size.toFloat(),
                                    extra.ok, "$habitsDone/${habitsToday.size}", "привычки",
                                ) { nav.navigate(Routes.HABITS) }
                                RingStat(
                                    Modifier.weight(1f), ((water?.waterMl ?: 0) / waterGoal.toFloat()), Palette.item(2), "${(water?.waterMl ?: 0) / 100 / 10.0}", "л воды",
                                ) { nav.navigate(Routes.wellbeing(2)) }
                            }
                    }
                    "metrics" -> item(key = "metrics") { DayMetrics(nav, settings.currency) }
                    "health" -> item(key = "health") { Gap(10.dp); HomeHealthCard(nav, e.size) }
                    "pressure" -> item(key = "pressure") { Gap(10.dp); HomePressureCard(nav, e.size) }
                    "tasks" -> {
                        val taskN = when (e.size) { 0 -> 3; 2 -> 15; else -> 8 }
                        item(key = "tasks_h") { SectionTitle("Задачи на сегодня", action = "Все") { nav.goTab(Routes.plan(1)) } }
                        if (todayTasks.isEmpty()) item(key = "tasks_empty") {
                            Tile {
                                Text(
                                    if (doneToday.isNotEmpty()) "Все задачи на сегодня выполнены" else "На сегодня задач нет. Нажмите «+» вверху, чтобы добавить.",
                                    color = extra.dim,
                                )
                            }
                        } else item(key = "tasks") {
                            Tile(padding = 6.dp) {
                                todayTasks.take(taskN).forEach { t ->
                                    val subs = subtasks.filter { it.taskId == t.id }
                                    TaskRow(t, projects.firstOrNull { it.id == t.projectId }, subs.count { it.done }, subs.size, onOpen = {
                                        nav.navigate(Routes.task(t.id))
                                    })
                                }
                                if (todayTasks.size > taskN) TextButton(onClick = { nav.goTab(Routes.plan(1)) }) {
                                    Text("Ещё ${todayTasks.size - taskN}")
                                }
                            }
                        }

                    }
                    "habits" -> {
                        if (habitsToday.isNotEmpty()) {
                            item(key = "habits_h") { SectionTitle("Привычки", action = "Все") { nav.navigate(Routes.HABITS) } }
                            item(key = "habits") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(habitsToday, key = { it.id }) { h ->
                                        val v = logToday[h.id]?.value ?: 0
                                        val done = v >= h.target
                                        val color = Palette.item(h.color)
                                        Column(
                                            Modifier.width(76.dp).clip(RoundedCornerShape(16.dp))
                                                .clickable { io { Repo.tapHabit(h, today, v) } }.padding(vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            ProgressRing(v / h.target.toFloat(), color, size = 58.dp, stroke = 5.dp) {
                                                Box(
                                                    Modifier.size(44.dp).clip(CircleShape)
                                                        .background(if (done) color.copy(alpha = .3f) else extra.card),
                                                    contentAlignment = Alignment.Center,
                                                ) { Glyph(h.emoji, 26.dp, badge = false) }
                                            }
                                            Text(h.name, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (done) extra.dim else MaterialTheme.colorScheme.onSurface)
                                            if (h.target > 1) Text("$v/${h.target}", fontSize = 10.sp, color = extra.dim)
                                        }
                                    }
                                }
                            }
                        }

                    }
                    "calendar" -> {
                        if (todayEvents.isNotEmpty() || todayReminders.isNotEmpty()) {
                            item(key = "cal_h") { SectionTitle("В календаре", action = "Открыть") { nav.goTab(Routes.plan(0)) } }
                            item(key = "cal") {
                                Tile {
                                    todayEvents.forEach { e ->
                                        Row(
                                            Modifier.fillMaxWidth().clickable { nav.navigate(Routes.event(e.id)) }.padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(Modifier.size(width = 4.dp, height = 30.dp).clip(RoundedCornerShape(2.dp)).background(Palette.item(e.color)))
                                            Column(Modifier.padding(start = 10.dp)) {
                                                Text(e.title)
                                                Text(
                                                    e.startMin?.let { s -> Dates.time(s) + (e.endMin?.let { "–" + Dates.time(it) } ?: "") } ?: "Весь день",
                                                    fontSize = 12.sp, color = extra.dim,
                                                )
                                            }
                                        }
                                    }
                                    todayReminders.forEach { r ->
                                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            CheckDot(false, extra.dim, onClick = { io { dao.upsertReminder(r.copy(done = true)) } }, size = 22.dp)
                                            Text("  ${r.title}", Modifier.weight(1f))
                                            Text(Dates.time(r.min), color = extra.dim, fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        }

                    }
                    "wellbeing" -> {
                        item(key = "well_h") { SectionTitle("Самочувствие") }
                        item(key = "well") {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Tile(Modifier.weight(1f), onClick = { nav.navigate(Routes.wellbeing(2)) }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) { Glyph(Glyphs.WATER, 18.dp, badge = false); Text(btnLabel("  Вода"), fontSize = 13.sp, color = extra.dim) }
                                    val ml = water?.waterMl ?: 0
                                    Text("$ml / $waterGoal мл", style = MaterialTheme.typography.titleMedium)
                                    Gap(6.dp)
                                    Bar(ml / waterGoal.toFloat(), Palette.item(2))
                                    Gap(6.dp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(250, 500).forEach { add ->
                                            Text(
                                                "+$add", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                                    .clickable {
                                                        io {
                                                            val d = dao.dayLogNow(today) ?: DayLog(today)
                                                            dao.upsertDayLog(d.copy(waterMl = d.waterMl + add))
                                                        }
                                                    }.padding(horizontal = 10.dp, vertical = 5.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                    }
                    "menu" -> {
                        item(key = "menu") {
                            val todayPlan = plan.filter { it.day == today && it.status != PlanStatus.SKIPPED }
                            val next = todayPlan.filter { it.status == PlanStatus.PLANNED }.minByOrNull { MealType.order.indexOf(it.meal) }
                            Gap(10.dp)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Tile(Modifier.weight(1f), onClick = { nav.navigate(Routes.recipes(1)) }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Glyph("food/05", 18.dp, badge = false)
                                        Text(btnLabel("  Меню на сегодня"), fontSize = 13.sp, color = extra.dim)
                                    }
                                    if (todayPlan.isEmpty()) {
                                        Text(btnLabel("Не составлено"), style = MaterialTheme.typography.titleMedium)
                                        Text(btnLabel("Подобрать блюда →"), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                    } else {
                                        Text("${todayPlan.sumOf { it.kcal * it.servings }.roundToInt()} ккал", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            next?.let { "Далее: ${MealType.name(it.meal).lowercase()} — ${it.title}" } ?: "Всё из меню съедено ✓",
                                            fontSize = 12.sp, color = extra.dim, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                    }
                    "money" -> {
                        item(key = "money_h") { SectionTitle("Деньги", action = "Финансы") { nav.navigate(Routes.FINANCE) } }
                        item(key = "money") { com.dasein.poryadok.ui.finance.HomeMoneyCard(nav, settings.currency) }
                    }
                    "goals" -> {
                        val goalN = when (e.size) { 0 -> 1; 2 -> 6; else -> 3 }
                        val activeGoals = goals.filter { !it.done }.take(goalN)
                        if (activeGoals.isNotEmpty()) {
                            item(key = "goals_h") { SectionTitle("Цели", action = "Все") { nav.navigate(Routes.GOALS) } }
                            items(activeGoals, key = { "g" + it.id }) { g ->
                                val goalTasks = tasks.filter { it.goalId == g.id }
                                val pr = goalProgress(g, goalTasks.count { it.done }, goalTasks.size)
                                Tile(Modifier.padding(bottom = 8.dp), onClick = { nav.navigate(Routes.goal(g.id)) }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Glyph(g.emoji, 24.dp)
                                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                            Text(g.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Bar(pr, Palette.item(g.color), Modifier.padding(top = 6.dp))
                                        }
                                        Text("${(pr * 100).toInt()}%", color = extra.dim, fontSize = 13.sp)
                                    }
                                }
                            }
                        }

                    }
                    "talk" -> {
                        item(key = "talk") {
                            Gap(18.dp)
                            com.dasein.poryadok.ui.talk.TalkFactCard { nav.navigate(Routes.SMALL_TALK) }
                        }

                    }
                    // Цитаты и слова на главной не показываем — только полезная информация.
                    "quote" -> Unit
                    "rareword" -> item(key = "rareword") {
                        Gap(14.dp)
                        com.dasein.poryadok.ui.talk.HomeRareWordCard {
                            com.dasein.poryadok.ui.talk.TalkNav.openTab = com.dasein.poryadok.ui.talk.WORD_TAB
                            nav.navigate(Routes.SMALL_TALK)
                        }
                    }
                    "schedule" -> item(key = "schedule") { com.dasein.poryadok.ui.schedule.ScheduleHomeCard(nav) }
                }
            }
        }
    }
    // Сани Санты — отдельным слоем во всю ширину экрана: вылетают из-за края и уходят за край (не обрезаются полями списка).
    com.dasein.poryadok.ui.common.SantaFlight(Modifier.fillMaxSize())
    }
    if (quickAdd) QuickAddSheet(onDismiss = { quickAdd = false }, defaultDay = today)
}

/** Системные кнопки главной: новая задача, режим редактора, настройка главного, поиск, настройки. */
@Composable
private fun HomeButtons(nav: NavHostController, onAdd: () -> Unit) {
    val extra = LocalExtra.current
    val editor = com.dasein.poryadok.data.UiTexts.editorMode.value
    // Коридор кнопок — по нему в новогодний режим пролетают сани Санты (слой поверх, нажатия проходят сквозь).
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().then(com.dasein.poryadok.ui.common.SantaCorridor.lane())) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        com.dasein.poryadok.ui.SidebarButton()
        IconButton(onClick = { nav.navigate(Routes.TASKS) }) { Icon(Icons.Default.Add, "Новая задача", tint = MaterialTheme.colorScheme.primary) }
        IconButton(onClick = { com.dasein.poryadok.data.UiTexts.setEditorMode(!editor) }) {
            com.dasein.poryadok.ui.common.EclipseSymbol("ui:creative", Modifier.size(24.dp), label = "Режим редактора", tint = if (editor) MaterialTheme.colorScheme.primary else extra.dim)
        }
        IconButton(onClick = { nav.navigate(HOME_EDIT) }) {
            com.dasein.poryadok.ui.common.EclipseSymbol("ui:homeOrder", Modifier.size(24.dp), label = "Настроить главное")
        }
        IconAction(Ic.settings, "Настройки") { nav.navigate(Routes.SETTINGS) }
        IconAction(Ic.search, "Поиск") { nav.navigate(Routes.SEARCH) }
    }
    }
}

fun goalProgress(g: com.dasein.poryadok.data.Goal, tasksDone: Int, tasksTotal: Int, msDone: Int = 0, msTotal: Int = 0): Float {
    if (g.done) return 1f
    val t = g.target
    if (t != null && t > 0) return (g.progress / t).toFloat().coerceIn(0f, 1f)
    val total = tasksTotal + msTotal
    return if (total == 0) 0f else (tasksDone + msDone) / total.toFloat()
}

@Composable
private fun RingStat(modifier: Modifier, progress: Float, color: androidx.compose.ui.graphics.Color, value: String, label: String, onClick: () -> Unit) {
    Tile(modifier, onClick = onClick, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(progress, color, size = 32.dp, stroke = 4.dp)
            Column(Modifier.padding(start = 6.dp)) {
                FitText(value, style = MaterialTheme.typography.titleMedium)
                Text(label, fontSize = 10.sp, color = LocalExtra.current.dim, maxLines = 1, softWrap = false)
            }
        }
    }
}
