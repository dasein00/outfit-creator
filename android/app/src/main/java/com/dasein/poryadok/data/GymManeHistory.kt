package com.dasein.poryadok.data

import kotlinx.serialization.json.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.zip.ZipFile

/** Reads the public GymMane workout-backup format. No media or other profile data is imported. */
internal object GymManeHistory {
    private const val ZIP_LIMIT = 256 * 1024 * 1024
    private const val JSON_LIMIT = 12 * 1024 * 1024

    data class Set(val reps: Int, val weight: Double, val seconds: Int)
    data class Exercise(val name: String, val muscle: String, val sets: List<Set>)
    data class Session(
        val day: Long, val start: Long, val end: Long,
        val title: String, val exercises: List<Exercise>,
    )

    fun read(input: InputStream, cacheDir: File, zone: ZoneId = ZoneId.systemDefault()): List<Session> {
        val temp = File.createTempFile("gymmane-", ".zip", cacheDir)
        try {
            temp.outputStream().use { output -> copyBounded(input, ZIP_LIMIT, output::write) }
            return ZipFile(temp).use { zip ->
                val entry = zip.getEntry("gymmane.json")
                require(entry != null && !entry.isDirectory && entry.size in 1L..JSON_LIMIT.toLong()) {
                    "Выберите резервную копию ZIP из GymMane (с файлом gymmane.json)."
                }
                zip.getInputStream(entry).use { stream ->
                    val bytes = ByteArrayOutputStream()
                    copyBounded(stream, JSON_LIMIT, bytes::write)
                    parse(bytes.toString(Charsets.UTF_8.name()), zone)
                }
            }
        } finally {
            temp.delete()
        }
    }

    private fun copyBounded(input: InputStream, max: Int, write: (ByteArray, Int, Int) -> Unit) {
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            require(total <= max) { "Резервная копия GymMane слишком большая." }
            write(buffer, 0, n)
        }
    }

    fun parse(body: String, zone: ZoneId): List<Session> {
        val rows = Json.parseToJsonElement(body.removePrefix("\uFEFF")).jsonObject["sessions"] as? JsonArray
            ?: throw IllegalArgumentException("В резервной копии не найдена история GymMane.")
        require(rows.size <= 10_000) { "В резервной копии слишком много тренировок." }
        return rows.mapNotNull { item ->
            val row = item.jsonObject
            val date = row.string("d") ?: throw IllegalArgumentException("У тренировки GymMane нет даты.")
            val end = runCatching { OffsetDateTime.parse(date).toInstant() }
                .getOrElse { LocalDateTime.parse(date).atZone(zone).toInstant() }.toEpochMilli()
            val duration = row.whole("dur", 0..604_800)
            val start = end - duration * 1000L
            val day = Instant.ofEpochMilli(start).atZone(zone).toLocalDate().toEpochDay()
            val exercises = row.array("ex", 500).mapNotNull { entry ->
                val exercise = entry.jsonObject
                val name = exercise.string("n")?.take(160)?.takeIf(String::isNotBlank)
                    ?: throw IllegalArgumentException("У упражнения GymMane нет названия.")
                val muscle = exercise.string("p").orEmpty().take(80)
                val sets = exercise.array("s", 500).mapNotNull sets@{ set ->
                    val raw = set.jsonObject
                    // DASEIN has no warm-up flag; don't count these in the working-set statistics.
                    if (raw.whole("k", 0..Int.MAX_VALUE) == 1) return@sets null
                    val reps = raw.whole("r", 0..100_000)
                    val seconds = raw.whole("t", 0..604_800)
                    val weight = raw["w"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                    require(weight.isFinite() && weight in -100_000.0..100_000.0) {
                        "Некорректный вес в резервной копии GymMane."
                    }
                    if (reps == 0 && seconds == 0) null else Set(reps, weight, seconds)
                }
                if (sets.isEmpty()) null else Exercise(name, muscle, sets)
            }
            if (exercises.isEmpty()) null else Session(
                day, start, end, row.string("n")?.take(160)?.takeIf(String::isNotBlank) ?: "Тренировка GymMane",
                exercises,
            )
        }.sortedBy { it.start }
    }

    private fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull?.trim()
    private fun JsonObject.whole(key: String, range: IntRange): Int {
        val value = get(key)
        if (value == null || value == JsonNull) return 0
        return (value as? JsonPrimitive)?.intOrNull?.takeIf { it in range }
            ?: throw IllegalArgumentException("Некорректное число в резервной копии GymMane.")
    }
    private fun JsonObject.array(key: String, limit: Int): JsonArray {
        val values = get(key) as? JsonArray
            ?: throw IllegalArgumentException("Некорректный список в резервной копии GymMane.")
        require(values.size <= limit) { "Слишком много упражнений или подходов в одной тренировке GymMane." }
        return values
    }
}
