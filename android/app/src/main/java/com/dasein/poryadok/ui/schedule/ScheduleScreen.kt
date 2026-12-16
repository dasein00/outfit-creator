@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dasein.poryadok.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Weekend
import androidx.compose.material.icons.filled.Work
import com.dasein.poryadok.ui.common.AlertDialog
import com.dasein.poryadok.ui.common.FloatingActionButton
import com.dasein.poryadok.ui.common.Icon
import com.dasein.poryadok.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import com.dasein.poryadok.ui.common.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.CustomDay
import com.dasein.poryadok.data.DayKindTag
import com.dasein.poryadok.data.Goal
import com.dasein.poryadok.data.ScheduleItem
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.Schedule
import com.dasein.poryadok.ui.Routes
import com.dasein.poryadok.ui.calendar.CustomDayDialog
import com.dasein.poryadok.ui.common.Button
import com.dasein.poryadok.ui.common.CheckDot
import com.dasein.poryadok.ui.common.DatePickDialog
import com.dasein.poryadok.ui.common.FieldButton
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.Hint
import com.dasein.poryadok.ui.common.OutlinedButton
import com.dasein.poryadok.ui.common.Pill
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.Segments
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import com.dasein.poryadok.ui.common.TextInput
import com.dasein.poryadok.ui.common.TimePickDialog
import com.dasein.poryadok.ui.common.UiState
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.cardViewport
import com.dasein.poryadok.ui.common.io
import com.dasein.poryadok.ui.common.innerRadius
import com.dasein.poryadok.ui.common.nestedRadius
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.theme.LocalExtra
import com.dasein.poryadok.ui.theme.Palette

private val DOW_SHORT = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

/** Значок строки расписания: по виду пункта, а у событий, дней и задач — по источнику. */
private fun iconFor(r: Schedule.Row): ImageVector = when (r.source) {
    Schedule.Source.EVENT -> Icons.Filled.Event
    Schedule.Source.TASK -> Icons.Filled.TaskAlt
    Schedule.Source.DAY -> when (r.kind) { DayKindTag.BIRTHDAY -> Icons.Filled.Cake; DayKindTag.HOLIDAY -> Icons.Filled.Celebration; else -> Icons.Filled.Star }
    Schedule.Source.ROUTINE -> when (r.kind) {
        "work" -> Icons.Filled.Work; "food" -> Icons.Filled.Restaurant; "sport" -> Icons.Filled.FitnessCenter; "study" -> Icons.Filled.MenuBook
        "self" -> Icons.Filled.Spa; "rest" -> Icons.Filled.Weekend; "sleep" -> Icons.Filled.Bedtime; else -> Icons.Filled.Star
    }
}

private fun colorOf(r: Schedule.Row): Color = if (r.argb != 0) Color(r.argb) else Palette.item(r.palette)

private fun daysText(mask: Int): String = when {
    mask == Schedule.ALL_DAYS -> "каждый день"
    mask == Schedule.WORK_DAYS -> "по будням"
    else -> (0..6).filter { Schedule.hasDay(mask, it) }.joinToString(", ") { DOW_SHORT[it] }
}

/** Данные расписания на день — общие для плашки на главной и для экрана. */
@Composable
private fun planOf(day: Long): Pair<Schedule.DayPlan, List<ScheduleItem>> {
    val routine by observe(emptyList()) { Graph.days.scheduleItems() }
    val events by observe(emptyList()) { Graph.dao.events() }
    val custom by observe(emptyList()) { Graph.days.customDays() }
    val tasks by observe(emptyList()) { Graph.dao.tasks() }
    val goals by observe(emptyList()) { Graph.dao.goals() }
    val plan = remember(day, routine, events, custom, tasks, goals) {
        Schedule.build(day, routine, events, custom, tasks) { id -> goals.firstOrNull { it.id == id }?.title }
    }
    return plan to routine
}

private fun toggleTask(id: Long) = io {
    val t = Graph.dao.taskNow(id) ?: return@io
    Graph.dao.upsertTask(if (t.done) t.copy(done = false, doneAt = null) else t.copy(done = true, doneAt = System.currentTimeMillis()))
}

/** Одна строка расписания: цветная плашка со штрихом слева, значок, название, время и пометка «обязательно». */
@Composable
private fun SchedRow(r: Schedule.Row, now: Boolean, onClick: (() -> Unit)?, onCheck: (() -> Unit)? = null) {
    val extra = LocalExtra.current
    val c = colorOf(r)
    val outerR = nestedRadius(14.dp)
    val shape = RoundedCornerShape(outerR)
    // Левые углы внутреннего фона — концентрические: общий центр дуг с внешней плашкой, полоска одной ширины по всему изгибу.
    val innerR = innerRadius(outerR, 5.dp)
    val innerShape = RoundedCornerShape(topStart = innerR, bottomStart = innerR, topEnd = outerR, bottomEnd = outerR)
    val surface = MaterialTheme.colorScheme.surface
    val base = if (r.bgArgb != 0) Color(r.bgArgb) else c.copy(alpha = .18f).compositeOver(surface)
    val bg = if (r.done == true) androidx.compose.ui.graphics.lerp(base, surface, .5f) else base
    // Оттиск слева: цветная подложка по форме плашки, поверх — фон, сдвинутый вправо, поэтому полоска изогнута по краю.
    Box(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(shape).background(c)
            .let { if (now) it.border(2.dp, MaterialTheme.colorScheme.primary, shape) else it },
    ) {
    Row(
        Modifier.fillMaxWidth().padding(start = 5.dp).clip(innerShape).background(bg, innerShape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (r.done != null) Box(Modifier.padding(start = 10.dp)) { CheckDot(r.done, c, onClick = { onCheck?.invoke() }, size = 22.dp) }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (r.done == null) {
                    if (r.icon.isNotBlank()) com.dasein.poryadok.ui.common.Glyph(r.icon, 20.dp, badge = false)
                    else Icon(iconFor(r), null, tint = c, modifier = Modifier.size(18.dp))
                    Box(Modifier.width(8.dp))
                }
                Text(
                    r.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (r.done == true) extra.dim else MaterialTheme.colorScheme.onSurface,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 0.dp)) {
                Text(
                    if (r.source == Schedule.Source.TASK) (r.startMin?.let { Schedule.time(it) } ?: "без времени") else Schedule.range(r.startMin, r.endMin),
                    fontSize = 12.sp, color = extra.dim,
                )
                if (r.must) {
                    Box(Modifier.padding(start = 8.dp).clip(RoundedCornerShape(50)).background(extra.warn.copy(alpha = .22f)).padding(horizontal = 8.dp, vertical = 1.dp)) {
                        Text("обязательно", fontSize = 11.sp, color = extra.warn)
                    }
                }
            }
            if (r.subtitle.isNotBlank()) Text(r.subtitle, fontSize = 11.sp, color = extra.dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(text, fontSize = 13.sp, color = LocalExtra.current.dim, modifier = Modifier.padding(top = 6.dp, bottom = 0.dp, start = 2.dp))
}

@Composable
private fun PlanRows(plan: Schedule.DayPlan, isToday: Boolean, onOpen: ((Schedule.Row) -> Unit)?) {
    val nowMin = remember { java.time.LocalTime.now().let { it.hour * 60 + it.minute } }
    fun now(r: Schedule.Row) = isToday && Schedule.isNow(r, nowMin)
    if (plan.allDay.isNotEmpty()) { GroupTitle("Весь день"); plan.allDay.forEach { SchedRow(it, false, onOpen?.let { f -> { f(it) } }) } }
    if (plan.must.isNotEmpty()) { GroupTitle("Обязательные"); plan.must.forEach { SchedRow(it, now(it), onOpen?.let { f -> { f(it) } }) } }
    if (plan.wish.isNotEmpty()) { GroupTitle("Желательные"); plan.wish.forEach { SchedRow(it, now(it), onOpen?.let { f -> { f(it) } }) } }
    if (plan.tasks.isNotEmpty()) {
        GroupTitle("Задачи на день")
        plan.tasks.forEach { SchedRow(it, false, onOpen?.let { f -> { f(it) } }, onCheck = { toggleTask(it.id) }) }
    }
}

/** Плашка «Расписание» внизу главной: сегодняшний день по группам; нажатие — раздел «Расписание». */
@Composable
fun ScheduleHomeCard(nav: NavHostController) {
    val ctx = LocalContext.current
    val extra = LocalExtra.current
    val today = Dates.today()
    val (plan, _) = planOf(today)
    var open by remember { mutableStateOf(UiState.str(ctx, "schedule_home_open", "1") == "1") }
    com.dasein.poryadok.ui.common.Tile(Modifier.padding(top = 14.dp), onClick = { nav.navigate(Routes.schedule(today)) }, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.dasein.poryadok.ui.common.Glyph("cal/00", 22.dp, badge = false)
            Text("  Расписание", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { nav.navigate(Routes.event(0, today)) }) { Text(btnLabel("+ событие")) }
            IconButton(modifier = Modifier.size(32.dp), onClick = { open = !open; UiState.setStr(ctx, "schedule_home_open", if (open) "1" else "0") }) {
                Icon(if (open) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp, if (open) "Свернуть" else "Развернуть", tint = extra.dim)
            }
        }
        if (open) {
            if (plan.isEmpty) Text("На сегодня пока пусто. Откройте раздел — там можно составить свой распорядок дня.", color = extra.dim, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
            else PlanRows(plan, true, null)
        } else if (!plan.isEmpty) Text("Дел на сегодня: ${plan.size}", color = extra.dim, fontSize = 13.sp)
        Text("Открыть день →", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Раздел «Расписание»: день по группам (с событиями, днями рождения, праздниками и задачами) и «Распорядок» — свой шаблон дня. */
@Composable
fun ScheduleScreen(nav: NavHostController, startDay: Long) {
    val extra = LocalExtra.current
    var day by remember { mutableStateOf(if (startDay >= 0) startDay else Dates.today()) }
    var tab by remember { mutableStateOf(0) }
    var pickDate by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    var editRoutine by remember { mutableStateOf<ScheduleItem?>(null) }
    var editDay by remember { mutableStateOf<CustomDay?>(null) }
    val (plan, routine) = planOf(day)
    val custom by observe(emptyList()) { Graph.days.customDays() }
    val goals by observe(emptyList()) { Graph.dao.goals() }
    val today = Dates.today()
    Screen(
        title = "Расписание",
        onBack = { nav.popBackStack() },
        fab = {
            FloatingActionButton(
                elevation = com.dasein.poryadok.ui.common.fabElevation(), onClick = { addMenu = true }, containerColor = com.dasein.poryadok.ui.common.fabColor(),
            ) { Icon(Icons.Default.Add, "Добавить") }
        },
    ) { pad ->
        LazyColumn(Modifier.cardViewport(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 96.dp)) {
            item(key = "tabs") { Gap(8.dp); Segments(listOf(0 to "День", 1 to "Распорядок"), tab, { tab = it }) }
            if (tab == 0) {
                item(key = "nav") {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { day -= 1 }) { Icon(Icons.Default.ChevronLeft, "Назад") }
                        TextButton(onClick = { pickDate = true }, modifier = Modifier.weight(1f)) {
                            Text("${Dates.weekdayShort(day)}, ${Dates.full(day)}" + if (day == today) " · сегодня" else "", fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(onClick = { day += 1 }) { Icon(Icons.Default.ChevronRight, "Вперёд") }
                    }
                    if (day != today) TextButton(onClick = { day = today }) { Text(btnLabel("К сегодняшнему дню")) }
                }
                item(key = "plan") {
                    if (plan.isEmpty) {
                        Text("На этот день ничего нет. Составьте распорядок во вкладке «Распорядок» или добавьте событие, день рождения, праздник или задачу кнопкой «+».", color = extra.dim, modifier = Modifier.padding(vertical = 24.dp))
                    } else PlanRows(plan, day == today) { r ->
                        when (r.source) {
                            Schedule.Source.ROUTINE -> editRoutine = routine.firstOrNull { it.id == r.id }
                            Schedule.Source.EVENT -> nav.navigate(Routes.event(r.id, day))
                            Schedule.Source.DAY -> editDay = custom.firstOrNull { it.id == r.id }
                            Schedule.Source.TASK -> nav.navigate(Routes.task(r.id, day))
                        }
                    }
                }
                item(key = "hint") {
                    Hint("schedule_day", "В расписание попадают: ваш распорядок, события календаря, дни рождения и праздники, у которых включено «Показывать в расписании», и задачи со сроком на этот день. Задачу можно отметить прямо здесь.", Modifier.padding(top = 14.dp))
                }
            } else {
                item(key = "routine") {
                    Gap(10.dp)
                    if (routine.isEmpty()) {
                        Text("Распорядок дня — то, что повторяется каждую неделю: подъём, работа, обед, сон. Он показывается в расписании каждого подходящего дня.", color = extra.dim, fontSize = 14.sp)
                        Gap(10.dp)
                        Button(onClick = { io { Schedule.sample().forEach { Graph.days.upsertScheduleItem(it) } } }, modifier = Modifier.fillMaxWidth()) { Text(btnLabel("Заполнить примером")) }
                        Gap(6.dp)
                    }
                    routine.sortedBy { it.startMin }.forEach { it ->
                        val row = Schedule.Row(
                            Schedule.Source.ROUTINE, it.id, it.title, it.startMin, it.endMin, it.must, it.kind, icon = it.icon, argb = if (it.color != 0) it.color else (Schedule.KIND_COLORS[it.kind] ?: 0xFF9A9A9A.toInt()), bgArgb = it.bg,
                            subtitle = daysText(it.days) + (it.goalId?.let { g -> goals.firstOrNull { x -> x.id == g }?.title }?.let { t -> " · цель: $t" } ?: "") + if (!it.active) " · выключено" else "",
                        )
                        SchedRow(row, false, onClick = { editRoutine = it })
                    }
                    Gap(8.dp)
                    OutlinedButton(onClick = { editRoutine = ScheduleItem(title = "", startMin = 9 * 60, endMin = 10 * 60) }, modifier = Modifier.fillMaxWidth()) { Text(btnLabel("+ пункт распорядка")) }
                }
            }
        }
    }
    if (pickDate) DatePickDialog(day, { pickDate = false }, { it?.let { d -> day = d } }, allowClear = false)
    editRoutine?.let { RoutineDialog(it, goals) { editRoutine = null } }
    editDay?.let { CustomDayDialog(it) { editDay = null } }
    if (addMenu) {
        AlertDialog(
            onDismissRequest = { addMenu = false },
            title = { Text("Добавить") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { addMenu = false; tab = 1; editRoutine = ScheduleItem(title = "", startMin = 9 * 60, endMin = 10 * 60) }, modifier = Modifier.fillMaxWidth()) { Text(btnLabel("Пункт распорядка")) }
                    OutlinedButton(onClick = { addMenu = false; nav.navigate(Routes.event(0, day)) }, modifier = Modifier.fillMaxWidth()) { Text(btnLabel("Событие")) }
                    OutlinedButton(onClick = { addMenu = false; val d = Dates.day(day); editDay = CustomDay(name = "", month = d.monthValue, day = d.dayOfMonth, kind = DayKindTag.BIRTHDAY, inSchedule = true) }, modifier = Modifier.fillMaxWidth()) { Text(btnLabel("День рождения")) }
                    OutlinedButton(onClick = { addMenu = false; val d = Dates.day(day); editDay = CustomDay(name = "", month = d.monthValue, day = d.dayOfMonth, kind = DayKindTag.HOLIDAY, inSchedule = true) }, modifier = Modifier.fillMaxWidth()) { Text(btnLabel("Свой праздник")) }
                    OutlinedButton(onClick = { addMenu = false; nav.navigate(Routes.task(0, day)) }, modifier = Modifier.fillMaxWidth()) { Text(btnLabel("Задача на этот день")) }
                }
            },
            confirmButton = { TextButton(onClick = { addMenu = false }) { Text(btnLabel("Закрыть")) } },
        )
    }
}

/** Пункт своего распорядка: название, вид, время, дни недели, «обязательное» и связь с целью. */
@Composable
private fun RoutineDialog(initial: ScheduleItem, goals: List<Goal>, onDismiss: () -> Unit) {
    val extra = LocalExtra.current
    var title by remember { mutableStateOf(initial.title) }
    var kind by remember { mutableStateOf(initial.kind) }
    var start by remember { mutableStateOf(initial.startMin) }
    var end by remember { mutableStateOf(initial.endMin) }
    var days by remember { mutableStateOf(initial.days) }
    var must by remember { mutableStateOf(initial.must) }
    var goalId by remember { mutableStateOf(initial.goalId) }
    var active by remember { mutableStateOf(initial.active) }
    var note by remember { mutableStateOf(initial.note) }
    var icon by remember { mutableStateOf(initial.icon) }
    var color by remember { mutableStateOf(initial.color) }
    var bg by remember { mutableStateOf(initial.bg) }
    var pick by remember { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Пункт распорядка" else "Изменить пункт") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TextInput(title, { title = it }, "Название")
                Text(btnLabel("Значок"), fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                com.dasein.poryadok.ui.common.EmojiPicker(icon) { icon = it }
                if (icon.isNotBlank()) TextButton(onClick = { icon = "" }) { Text(btnLabel("Убрать значок")) }
                Text(btnLabel("Цвет оттиска"), fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                Swatches(STRIPE_COLORS, color) { color = it }
                Text(btnLabel("Цвет фона"), fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                Swatches(BG_COLORS, bg) { bg = it }
                Text(btnLabel("Вид"), fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Schedule.KINDS.forEach { (k, n) -> Pill(n, kind == k) { kind = k } }
                }
                Gap(10.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FieldButton("Начало", Schedule.time(start), Modifier.weight(1f)) { pick = 1 }
                    FieldButton("Конец", Schedule.time(end), Modifier.weight(1f)) { pick = 2 }
                }
                if (end < start) Text("Конец раньше начала — пункт переходит через полночь.", fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 4.dp))
                Text(btnLabel("Дни недели"), fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DOW_SHORT.forEachIndexed { i, n -> Pill(n, Schedule.hasDay(days, i)) { days = days xor (1 shl i) } }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Pill("Каждый день", days == Schedule.ALL_DAYS) { days = Schedule.ALL_DAYS }
                    Pill("Будни", days == Schedule.WORK_DAYS) { days = Schedule.WORK_DAYS }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text(btnLabel("Обязательное"), Modifier.weight(1f)); Switch(must, { must = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(btnLabel("Включено"), Modifier.weight(1f)); Switch(active, { active = it })
                }
                val open = goals.filter { !it.done }
                if (open.isNotEmpty()) {
                    Text(btnLabel("Связать с целью"), fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Без цели", goalId == null) { goalId = null }
                        open.take(10).forEach { g -> Pill(g.title, goalId == g.id) { goalId = g.id } }
                    }
                }
                Gap(8.dp)
                TextInput(note, { note = it }, "Заметка", singleLine = false)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (title.isBlank() || days == 0) return@TextButton
                val cur = initial.copy(title = title.trim(), kind = kind, startMin = start, endMin = end, days = days, must = must, goalId = goalId, active = active, note = note.trim(), icon = icon, color = color, bg = bg)
                io { Graph.days.upsertScheduleItem(cur) }
                onDismiss()
            }) { Text(btnLabel("Сохранить")) }
        },
        dismissButton = {
            com.dasein.poryadok.ui.common.ButtonsRow {
                if (initial.id != 0L) TextButton(onClick = { io { Graph.days.deleteScheduleItem(initial) }; onDismiss() }) { Text(btnLabel("Удалить"), color = extra.danger) }
                TextButton(onClick = onDismiss) { Text(btnLabel("Отмена")) }
            }
        },
    )
    if (pick == 1) TimePickDialog(start, { pick = 0 }, { m -> if (m != null) { val dur = (end - start).let { if (it <= 0) it + 1440 else it }; start = m; end = (m + dur) % 1440 } }, allowClear = false)
    if (pick == 2) TimePickDialog(end, { pick = 0 }, { m -> if (m != null) end = m }, allowClear = false)
}

private val STRIPE_COLORS = listOf(0xFF7BC4A0, 0xFFE9B872, 0xFF9C8FD8, 0xFF6FA3D6, 0xFFE57B7B, 0xFFE58FB5, 0xFF8FD1D8, 0xFFB5C76A, 0xFFC9A27A, 0xFF9A9A9A).map { it.toInt() }
private val BG_COLORS = listOf(0xFF39413F, 0xFF473D3A, 0xFF383550, 0xFF323A4C, 0xFF4A3638, 0xFF4A3744, 0xFF2F4448, 0xFF3F4630, 0xFF2B2B31, 0xFF4A4A52).map { it.toInt() }

/** Ряд цветных кружков: первый — «как по умолчанию», остальные — выбранный цвет. */
@Composable
private fun Swatches(colors: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    val extra = LocalExtra.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf(0) + colors).forEach { c ->
            val on = c == selected
            Box(
                Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(if (c == 0) extra.cardHigh else Color(c))
                    .border(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else extra.line, androidx.compose.foundation.shape.CircleShape)
                    .clickable { onPick(c) },
                contentAlignment = Alignment.Center,
            ) { if (c == 0) Text("А", fontSize = 11.sp, color = extra.dim) }
        }
    }
}
