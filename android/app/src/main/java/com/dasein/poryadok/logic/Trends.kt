package com.dasein.poryadok.logic

/**
 * Раздел «Тенденции»: какие показатели можно листать, окна «Неделя / Месяц / Год»
 * и значения по дням. Чистая логика без Android — проверяется тестами.
 */
object Trends {
    enum class Period { WEEK, MONTH, YEAR, CUSTOM }

    enum class DayPart(val label: String, val hours: IntRange) {
        ALL("Весь день", 0..23), MORNING("Утро", 4..11), DAY("День", 12..17), EVENING("Вечер", 18..27);

        fun has(hour: Int) = this == ALL || hour in hours || hour + 24 in hours
    }

    /** Один замер: основные показатели и то, что весы дали отдельно (имеет приоритет над расчётом). */
    data class Input(
        val day: Long,
        val at: Long,
        val hour: Int,
        val reading: BodyReading,
        val fatKg: Double? = null,
        val muscleRate: Double? = null,
        val proteinKg: Double? = null,
        val waterKg: Double? = null,
        val heartRate: Double? = null,
        val cardiacIndex: Double? = null,
    )

    /** goodDown — снижение показателя считается улучшением; null — без оценки. */
    data class Metric(val key: String, val title: String, val unit: String, val decimals: Int, val goodDown: Boolean?)

    /** Порядок карусели. */
    val METRICS = listOf(
        Metric("weight", "Вес", "кг", 1, true),
        Metric("bmi", "ИМТ", "", 1, true),
        Metric("fat", "Жир", "%", 1, true),
        Metric("fatKg", "Жировая масса", "кг", 1, true),
        Metric("muscleRate", "Доля мышц", "%", 1, false),
        Metric("muscleKg", "Мышечная масса", "кг", 1, false),
        Metric("skeletal", "Скелетная мускулатура", "%", 1, false),
        Metric("skeletalKg", "Скелетные мышцы", "кг", 1, false),
        Metric("bone", "Костная масса", "кг", 2, false),
        Metric("protein", "Белок", "%", 1, false),
        Metric("proteinKg", "Белковая масса", "кг", 1, false),
        Metric("water", "Вода", "%", 1, false),
        Metric("waterKg", "Вес воды", "кг", 1, false),
        Metric("subcut", "Подкожный жир", "%", 1, true),
        Metric("visceral", "Висцеральный жир", "", 0, true),
        Metric("metaAge", "Возраст тела", "лет", 0, true),
        Metric("bmr", "Базовый обмен", "ккал", 0, false),
        Metric("lean", "Безжировая масса", "кг", 1, false),
        Metric("obesity", "Тучность", "%", 1, true),
        Metric("heartRate", "Пульс", "уд/мин", 0, null),
        Metric("cardiac", "Сердечный индекс", "л/мин/м²", 1, null),
    )

    fun metric(key: String): Metric = METRICS.firstOrNull { it.key == key } ?: METRICS.first()

    private fun views(i: Input, p: Person) = BodyComp.metrics(i.reading, p).associateBy { it.key }

    fun value(key: String, i: Input, p: Person): Double? = when (key) {
        "heartRate" -> i.heartRate
        "cardiac" -> i.cardiacIndex
        "fatKg" -> i.fatKg ?: views(i, p)[key]?.value
        "muscleRate" -> i.muscleRate ?: views(i, p)[key]?.value
        "waterKg" -> i.waterKg ?: views(i, p)[key]?.value
        "proteinKg" -> i.proteinKg ?: i.reading.proteinPct?.let { i.reading.weight * it / 100 }
        else -> views(i, p)[key]?.value
    }

    /** Показатели, для которых есть хотя бы одно значение. */
    fun available(inputs: List<Input>, p: Person): List<Metric> =
        METRICS.filter { m -> m.key == "weight" || inputs.any { value(m.key, it, p) != null } }

    /**
     * Шкала нормы для замера [i]. Для килограммов жира, воды и белка — та же шкала процентов,
     * пересчитанная на вес. null — общей нормы нет, и мы её не придумываем.
     */
    fun scale(key: String, i: Input, p: Person): Scale? {
        val v = views(i, p)
        fun kg(pct: Scale?) = pct?.let { s -> Scale(s.bounds.map { it * i.reading.weight / 100 }, s.labels, s.tones) }
        return when (key) {
            "fatKg" -> kg(v["fat"]?.scale)
            "waterKg" -> kg(v["water"]?.scale)
            "proteinKg" -> kg(v["protein"]?.scale)
            // Пульс в покое 60–100 уд/мин — American Heart Association.
            "heartRate" -> Scale(listOf(60.0, 100.5), listOf("Низкий", "Здоровый", "Высокий"), listOf(Tone.BLUE, Tone.GREEN, Tone.YELLOW))
            // Сердечный индекс в покое 2,5–4,0 л/мин/м².
            "cardiac" -> Scale(listOf(2.5, 4.05), listOf("Низкий", "Здоровый", "Высокий"), listOf(Tone.BLUE, Tone.GREEN, Tone.YELLOW))
            else -> v[key]?.scale
        }
    }

    fun about(key: String, i: Input, p: Person): String = when (key) {
        "proteinKg" -> "Масса белка в теле в килограммах. Белок — строительный материал мышц, кожи, органов и ферментов; поддерживают его питание и силовые нагрузки."
        "heartRate" -> "Пульс в покое — число ударов сердца в минуту. Обычно 60–100; у тренированных людей бывает ниже. Весы измеряют его приблизительно: сравнивайте замеры в спокойном состоянии."
        "cardiac" -> "Сердечный индекс — объём крови, который сердце перекачивает за минуту, на квадратный метр поверхности тела. В покое обычно 2,5–4,0. Оценка бытовых весов грубая и диагнозом не является."
        else -> views(i, p)[key]?.about.orEmpty()
    }

    /** Окно периода, [shift] окон назад от [anchor] (обычно дня последнего замера). */
    fun window(period: Period, anchor: Long, shift: Int, customFrom: Long = anchor - 29, customTo: Long = anchor): LongRange {
        val end = Dates.day(anchor)
        fun back(n: Long): java.time.LocalDate = when (period) {
            Period.WEEK -> end.minusWeeks(n)
            Period.MONTH -> end.minusMonths(n)
            Period.YEAR -> end.minusYears(n)
            Period.CUSTOM -> end
        }
        if (period == Period.CUSTOM) {
            val to = maxOf(customFrom, customTo)
            val len = to - customFrom + 1
            return (customFrom - len * shift)..(to - len * shift)
        }
        return (back(shift + 1L).toEpochDay() + 1)..back(shift.toLong()).toEpochDay()
    }

    /** По одному значению на день — последнее за день. [inputs] — по возрастанию времени. */
    fun daily(key: String, inputs: List<Input>, p: Person, part: DayPart = DayPart.ALL): List<Pair<Long, Double>> {
        val out = sortedMapOf<Long, Double>()
        inputs.forEach { i -> if (part.has(i.hour)) value(key, i, p)?.let { out[i.day] = it } }
        return out.map { it.key to it.value }
    }

    /** Последний замер окна, где есть показатель, и предыдущий перед ним (в том числе из прошлых периодов). */
    fun lastTwo(key: String, inputs: List<Input>, p: Person, window: LongRange, part: DayPart = DayPart.ALL): Pair<Input?, Input?> {
        val with = inputs.filter { part.has(it.hour) && value(key, it, p) != null }
        val i = with.indexOfLast { it.day in window }
        return if (i < 0) null to null else with[i] to with.getOrNull(i - 1)
    }
}
