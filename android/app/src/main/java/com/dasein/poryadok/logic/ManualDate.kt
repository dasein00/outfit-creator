package com.dasein.poryadok.logic

import java.time.LocalDate

/** Дата, набранная вручную: «05.11.2026», «5/11/2026», «5 11 2026» или подряд «05112026». Год — четыре цифры. */
object ManualDate {
    private val PARTS = Regex("""(\d{1,2})[.,/\- ](\d{1,2})[.,/\- ](\d{4})""")
    private val SOLID = Regex("""(\d{2})(\d{2})(\d{4})""")

    /** Номер дня от 1970-01-01 или null, если такой даты нет. */
    fun parse(text: String): Long? {
        val t = text.trim()
        val m = PARTS.matchEntire(t) ?: SOLID.matchEntire(t) ?: return null
        val (d, mo, y) = m.destructured
        if (y.toInt() !in 1900..2100) return null
        return runCatching { LocalDate.of(y.toInt(), mo.toInt(), d.toInt()).toEpochDay() }.getOrNull()
    }

    fun format(day: Long): String = LocalDate.ofEpochDay(day).let { "%02d.%02d.%04d".format(it.dayOfMonth, it.monthValue, it.year) }
}
