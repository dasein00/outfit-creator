package com.dasein.poryadok.logic

/** Дни выбранного периода для графиков: последние [kind] дней или свои даты (kind = 0). Не больше [MAX] дней. */
object PeriodRange {
    const val MAX = 366

    fun days(kind: Int, from: Long, to: Long, today: Long): List<Long> {
        if (kind > 0) return ((kind - 1) downTo 0).map { today - it }
        val end = minOf(maxOf(from, to), today)
        val start = maxOf(minOf(from, to), end - (MAX - 1))
        return (start..end).toList()
    }
}
