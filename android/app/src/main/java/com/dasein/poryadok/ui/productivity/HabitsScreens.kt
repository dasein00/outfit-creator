@file:OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.dasein.poryadok.ui.productivity

import com.dasein.poryadok.ui.common.listMotion
import com.dasein.poryadok.ui.common.evenCell
import com.dasein.poryadok.ui.common.evenRow
import com.dasein.poryadok.ui.common.cardViewport
import com.dasein.poryadok.ui.common.Hint
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.HowTo
import androidx.activity.compose.BackHandler
import com.dasein.poryadok.ui.common.Glyph
import com.dasein.poryadok.ui.common.IconAction
import com.dasein.poryadok.ui.common.Ic
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalFireDepartment
import com.dasein.poryadok.ui.common.FloatingActionButton
import com.dasein.poryadok.ui.common.Icon
import com.dasein.poryadok.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import com.dasein.poryadok.ui.common.Switch
import com.dasein.poryadok.ui.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.Repo
import com.dasein.poryadok.data.Habit
import com.dasein.poryadok.data.HabitLog
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.HabitSchedule
import com.dasein.poryadok.logic.HabitStats
import com.dasein.poryadok.ui.Routes
import com.dasein.poryadok.ui.common.BarChart
import com.dasein.poryadok.ui.common.ColorPicker
import com.dasein.poryadok.ui.common.ConfirmDialog
import com.dasein.poryadok.ui.common.EmojiPicker
import com.dasein.poryadok.ui.common.Empty
import com.dasein.poryadok.ui.common.FieldButton
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.Heatmap
import com.dasein.poryadok.ui.common.NumberField
import com.dasein.poryadok.ui.common.Pill
import com.dasein.poryadok.ui.common.ProgressRing
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.SectionTitle
import com.dasein.poryadok.ui.common.Stat
import com.dasein.poryadok.ui.common.TextInput
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.TimePickDialog
import com.dasein.poryadok.ui.common.io
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.theme.LocalExtra
import com.dasein.poryadok.ui.theme.Palette
import java.time.YearMonth

data class HabitTemplate(val name: String, val emoji: String, val target: Int = 1, val unit: String = "", val color: Int = 0)

val HABIT_TEMPLATES = listOf(
    HabitTemplate("Выпить воду", "ui:drop", 8, "стаканов", 2),
    HabitTemplate("Зарядка", "sport/14", color = 1),
    HabitTemplate("Чтение", "habit/12", 20, "минут", 4),
    HabitTemplate("Медитация", "sport/04", 10, "минут", 6),
    HabitTemplate("10 000 шагов", "sport/06", color = 5),
    HabitTemplate("Без сахара", "food/11", color = 9),
    HabitTemplate("Английский", "fest/15", 15, "минут", 3),
    HabitTemplate("Лечь до 23:00", "sleep/00", color = 11),
    HabitTemplate("Витамины", "train/10", color = 7),
    HabitTemplate("Дневник благодарности", "ui:notebook", color = 0),
    HabitTemplate("Без соцсетей утром", "sleep/15", color = 8),
    HabitTemplate("Тренировка", "sport/12", color = 10),
)

private fun Habit.schedule() = HabitSchedule(daysMask, timesPerWeek)

private fun doneDays(h: Habit, logs: List<HabitLog>): Set<Long> =
    logs.filter { it.habitId == h.id && it.value >= h.target }.map { it.day }.toSet()

/** Привычки отдельным экраном (уведомления, виджет, «Главное»); то же самое — список «Привычки» в «Задачах». */
@Composable
fun HabitsScreen(nav: NavHostController) {
    Screen(
        title = "Привычки",
        onBack = { nav.popBackStack() },
        fab = {
            FloatingActionButton(elevation = com.dasein.poryadok.ui.common.fabElevation(), onClick = { nav.navigate(Routes.habitEdit(0)) }, containerColor = com.dasein.poryadok.ui.common.fabColor()) {
                Icon(Icons.Default.Add, "Новая привычка")
            }
        },
    ) { pad -> HabitsContent(nav, Modifier.padding(pad)) }
}

/** Привычки: итог дня, неделя по каждой привычке с отметкой нажатием, серии; пусто — шаблоны для старта. */
@Composable
fun HabitsContent(nav: NavHostController, modifier: Modifier = Modifier) {
    val dao = Graph.dao
    val habits by observe(emptyList()) { dao.habits() }
    val logs by observe(emptyList()) { dao.habitLogs() }
    val today = Dates.today()
    val extra = LocalExtra.current
    val week = (6 downTo 0).map { today - it }
    run {
        if (habits.isEmpty()) {
            Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Empty(Ic.leaves, "Начните с одной привычки", "Выберите шаблон или создайте свою. Маленькие шаги каждый день работают лучше рывков.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HABIT_TEMPLATES.forEach { tpl ->
                        Pill(tpl.name, false, glyph = tpl.emoji) {
                            io {
                                dao.upsertHabit(
                                    Habit(name = tpl.name, emoji = tpl.emoji, target = tpl.target, unit = tpl.unit, color = tpl.color, createdDay = today)
                                )
                            }
                        }
                    }
                }
                HowTo("habits")
            }
            return@run
        }
        val todays = habits.filter { it.schedule().isScheduled(today) }
        val doneCount = todays.count { h -> (logs.firstOrNull { it.habitId == h.id && it.day == today }?.value ?: 0) >= h.target }
        LazyColumn(modifier.cardViewport(), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Tile {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProgressRing(if (todays.isEmpty()) 0f else doneCount / todays.size.toFloat(), extra.ok, size = 56.dp) {
                            Text("$doneCount/${todays.size}", fontSize = 13.sp)
                        }
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(btnLabel("Сегодня"), style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (doneCount == todays.size && todays.isNotEmpty()) "Все привычки выполнены — отличный день!"
                                else "Нажимайте на кружки дней, чтобы отметить",
                                fontSize = 13.sp, color = extra.dim,
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 136.dp, end = 8.dp)) {
                    week.forEach { d ->
                        Text(
                            Dates.weekdayShort(d).take(2), Modifier.weight(1f), textAlign = TextAlign.Center,
                            fontSize = 11.sp, color = if (d == today) MaterialTheme.colorScheme.primary else extra.dim,
                        )
                    }
                }
            }
            items(habits, key = { it.id }) { h ->
                val color = Palette.item(h.color)
                val hLogs = logs.filter { it.habitId == h.id }.associateBy { it.day }
                val summary = remember(logs, h) { HabitStats.summary(h.schedule(), doneDays(h, logs), today, h.createdDay) }
                Row(
                    listMotion().fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp))
                        .background(extra.card).clickable { nav.navigate(Routes.habit(h.id)) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.size(width = 116.dp, height = 44.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Glyph(h.emoji, 16.dp)
                            Text("  ${h.name}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocalFireDepartment, null, Modifier.size(14.dp), tint = if (summary.streak > 0) extra.warn else extra.dim)
                            Text(" ${summary.streak} ${summary.streakUnit}", fontSize = 12.sp, color = extra.dim)
                        }
                    }
                    week.forEach { d ->
                        val v = hLogs[d]?.value ?: 0
                        val done = v >= h.target
                        val scheduled = h.schedule().isScheduled(d)
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Box(
                                Modifier.size(30.dp).clip(CircleShape)
                                    .then(
                                        when {
                                            done -> Modifier.background(color)
                                            v > 0 -> Modifier.background(color.copy(alpha = .35f))
                                            scheduled -> Modifier.border(1.5.dp, color.copy(alpha = .6f), CircleShape)
                                            else -> Modifier.border(1.dp, extra.line, CircleShape)
                                        }
                                    )
                                    .clickable { io { Repo.tapHabit(h, d, v) } },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (h.target > 1 && v in 1 until h.target) Text("$v", fontSize = 11.sp)
                                else if (done) Text(btnLabel("✓"), fontSize = 14.sp, color = Color(0xFF1B1812), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            item { HowTo("habits") }
        }
    }
}

/**
 * «Привычки на сегодня» полосой над задачами (как в TickTick): кружок-прогресс, нажатие — отметить,
 * удержание — открыть привычку. Пусто, если на сегодня привычек нет.
 */
@Composable
fun TodayHabitsStrip(nav: NavHostController, onAll: () -> Unit) {
    val dao = Graph.dao
    val habits by observe(emptyList()) { dao.habits() }
    val logs by observe(emptyList()) { dao.habitLogs() }
    val today = Dates.today()
    val extra = LocalExtra.current
    val todays = habits.filter { it.schedule().isScheduled(today) }
    if (todays.isEmpty()) return
    val value = { h: Habit -> logs.firstOrNull { it.habitId == h.id && it.day == today }?.value ?: 0 }
    val done = todays.count { value(it) >= it.target }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(btnLabel("Привычки на сегодня"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text("  $done/${todays.size}", fontSize = 13.sp, color = if (done == todays.size) extra.ok else extra.dim, modifier = Modifier.weight(1f))
        com.dasein.poryadok.ui.common.TextButton(onClick = onAll) { Text(btnLabel("Все"), fontSize = 13.sp) }
    }
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 8.dp),
    ) {
        items(todays, key = { "h" + it.id }) { h ->
            val v = value(h)
            val ok = v >= h.target
            val color = Palette.item(h.color)
            Column(
                Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).background(if (ok) color.copy(alpha = .16f) else extra.card)
                    .combinedClickable(onClick = { io { Repo.tapHabit(h, today, v) } }, onLongClick = { nav.navigate(Routes.habit(h.id)) })
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ProgressRing(if (h.target <= 0) 0f else v / h.target.toFloat(), color, size = 40.dp, stroke = 4.dp) {
                    if (ok) Text(btnLabel("✓"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = color) else Glyph(h.emoji, 18.dp)
                }
                Text(h.name, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, lineHeight = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
fun HabitEditScreen(nav: NavHostController, id: Long) {
    val dao = Graph.dao
    val extra = LocalExtra.current
    var h by remember { mutableStateOf(Habit(name = "", createdDay = Dates.today())) }
    var targetText by remember { mutableStateOf("1") }
    var loaded by remember { mutableStateOf(id == 0L) }
    var pickTime by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (id != 0L) {
            dao.habitsNow().firstOrNull { it.id == id }?.let { h = it; targetText = it.target.toString() }
            loaded = true
        }
    }
    fun save() {
        if (h.name.isNotBlank() && loaded) {
            val cur = h.copy(name = h.name.trim(), target = targetText.toIntOrNull()?.coerceAtLeast(1) ?: 1)
            io { dao.upsertHabit(cur) }
        }
        nav.popBackStack()
    }
    BackHandler { save() }
    Screen(
        title = if (id == 0L) "Новая привычка" else "Привычка",
        onBack = { save() },
        actions = { IconButton(onClick = { save() }) { com.dasein.poryadok.ui.common.Icon(Icons.Default.Edit, "Сохранить") } },
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (id == 0L) {
                SectionTitle("Шаблоны")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HABIT_TEMPLATES.forEach { tpl ->
                        Pill(tpl.name, h.name == tpl.name, glyph = tpl.emoji) {
                            h = h.copy(name = tpl.name, emoji = tpl.emoji, unit = tpl.unit, color = tpl.color)
                            targetText = tpl.target.toString()
                        }
                    }
                }
            }
            SectionTitle("Название")
            TextInput(h.name, { h = h.copy(name = it) }, "Например: читать 20 минут")
            SectionTitle("Цель на день")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(targetText, { targetText = it }, "Сколько раз", Modifier.weight(1f), decimal = false)
                TextInput(h.unit, { h = h.copy(unit = it) }, "Единица (раз, мин…)", Modifier.weight(1f))
            }
            Hint("habit_target", "1 — простая галочка. Больше 1 — счётчик: каждое нажатие прибавляет единицу.", title = "Цель в день")

            SectionTitle("Расписание")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Каждый день", h.timesPerWeek == 0 && h.daysMask == HabitSchedule.ALL) { h = h.copy(daysMask = HabitSchedule.ALL, timesPerWeek = 0) }
                Pill("По будням", h.timesPerWeek == 0 && h.daysMask == HabitSchedule.WEEKDAYS) { h = h.copy(daysMask = HabitSchedule.WEEKDAYS, timesPerWeek = 0) }
                (2..5).forEach { n -> Pill("$n раза в неделю", h.timesPerWeek == n) { h = h.copy(timesPerWeek = n) } }
            }
            Gap(10.dp)
            if (h.timesPerWeek == 0) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HabitSchedule.DAY_NAMES.forEachIndexed { i, n ->
                    val on = h.daysMask and (1 shl i) != 0
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (on) Palette.item(h.color) else extra.card)
                            .clickable {
                                val m = h.daysMask xor (1 shl i)
                                if (m != 0) h = h.copy(daysMask = m)
                            }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(n, color = if (on) Color(0xFF1B1812) else extra.dim, fontSize = 13.sp) }
                }
            }

            SectionTitle("Напоминание")
            Row(verticalAlignment = Alignment.CenterVertically) {
                FieldButton("Время", h.remindMin?.let { Dates.time(it) } ?: "Не напоминать", Modifier.weight(1f)) { pickTime = true }
                Switch(
                    checked = h.remindMin != null,
                    onCheckedChange = { h = h.copy(remindMin = if (it) (h.remindMin ?: 9 * 60) else null) },
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            SectionTitle("Цвет")
            ColorPicker(h.color) { h = h.copy(color = it) }
            SectionTitle("Значок")
            EmojiPicker(h.emoji) { h = h.copy(emoji = it) }
            Gap(40.dp)
        }
    }
    if (pickTime) TimePickDialog(h.remindMin, onDismiss = { pickTime = false }, onPick = { h = h.copy(remindMin = it) })
}

@Composable
fun HabitDetailScreen(nav: NavHostController, id: Long) {
    val dao = Graph.dao
    val extra = LocalExtra.current
    val habit by observe(null, id) { dao.habit(id) }
    val logs by observe(emptyList()) { dao.habitLogs() }
    var confirm by remember { mutableStateOf(false) }
    val h = habit ?: return
    val today = Dates.today()
    val color = Palette.item(h.color)
    val done = doneDays(h, logs)
    val mine = logs.filter { it.habitId == h.id }
    val s = HabitStats.summary(h.schedule(), done, today, h.createdDay)
    Screen(
        title = h.name,
        onBack = { nav.popBackStack() },
        actions = {
            IconButton(onClick = { nav.navigate(Routes.habitEdit(h.id)) }) { com.dasein.poryadok.ui.common.Icon(Icons.Default.Edit, "Изменить") }
            IconAction(Ic.trash, "Удалить") { confirm = true }
        },
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(
                h.schedule().describe() + if (h.target > 1) " · цель ${h.target} ${h.unit}" else "",
                color = extra.dim,
            )
            Gap()
            Row(modifier = Modifier.evenRow(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("${s.streak}", "серия, ${s.streakUnit}", Modifier.weight(1f).evenCell())
                Stat("${s.best}", "рекорд", Modifier.weight(1f).evenCell())
                Stat("${s.rate30}%", "за 30 дней", Modifier.weight(1f).evenCell())
                Stat("${s.totalDone}", "всего", Modifier.weight(1f).evenCell())
            }
            SectionTitle("Последние полгода")
            Tile {
                Heatmap(
                    mine.associate { it.day to (it.value / h.target.toFloat()) }, today, 26, color,
                )
            }
            SectionTitle("По месяцам")
            val months = (5 downTo 0).map { YearMonth.now().minusMonths(it.toLong()) }
            Tile {
                BarChart(
                    months.map { ym -> Dates.monthRange(ym).count { it in done }.toFloat() },
                    months.map { Dates.monthTitle(it).take(3) },
                    color, highlight = months.size - 1, format = { "${it.toInt()} дн." },
                )
            }
            SectionTitle("Отметить прошедшие дни")
            Tile {
                val start = today - 27
                (0 until 4).forEach { w ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        (0 until 7).forEach { d ->
                            val day = start + w * 7 + d
                            val v = mine.firstOrNull { it.day == day }?.value ?: 0
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                Box(
                                    Modifier.size(34.dp).clip(CircleShape)
                                        .background(if (v >= h.target) color else if (v > 0) color.copy(alpha = .35f) else extra.cardHigh)
                                        .clickable { io { Repo.tapHabit(h, day, v) } },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(Dates.day(day).dayOfMonth.toString(), fontSize = 12.sp, color = if (v >= h.target) Color(0xFF1B1812) else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }
            Gap(40.dp)
        }
    }
    if (confirm) ConfirmDialog("Удалить привычку?", "История отметок тоже удалится.", onDismiss = { confirm = false }) {
        io { Repo.deleteHabit(h) }
        nav.popBackStack()
    }
}
