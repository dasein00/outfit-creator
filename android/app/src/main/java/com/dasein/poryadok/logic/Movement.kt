package com.dasein.poryadok.logic

import com.dasein.poryadok.data.Settings
import kotlin.math.roundToInt

/** История интервалов хранится по дням. Повторное чтение Health Connect заменяет весь день. */
object Movement {
    private fun record(history: String, day: Long) =
        history.splitToSequence(';').firstOrNull { it.startsWith("$day:") }?.substringAfter(':').orEmpty()

    private fun replace(history: String, day: Long, values: String): String {
        val records = history.split(';').filter {
            val date = it.substringBefore(':').toLongOrNull()
            date != null && date != day && date > Dates.today() - StepHours.KEEP
        }
        return (records + "$day:$values").joinToString(";")
    }

    fun saveMinutes(history: String, day: Long, minutes: IntArray): String {
        val values = minutes.indices.filter { minutes[it] > 0 }.joinToString(",") { "$it=${minutes[it]}" }
        return replace(history, day, values)
    }

    fun cadence(steps: Int, elapsedMs: Long): Int? {
        if (steps < 4 || elapsedMs !in 3_000L..1_200_000L) return null
        val rate = (steps * 60_000.0 / elapsedMs).roundToInt()
        // В длинном интервале остановки занижают частоту. Принимаем лишь устойчиво высокий темп.
        val minimum = if (elapsedMs <= 90_000L) 45 else 120
        return rate.takeIf { it in minimum..230 }
    }

    fun sensorInterval(history: String, day: Long, hour: Int, steps: Int, cadence: Int?): String {
        if (cadence == null) return history
        val values = record(history, day).split(',').mapNotNull { item ->
            val count = item.substringAfter('=').toIntOrNull() ?: return@mapNotNull null
            item.substringBefore('=') to count
        }.toMap().toMutableMap()
        val key = "$hour/$cadence"
        values[key] = (values[key] ?: 0) + steps
        return replace(history, day, values.entries.joinToString(",") { "${it.key}=${it.value}" })
    }

    data class Day(
        val steps: IntArray, val kcalByHour: DoubleArray, val kcal: Int, val minutes: Int, val km: Double,
        val belowHundred: IntArray = IntArray(24), val atLeastHundred: IntArray = IntArray(24),
    )

    fun day(settings: Settings, day: Long, logged: Int, kg: Double, height: Double?): Day {
        val sensor = StepHours.decode(settings.sensorHours)[day] ?: IntArray(24)
        val hc = IntArray(24)
        val measured = IntArray(24)
        val belowHundred = IntArray(24)
        val atLeastHundred = IntArray(24)
        val energy = DoubleArray(24)
        var distance = 0.0
        var duration = 0.0
        fun add(hour: Int, count: Int, cadence: Double) {
            val km = count * WalkEnergy.stride(cadence, height) / 1000
            distance += km
            duration += km * 60 / WalkEnergy.speedKmh(cadence, height).coerceAtLeast(1.5)
            energy[hour] += WalkEnergy.intervalKcal(count, cadence, kg, height)
            measured[hour] += count
            if (cadence < 100) belowHundred[hour] += count else atLeastHundred[hour] += count
        }
        record(settings.hcMinutes, day).split(',').forEach { item ->
            val minute = item.substringBefore('=').toIntOrNull() ?: return@forEach
            val count = item.substringAfter('=').toIntOrNull() ?: return@forEach
            if (minute !in 0..1439 || count <= 0) return@forEach
            val hour = minute / 60
            hc[hour] += count
            if (count in 45..230) add(hour, count, count.toDouble())
        }
        // Счётчик и Health Connect могут относить одну прогулку к разным часам.
        val hours = if (hc.sum() >= sensor.sum()) hc else sensor
        val total = maxOf(logged, hours.sum())
        val missing = IntArray(24) { (hours[it] - measured[it]).coerceAtLeast(0) }
        val remaining = total - measured.sum()
        val missingSum = missing.sum()
        if (missingSum > remaining) {
            var allocated = 0
            var cumulative = 0
            for (h in missing.indices) {
                cumulative += missing[h]
                val next = (cumulative.toDouble() * remaining / missingSum).roundToInt()
                missing[h] = next - allocated
                allocated = next
            }
        }
        record(settings.sensorCadence, day).split(',').forEach { item ->
            val h = item.substringBefore('/').toIntOrNull() ?: return@forEach
            val cadence = item.substringAfter('/').substringBefore('=').toDoubleOrNull() ?: return@forEach
            val count = item.substringAfter('=').toIntOrNull() ?: return@forEach
            if (h !in 0..23 || cadence !in 45.0..230.0 || count <= 0) return@forEach
            val used = minOf(count, missing[h])
            add(h, used, cadence)
            missing[h] -= used
        }
        val pace = settings.walkPace.coerceIn(2.5, 8.0)
        val estimated = total - measured.sum()
        val km = estimated * WalkEnergy.stepLength(height) / 1000
        val kcal = energy.sum() + WalkEnergy.kcalAtPace(estimated, kg, height, pace)
        for (h in energy.indices) {
            energy[h] += WalkEnergy.kcalAtPace(missing[h], kg, height, pace)
            measured[h] += missing[h]
        }
        return Day(measured, energy, kcal.roundToInt(), (duration + km * 60 / pace).roundToInt(), distance + km,
            belowHundred, atLeastHundred)
    }

    /** На столбики попадает только расход с известным временем. */
    fun hourly(rest: Int, fraction: Double, movement: Day): List<Float> {
        val elapsed = fraction.coerceIn(0.0, 1.0) * 24
        var cumulative = 0.0
        var allocated = 0
        return List(24) { hour ->
            if (hour >= elapsed) return@List 0f
            cumulative += movement.kcalByHour[hour]
            val next = (rest * minOf(hour + 1.0, elapsed) / elapsed + cumulative).roundToInt()
            val amount = next - allocated
            allocated = next
            amount.toFloat()
        }
    }

    /** Распределяем целые ккал покоя в пределах прежних почасовых итогов, без ошибок округления. */
    fun hourlyRest(rest: Int, fraction: Double, totals: List<Float>): List<Int> {
        val elapsed = fraction.coerceIn(0.0, 1.0) * 24
        if (elapsed == 0.0) return List(totals.size) { 0 }
        var left = rest.coerceIn(0, totals.sum().toInt())
        var capacity = totals.sum().toInt()
        val target = left
        return totals.mapIndexed { hour, total ->
            val limit = total.toInt()
            capacity -= limit
            val expected = (target * minOf(hour + 1.0, elapsed) / elapsed).roundToInt()
            val part = (expected - (target - left)).coerceIn(maxOf(0, left - capacity), minOf(limit, left))
            left -= part
            part
        }
    }
}
