package com.dasein.poryadok.logic

import com.dasein.poryadok.data.CustomDay
import com.dasein.poryadok.data.DayKindTag
import com.dasein.poryadok.data.EventItem
import com.dasein.poryadok.data.ScheduleItem
import com.dasein.poryadok.data.TaskItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ScheduleTest {
    private val wed = LocalDate.of(2026, 12, 9).toEpochDay()   // среда
    private val sat = LocalDate.of(2026, 12, 12).toEpochDay()  // суббота

    @Test
    fun weekdayIndexStartsFromMonday() {
        assertEquals(2, Schedule.dowIndex(wed))
        assertEquals(5, Schedule.dowIndex(sat))
        assertEquals(3, Schedule.dowIndex(0)) // 1 января 1970 — четверг
        assertEquals(0, Schedule.dowIndex(LocalDate.of(2026, 12, 7).toEpochDay()))
    }

    @Test
    fun routineFollowsDaysMask() {
        val work = ScheduleItem(title = "Работа", startMin = 540, endMin = 780, days = Schedule.WORK_DAYS, must = true)
        val sleep = ScheduleItem(title = "Сон", kind = "sleep", startMin = 1350, endMin = 360)
        assertEquals(listOf("Работа", "Сон"), Schedule.routineOn(listOf(work, sleep), wed).map { it.title })
        assertEquals(listOf("Сон"), Schedule.routineOn(listOf(work, sleep), sat).map { it.title })
        assertTrue(Schedule.routineOn(listOf(work.copy(active = false)), wed).isEmpty())
    }

    @Test
    fun eventsAppearOnlyWhenMarkedAndOnTheirDay() {
        val marked = EventItem(id = 1, title = "Врач", day = wed, startMin = 600, endMin = 660, inSchedule = true, must = true)
        val notMarked = EventItem(id = 2, title = "Кино", day = wed, startMin = 1200, inSchedule = false)
        val daily = EventItem(id = 3, title = "Зарядка", day = wed - 3, startMin = 420, repeat = "daily", inSchedule = true)
        val rows = Schedule.eventsOn(listOf(marked, notMarked, daily), wed)
        assertEquals(listOf("Врач", "Зарядка"), rows.map { it.title })
        assertTrue(Schedule.eventsOn(listOf(marked), wed + 1).isEmpty())
    }

    @Test
    fun birthdaysAndHolidaysNeedTheFlagAndKeepTheirTime() {
        val bd = CustomDay(id = 1, name = "Анна", month = 12, day = 9, year = 1990, kind = DayKindTag.BIRTHDAY, inSchedule = true, startMin = 18 * 60, endMin = 21 * 60)
        val hidden = CustomDay(id = 2, name = "Скрытый", month = 12, day = 9, inSchedule = false)
        val noTime = CustomDay(id = 3, name = "Мой праздник", month = 12, day = 9, inSchedule = true)
        val other = CustomDay(id = 4, name = "Другой день", month = 12, day = 10, inSchedule = true)
        val plan = Schedule.build(wed, emptyList(), emptyList(), listOf(bd, hidden, noTime, other), emptyList())
        assertEquals(listOf("Мой праздник"), plan.allDay.map { it.title })
        assertEquals(listOf("Анна"), plan.wish.map { it.title })
        assertEquals("18:00–21:00", Schedule.range(plan.wish[0].startMin, plan.wish[0].endMin))
        assertEquals("исполняется 36 лет", plan.wish[0].subtitle)
    }

    @Test
    fun planIsGroupedAndSortedByTime() {
        val routine = listOf(
            ScheduleItem(title = "Ужин", kind = "food", startMin = 1080, endMin = 1140),
            ScheduleItem(title = "Работа", kind = "work", startMin = 480, endMin = 720, must = true),
            ScheduleItem(title = "Подъём", kind = "self", startMin = 300, endMin = 360),
        )
        val ev = EventItem(id = 5, title = "Встреча", day = wed, startMin = 400, endMin = 460, inSchedule = true, must = true)
        val plan = Schedule.build(wed, routine, listOf(ev), emptyList(), emptyList())
        assertEquals(listOf("Встреча", "Работа"), plan.must.map { it.title })
        assertEquals(listOf("Подъём", "Ужин"), plan.wish.map { it.title })
        assertEquals(4, plan.size)
    }

    @Test
    fun tasksOfTheDayCarryGoalTitleAndDoneLast() {
        val tasks = listOf(
            TaskItem(id = 1, title = "Готово", dueDay = wed, dueMin = 540, done = true),
            TaskItem(id = 2, title = "Бег", dueDay = wed, dueMin = 1000, goalId = 7),
            TaskItem(id = 3, title = "Позже", dueDay = wed + 1),
            TaskItem(id = 4, title = "Без времени", dueDay = wed),
        )
        val rows = Schedule.tasksOn(tasks, wed) { if (it == 7L) "Марафон" else null }
        assertEquals(listOf("Бег", "Без времени", "Готово"), rows.map { it.title })
        assertEquals("Цель: Марафон", rows[0].subtitle)
        assertEquals(true, rows[2].done)
    }

    @Test
    fun overnightItemIsCurrentAcrossMidnight() {
        val sleep = Schedule.routineOn(listOf(ScheduleItem(title = "Сон", kind = "sleep", startMin = 21 * 60, endMin = 5 * 60)), wed)[0]
        assertTrue(Schedule.isNow(sleep, 23 * 60))
        assertTrue(Schedule.isNow(sleep, 2 * 60))
        assertFalse(Schedule.isNow(sleep, 12 * 60))
    }

    @Test
    fun rangeFormatting() {
        assertEquals("05:00–06:00", Schedule.range(300, 360))
        assertEquals("09:30", Schedule.range(570, null))
        assertEquals("весь день", Schedule.range(null, null))
        assertEquals(31, Schedule.maskOf(listOf(0, 1, 2, 3, 4)))
    }
}
