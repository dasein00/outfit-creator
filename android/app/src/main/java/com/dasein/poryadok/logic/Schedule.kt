package com.dasein.poryadok.logic

import com.dasein.poryadok.data.CustomDay
import com.dasein.poryadok.data.DayKindTag
import com.dasein.poryadok.data.EventItem
import com.dasein.poryadok.data.HolidayRepo
import com.dasein.poryadok.data.ScheduleItem
import com.dasein.poryadok.data.TaskItem
import java.time.LocalDate

/**
 * «Расписание»: из чего складывается день. Источники — свой распорядок (повторяется по дням недели), события календаря
 * и свои дни (дни рождения, праздники), если у них отмечено «показывать в расписании», а также задачи дня (со связью с целями).
 * Чистая логика без Android — покрыта тестами.
 */
object Schedule {
    enum class Source { ROUTINE, EVENT, DAY, TASK }

    /** Строка расписания. [palette] — номер цвета из палитры (у событий и целей), [argb] — готовый цвет (если не 0). */
    data class Row(
        val source: Source,
        val id: Long,
        val title: String,
        val startMin: Int?,
        val endMin: Int?,
        val must: Boolean,
        val kind: String,
        val palette: Int = 0,
        val argb: Int = 0,
        val subtitle: String = "",
        val done: Boolean? = null,
        val goalId: Long? = null,
        val icon: String = "",
        val bgArgb: Int = 0,
    )

    data class DayPlan(val allDay: List<Row>, val must: List<Row>, val wish: List<Row>, val tasks: List<Row>) {
        val isEmpty get() = allDay.isEmpty() && must.isEmpty() && wish.isEmpty() && tasks.isEmpty()
        val size get() = allDay.size + must.size + wish.size + tasks.size
    }

    val KINDS = listOf(
        "work" to "Работа", "food" to "Еда", "sport" to "Спорт", "study" to "Учёба и чтение",
        "self" to "Уход и режим", "rest" to "Отдых", "sleep" to "Сон", "other" to "Другое",
    )
    fun kindLabel(code: String) = KINDS.firstOrNull { it.first == code }?.second ?: "Другое"

    val KIND_COLORS = mapOf(
        "work" to 0xFF8E7CC3.toInt(), "food" to 0xFFE6B566.toInt(), "sport" to 0xFFE07B6A.toInt(), "study" to 0xFF6FA8C9.toInt(),
        "self" to 0xFF8DBF9B.toInt(), "rest" to 0xFFD98FB0.toInt(), "sleep" to 0xFF7B7BC8.toInt(), "other" to 0xFF9A9A9A.toInt(),
        "birthday" to 0xFFE06A9A.toInt(), "holiday" to 0xFFE0A33A.toInt(), "special" to 0xFF58B8E0.toInt(), "task" to 0xFF9A9A9A.toInt(),
    )

    /** Номер дня недели: понедельник = 0 … воскресенье = 6 (день — число дней от 1970-01-01, четверг). */
    fun dowIndex(day: Long): Int = Math.floorMod(day + 3, 7L).toInt()

    fun maskOf(days: Collection<Int>): Int = days.fold(0) { m, d -> m or (1 shl d) }
    fun hasDay(mask: Int, dow: Int) = mask and (1 shl dow) != 0
    const val ALL_DAYS = 127
    const val WORK_DAYS = 31

    fun time(min: Int): String = "%02d:%02d".format(Math.floorMod(min, 1440) / 60, Math.floorMod(min, 1440) % 60)
    fun range(start: Int?, end: Int?): String = when {
        start == null -> "весь день"
        end == null || end == start -> time(start)
        else -> time(start) + "–" + time(end)
    }

    fun routineOn(items: List<ScheduleItem>, day: Long): List<Row> {
        val dow = dowIndex(day)
        return items.filter { it.active && hasDay(it.days, dow) }.map {
            Row(Source.ROUTINE, it.id, it.title, it.startMin, it.endMin, it.must, it.kind, argb = if (it.color != 0) it.color else (KIND_COLORS[it.kind] ?: KIND_COLORS.getValue("other")), subtitle = it.note, goalId = it.goalId, icon = it.icon, bgArgb = it.bg)
        }
    }

    fun eventsOn(events: List<EventItem>, day: Long): List<Row> =
        events.filter { it.inSchedule && occursOn(it.day, Repeat.of(it.repeat), day) }.map {
            Row(Source.EVENT, it.id, it.title, it.startMin, it.endMin, it.must, "event", palette = it.color, subtitle = it.location)
        }

    fun daysOn(custom: List<CustomDay>, day: Long): List<Row> {
        val date = LocalDate.ofEpochDay(day)
        return custom.filter { it.inSchedule && HolidayRepo.occurs(it, date) }.map {
            Row(Source.DAY, it.id, it.name, it.startMin, it.endMin, false, it.kind, argb = it.color, subtitle = HolidayRepo.customSubtitle(it, date))
        }
    }

    fun tasksOn(tasks: List<TaskItem>, day: Long, goalTitle: (Long) -> String?): List<Row> =
        tasks.filter { it.dueDay == day }.sortedWith(compareBy({ it.done }, { it.dueMin ?: Int.MAX_VALUE }, { it.sort })).map {
            Row(Source.TASK, it.id, it.title, it.dueMin, null, false, "task", subtitle = it.goalId?.let(goalTitle)?.let { g -> "Цель: $g" }.orEmpty(), done = it.done, goalId = it.goalId)
        }

    fun build(
        day: Long,
        routine: List<ScheduleItem>,
        events: List<EventItem>,
        custom: List<CustomDay>,
        tasks: List<TaskItem>,
        goalTitle: (Long) -> String? = { null },
    ): DayPlan {
        val timed = (routineOn(routine, day) + eventsOn(events, day) + daysOn(custom, day))
        val (withTime, allDay) = timed.partition { it.startMin != null }
        val sorted = withTime.sortedWith(compareBy({ it.startMin }, { it.endMin }))
        return DayPlan(
            allDay = allDay.sortedBy { it.title },
            must = sorted.filter { it.must },
            wish = sorted.filter { !it.must },
            tasks = tasksOn(tasks, day, goalTitle),
        )
    }

    /** Что идёт прямо сейчас (учитывается переход через полночь у «Сна 21:00–05:00»). */
    fun isNow(r: Row, nowMin: Int): Boolean {
        val s = r.startMin ?: return false
        val e = r.endMin ?: return false
        return if (e > s) nowMin in s until e else if (e < s) nowMin >= s || nowMin < e else false
    }

    /** Заготовка распорядка для пустого списка — владелица правит под себя. */
    fun sample(): List<ScheduleItem> = listOf(
        ScheduleItem(title = "Подъём, вода, мысли и план на день", kind = "self", startMin = 6 * 60, endMin = 7 * 60),
        ScheduleItem(title = "Завтрак и сборы", kind = "food", startMin = 7 * 60, endMin = 8 * 60),
        ScheduleItem(title = "Работа", kind = "work", startMin = 9 * 60, endMin = 13 * 60, days = WORK_DAYS, must = true),
        ScheduleItem(title = "Обед и прогулка", kind = "food", startMin = 13 * 60, endMin = 14 * 60),
        ScheduleItem(title = "Работа", kind = "work", startMin = 14 * 60, endMin = 18 * 60, days = WORK_DAYS, must = true),
        ScheduleItem(title = "Тренировка или прогулка", kind = "sport", startMin = 18 * 60, endMin = 19 * 60),
        ScheduleItem(title = "Ужин и отдых", kind = "food", startMin = 19 * 60, endMin = 20 * 60),
        ScheduleItem(title = "Обучение, чтение", kind = "study", startMin = 20 * 60, endMin = 21 * 60 + 30),
        ScheduleItem(title = "Подготовка ко сну", kind = "self", startMin = 21 * 60 + 30, endMin = 22 * 60 + 30),
        ScheduleItem(title = "Сон", kind = "sleep", startMin = 22 * 60 + 30, endMin = 6 * 60, must = true),
    )

    fun dayKindName(kind: String) = DayKindTag.names[kind] ?: ""
}
