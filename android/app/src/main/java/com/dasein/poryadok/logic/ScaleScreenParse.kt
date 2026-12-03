package com.dasein.poryadok.logic

/**
 * Разбор текста со скриншота приложения весов (Fitdays и похожих): строки, распознанные на телефоне,
 * → показатели взвешивания. Подписи ищутся на английском и русском; русские буквы, похожие на латинские
 * (В, Е, К, М, Н, О, Р, С, Т, Х, А), распознаются как латинские — поэтому ключи сравниваются в «похожем» виде.
 * Если подписи не нашлись, показатели угадываются по единицам и правдоподобным диапазонам.
 * Результат всегда показывается в форме для проверки перед сохранением.
 */
object ScaleScreenParse {
    data class Result(
        val weight: Double? = null,
        val bmi: Double? = null,
        val fatPct: Double? = null,
        val musclePct: Double? = null,
        val muscleKg: Double? = null,
        val waterPct: Double? = null,
        val proteinPct: Double? = null,
        val boneKg: Double? = null,
        val visceral: Double? = null,
        val bmr: Double? = null,
        val metabolicAge: Double? = null,
        val subcutaneousPct: Double? = null,
        val leanKg: Double? = null,
        /** Время замера из шапки отчёта (мс), если распознано. */
        val at: Long? = null,
        val heartRate: Double? = null,
        val idealWeight: Double? = null,
        val cardiacIndex: Double? = null,
        val details: Map<String, Double> = emptyMap(),
    ) {
        val found get() = listOf(weight, fatPct, musclePct, muscleKg, waterPct, proteinPct, boneKg, visceral, bmr, metabolicAge, subcutaneousPct).count { it != null }
    }

    private val LOOK = mapOf(
        'а' to 'a', 'в' to 'b', 'е' to 'e', 'ё' to 'e', 'к' to 'k', 'м' to 'm', 'н' to 'h', 'о' to 'o', 'р' to 'p', 'с' to 'c',
        'т' to 't', 'у' to 'y', 'х' to 'x', 'и' to 'u', 'й' to 'u', 'з' to '3', 'п' to 'n', 'л' to 'n', 'ь' to 'b', 'ы' to 'b', 'г' to 'r',
    )

    /** Нижний регистр и «похожие» латинские буквы вместо кириллицы — чтобы «Вес» совпал и с «Вес», и с «Bec». */
    fun look(s: String): String = s.lowercase().map { LOOK[it] ?: it }.joinToString("")

    private enum class Unit { KG, PCT, KCAL, BPM, NONE }

    private data class Num(val value: Double, val unit: Unit, val label: String)

    /** Отдельно стоящее число (не внутри слова: «6e3», «Bo3pacT» — это буквы, распознанные цифрами) и единица после него. */
    private val NUM = Regex("""(?<![\p{L}\d.,])([-−]?\d{1,4}(?:[.,]\d{1,2})?)\s*(kg|кг|kr|kq|ka|%|kcal|ккал|kkan|kkal|кал|cal|bpm|[lл]/[a-zа-я]+)?(?![\p{L}\d]|[.,]\d)""", RegexOption.IGNORE_CASE)

    private fun unitOf(u: String?): Unit = when (u?.lowercase()) {
        null, "" -> Unit.NONE
        "l/min", "л/мин" -> Unit.NONE
        "%" -> Unit.PCT
        "kg", "кг", "kr", "kq", "ka" -> Unit.KG
        "bpm" -> Unit.BPM
        else -> Unit.KCAL
    }

    /** Ключи подписей. Английские — как в Fitdays на английском, русские — как в русском интерфейсе. */
    private val KEYS = mapOf(
        "weight" to listOf("weight", "вес"),
        "bmi" to listOf("bmi", "имт", "индекс массы"),
        "subcut" to listOf("subcutaneous", "подкож"),
        "visceral" to listOf("visceral", "висцер", "внутренн"),
        "fat" to listOf("body fat", "fat rate", "fat %", "fat", "жир"),
        "lean" to listOf("fat-free", "fat free", "lean", "без жира", "безжир"),
        "musclePct" to listOf("skeletal", "скелет"),
        "muscleKg" to listOf("muscle mass", "muscle", "мышеч", "мышц"),
        "water" to listOf("water", "moisture", "вода", "воды", "влаг"),
        "protein" to listOf("protein", "белок", "белк", "протеин"),
        "bone" to listOf("bone", "кост"),
        "bmr" to listOf("bmr", "basal", "metabolic rate", "обмен", "метаболизм"),
        "age" to listOf("body age", "metabolic age", "age", "возраст"),
    )

    private fun keyOf(label: String): String? {
        val l = look(label)
        // Порядок важен: «подкожный жир» и «висцеральный жир» раньше просто «жира», «метаболический возраст» — раньше «обмена».
        val order = listOf("subcut", "visceral", "lean", "musclePct", "age", "bmr", "fat", "muscleKg", "water", "protein", "bone", "bmi", "weight")
        return order.firstOrNull { k -> KEYS.getValue(k).any { look(it) in l } }
    }

    private fun parseNum(s: String) = s.replace(',', '.').replace('−', '-').toDoubleOrNull()

    /** Числа с подписями: подпись — текст в той же строке перед числом, а если его нет — предыдущая строка. */
    private fun numbers(lines: List<String>): List<Num> {
        val out = mutableListOf<Num>()
        lines.forEachIndexed { i, raw ->
            val line = raw.trim()
            NUM.findAll(line).forEach { m ->
                val v = parseNum(m.groupValues[1]) ?: return@forEach
                val before = line.substring(0, m.range.first).trim()
                val label = before.ifBlank { lines.getOrNull(i - 1)?.takeIf { p -> NUM.find(p) == null }.orEmpty() }
                out += Num(v, unitOf(m.groupValues[2]), label)
            }
        }
        // Время и даты (12:30, 07.10.2026) не показатели.
        return out.filter { !(it.unit == Unit.NONE && it.value > 2100) }
    }

    /** Строка отчёта Fitdays: показатель, единица, допустимые значения. */
    private class Slot(val key: String, val unit: Unit, val range: ClosedFloatingPointRange<Double>)

    /** Порядок строк в отчёте Fitdays («Поделиться» результатом взвешивания). */
    private val FITDAYS = listOf(
        Slot("weight", Unit.KG, 20.0..300.0), Slot("bmi", Unit.NONE, 10.0..70.0), Slot("fat", Unit.PCT, 2.0..70.0),
        Slot("fatKg", Unit.KG, 1.0..200.0), Slot("lean", Unit.KG, 15.0..200.0), Slot("hr", Unit.BPM, 30.0..220.0),
        Slot("cardiac", Unit.NONE, 0.5..10.0), Slot("muscleKg", Unit.KG, 10.0..150.0), Slot("muscleRate", Unit.PCT, 20.0..95.0),
        Slot("musclePct", Unit.PCT, 15.0..75.0), Slot("bone", Unit.KG, 0.5..8.0), Slot("proteinKg", Unit.KG, 2.0..40.0),
        Slot("protein", Unit.PCT, 5.0..35.0), Slot("waterKg", Unit.KG, 10.0..120.0), Slot("water", Unit.PCT, 20.0..80.0),
        Slot("subcut", Unit.PCT, 2.0..60.0), Slot("visceral", Unit.NONE, 1.0..40.0), Slot("bmr", Unit.KCAL, 700.0..4000.0),
        Slot("age", Unit.NONE, 10.0..110.0), Slot("ideal", Unit.KG, 20.0..200.0),
    )

    private fun fits(n: Num, s: Slot) = n.value in s.range && (n.unit == s.unit || n.unit == Unit.NONE)

    /** Порядок показателей в нынешнем отчёте (и списком, и плитками): вес без жира перенесён вниз, после БМР. */
    private val CURRENT = listOf(
        "weight", "bmi", "fat", "fatKg", "muscleRate", "muscleKg", "musclePct", "bone",
        "protein", "proteinKg", "water", "waterKg", "subcut", "visceral", "age", "bmr", "lean", "ideal", "hr", "cardiac",
    ).map { key -> FITDAYS.single { it.key == key } }

    /** Пары «килограммы — доля от веса»: по ним проверяется, что числа встали на свои места. */
    private val SHARES = listOf("fatKg" to "fat", "muscleKg" to "muscleRate", "proteinKg" to "protein", "waterKg" to "water")

    private class Match(val values: Map<String, Double>, val last: Int, val checks: Int, val score: Double)

    private fun near(a: Double, b: Double, tolerance: Double) = kotlin.math.abs(a - b) <= tolerance

    /**
     * Накладывает числа отчёта на порядок строк [order], начиная с веса в позиции [start]: любое число можно
     * пропустить (мусор от значков), и любую строку тоже (не распозналась). Побеждает вариант, где совпало больше
     * строк с подходящими единицами и сходится арифметика веса.
     */
    private fun align(nums: List<Num>, start: Int, order: List<Slot>): Match {
        val weight = nums[start].value
        val rest = nums.subList(start + 1, nums.size)
        val slots = order.drop(1)
        fun points(n: Num, s: Slot): Double {
            if (!fits(n, s)) return -1.0
            // Доля от веса должна соответствовать какой-то массе в отчёте — отсекает перепутанные строки.
            return if (n.unit == s.unit) 3.0 else 1.5
        }
        val best = Array(rest.size + 1) { DoubleArray(slots.size + 1) }
        for (i in rest.indices.reversed()) for (j in slots.indices.reversed()) {
            var v = maxOf(best[i + 1][j] - 0.01, best[i][j + 1])
            val p = points(rest[i], slots[j])
            if (p > 0) v = maxOf(v, p + best[i + 1][j + 1])
            best[i][j] = v
        }
        val out = linkedMapOf("weight" to weight)
        var i = 0
        var j = 0
        var last = start
        while (i < rest.size && j < slots.size) {
            val p = points(rest[i], slots[j])
            when {
                p > 0 && best[i][j] == p + best[i + 1][j + 1] -> {
                    out[slots[j].key] = rest[i].value
                    last = start + 1 + i
                    i++
                    j++
                }
                best[i][j] == best[i][j + 1] -> j++
                else -> i++
            }
        }
        var checks = 0
        var errors = 0
        SHARES.forEach { (kg, pct) ->
            val k = out[kg]
            val s = out[pct]
            if (k != null && s != null) { if (near(k / weight * 100, s, 0.6)) checks++ else errors++ }
        }
        val fatKg = out["fatKg"]
        val lean = out["lean"]
        if (fatKg != null && lean != null) { if (near(fatKg + lean, weight, 0.5)) checks++ else errors++ }
        return Match(out, last, checks, best[0][0] + checks * 4 - errors * 4)
    }

    /**
     * Отчёт Fitdays: русские подписи распознаются плохо, зато строки всегда в одном порядке, а числа — с единицами.
     * Пробуются оба порядка строк (нынешний и прежний) и все возможные начала; отчётом считается только вариант,
     * где сходится арифметика («доля жира = масса жира / вес», «жир + без жира = вес» и такие же для мышц, воды, белка).
     */
    fun parseFitdays(lines: List<String>): Map<String, Double> {
        val nums = numbers(lines.filter { !Regex("""\d{1,2}:\d{2}""").containsMatchIn(it) && !Regex("""\d{1,2}[./-]\d{1,2}[./-]\d{2,4}""").containsMatchIn(it) })
        var best: Match? = null
        var bestStart = 0
        var current = false
        nums.indices.filter { fits(nums[it], FITDAYS[0]) }.forEach { start ->
            listOf(CURRENT, FITDAYS).forEach { order ->
                val m = align(nums, start, order)
                if (m.checks >= 1 && m.values.size >= 6 && m.score > (best?.score ?: 0.0)) {
                    best = m
                    bestStart = start
                    current = order === CURRENT
                }
            }
        }
        val match = best ?: return emptyMap()
        val out = LinkedHashMap(match.values)
        val weight = out.getValue("weight")
        // Не сошедшиеся с весом пары не подставляем: лучше пустое поле, чем чужое число.
        SHARES.forEach { (kg, pct) ->
            val k = out[kg]
            val s = out[pct]
            if (k != null && s != null && !near(k / weight * 100, s, 1.0)) { out.remove(kg); out.remove(pct) }
        }
        balance(nums, weight, out)
        if (current) target(nums.drop(match.last + 1), weight, out)
        return out
    }

    /** «Данные равновесия»: две массы, в сумме дающие вес, и две доли, в сумме 100 %. */
    private fun balance(nums: List<Num>, weight: Double, out: MutableMap<String, Double>) {
        fun pair(unit: Unit, total: Double, ok: (Double) -> Boolean): Pair<Double, Double>? =
            nums.filter { it.unit == unit && ok(it.value) }.zipWithNext()
                .firstOrNull { (a, b) -> near(a.value + b.value, total, 0.25) }?.let { (a, b) -> a.value to b.value }
        pair(Unit.KG, weight) { it in weight * 0.3..weight * 0.7 }?.let { (l, r) -> out["leftKg"] = l; out["rightKg"] = r }
        pair(Unit.PCT, 100.0) { it in 30.0..70.0 }?.let { (l, r) -> out["leftPct"] = l; out["rightPct"] = r }
    }

    /** «Рекомендуемый целевой вес» и под ним «Контроль веса / жира / мышц» (знак минус может не распознаться). */
    private fun target(tail: List<Num>, weight: Double, out: MutableMap<String, Double>) {
        val kg = tail.filter { it.unit == Unit.KG }
        val i = kg.indexOfFirst { it.value in 20.0..300.0 }
        if (i < 0) return
        val goal = kg[i].value
        out["targetKg"] = goal
        val controls = kg.drop(i + 1)
        val first = controls.firstOrNull() ?: return
        val need = goal - weight
        if (!near(kotlin.math.abs(first.value), kotlin.math.abs(need), 0.3)) return
        val sign = if (need < 0) -1 else 1
        out["weightControl"] = sign * kotlin.math.abs(first.value)
        controls.getOrNull(1)?.let { out["fatControl"] = sign * kotlin.math.abs(it.value) }
        controls.getOrNull(2)?.let { out["muscleControl"] = it.value }
    }

    /** Время из шапки отчёта: «06:31 08/10/2026» (день/месяц/год). */
    fun timeOf(lines: List<String>): Long? {
        val date = """(\d{1,2})[./-](\d{1,2})[./-](\d{4})"""
        val time = """(\d{1,2}):(\d{2})"""
        val values = lines.firstNotNullOfOrNull { line ->
            Regex("$time\\D{0,3}$date").find(line)?.groupValues?.drop(1)
                ?: Regex("$date\\D{0,3}$time").find(line)?.groupValues?.let { listOf(it[4], it[5], it[1], it[2], it[3]) }
        } ?: return null
        val (h, mi, d, mo, y) = values
        return runCatching {
            java.time.LocalDateTime.of(y.toInt(), mo.toInt(), d.toInt(), h.toInt(), mi.toInt())
                .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull()
    }

    fun parse(lines: List<String>): Result {
        val f = parseFitdays(lines)
        val generic = parseGeneric(lines)
        if (f.isEmpty()) return generic.copy(at = timeOf(lines))
        return Result(
            weight = f["weight"] ?: generic.weight, bmi = f["bmi"] ?: generic.bmi, fatPct = f["fat"] ?: generic.fatPct,
            musclePct = f["musclePct"], muscleKg = f["muscleKg"], waterPct = f["water"], proteinPct = f["protein"],
            boneKg = f["bone"], visceral = f["visceral"], bmr = f["bmr"], metabolicAge = f["age"], subcutaneousPct = f["subcut"],
            leanKg = f["lean"], at = timeOf(lines), heartRate = f["hr"], idealWeight = f["ideal"], cardiacIndex = f["cardiac"], details = f,
        )
    }

    private fun parseGeneric(lines: List<String>): Result {
        val nums = numbers(lines.filter { !Regex("""\d{1,2}:\d{2}""").containsMatchIn(it) && !Regex("""\d{2}[./-]\d{2}[./-]\d{2,4}""").containsMatchIn(it) })
        val byKey = LinkedHashMap<String, Num>()
        nums.forEach { n -> keyOf(n.label)?.let { k -> if (k !in byKey) byKey[k] = n } }

        fun v(k: String, ok: (Num) -> Boolean): Double? = byKey[k]?.takeIf(ok)?.value
        var weight = v("weight") { it.value in 20.0..300.0 && it.unit != Unit.PCT }
        var fat = v("fat") { it.value in 2.0..70.0 && it.unit != Unit.KG }
        var water = v("water") { it.value in 20.0..80.0 && it.unit != Unit.KG }
        var protein = v("protein") { it.value in 5.0..35.0 && it.unit != Unit.KG }
        var bone = v("bone") { it.value in 0.5..8.0 }
        var bmr = v("bmr") { it.value in 700.0..4000.0 }
        val muscleKg = v("muscleKg") { it.unit != Unit.PCT && it.value in 10.0..150.0 }
        val musclePct = v("musclePct") { it.unit != Unit.KG && it.value in 15.0..75.0 }
        val visceral = v("visceral") { it.value in 1.0..40.0 && it.unit == Unit.NONE }
        val age = v("age") { it.value in 10.0..110.0 && it.unit == Unit.NONE }
        val subcut = v("subcut") { it.value in 2.0..60.0 && it.unit != Unit.KG }
        val lean = v("lean") { it.unit != Unit.PCT && it.value in 15.0..200.0 }
        val bmi = v("bmi") { it.value in 10.0..70.0 && it.unit == Unit.NONE }

        // Без подписей: по единицам и диапазонам.
        val used = byKey.values.toSet()
        val free = nums.filter { it !in used }
        if (weight == null) weight = free.filter { it.unit == Unit.KG && it.value in 20.0..300.0 }.maxByOrNull { it.value }?.value
        if (bmr == null) bmr = free.firstOrNull { it.unit == Unit.KCAL && it.value in 700.0..4000.0 }?.value
        if (bone == null) bone = free.firstOrNull { it.unit == Unit.KG && it.value in 0.5..8.0 }?.value
        val pcts = free.filter { it.unit == Unit.PCT }.map { it.value }
        if (fat == null) fat = pcts.firstOrNull { it in 3.0..60.0 }
        if (water == null) water = pcts.firstOrNull { it in 35.0..80.0 && it != fat }
        if (protein == null) protein = pcts.firstOrNull { it in 8.0..30.0 && it != fat }
        return Result(weight, bmi, fat, musclePct, muscleKg, water, protein, bone, visceral, bmr, age, subcut, lean)
    }
}
