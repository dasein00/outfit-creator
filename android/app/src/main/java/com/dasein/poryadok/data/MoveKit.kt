package com.dasein.poryadok.data

import androidx.room.withTransaction
import com.dasein.poryadok.Graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Русская версия открытого каталога MoveKit. Оригинальные названия и синонимы нужны для поиска. */
internal class MoveKitEntry(columns: List<String>) {
    val key = "movekit:" + columns[0]
    val url = "https://movekit.com/exercises/" + columns[1]
    val name = columns[2]
    val english = columns[3]
    val group = columns[5]
    val equipment = columns[6]
    val kind = when (columns[7]) {
        "TIME" -> ExKind.TIME
        "WEIGHT" -> ExKind.WEIGHT
        "REPS" -> ExKind.REPS
        else -> error("Неизвестный тип нагрузки для $key")
    }
    val glyph = columns[8]
    val level = columns[9]
    val primary = columns[10]
    val secondary = columns[11].takeUnless { it == "-" }
    val terms = listOf(name, english, columns[4], equipment, primary, secondary.orEmpty(), level, "MoveKit")
        .joinToString(" ").searchForm()
}

private fun String.searchForm() = trim().lowercase().replace('ё', 'е').replace('-', ' ')

internal class MoveKitCatalog(lines: Sequence<String>) {
    private val entries = lines.filter { it.isNotBlank() && !it.startsWith('#') }
        .map { MoveKitEntry(it.split('\t')) }.toList()
    private val byKey = entries.associateBy { it.key }
    private val byName = entries.flatMap { listOf(it.name.searchForm() to it, it.english.searchForm() to it) }.toMap()
    val equipment = entries.flatMap { it.equipment.split(", ") }.distinct().minus("Без инвентаря").sorted()

    // У домашних и пользовательских упражнений уже могут быть подходы, медиа и ссылки из программ.
    fun find(exercise: Exercise): MoveKitEntry? =
        exercise.seedKey?.let(byKey::get) ?: byName[exercise.name.searchForm()]

    // В «Базовых» показываем инвентарь источника, не меняя личную карточку и её историю.
    fun baseCard(exercise: Exercise): Exercise? {
        val source = find(exercise) ?: return null
        return if (source.equipment == exercise.equipment) exercise else exercise.copy(equipment = source.equipment)
    }

    fun matches(exercise: Exercise, query: String): Boolean {
        val text = listOf(exercise.name, exercise.muscle, exercise.equipment).joinToString(" ").searchForm()
        val terms = find(exercise)?.terms.orEmpty()
        return query.searchForm().split(' ').all { it in text || it in terms }
    }

    fun missing(existing: List<Exercise>, deleted: Set<String>, now: Long): List<Exercise> {
        val present = existing.mapNotNullTo(hashSetOf()) { find(it)?.key }
        return entries.filter { it.key !in present && it.key !in deleted }.map {
            Exercise(name = it.name, muscle = it.group, equipment = it.equipment, kind = it.kind,
                glyph = it.glyph, custom = false, seedKey = it.key, createdAt = now)
        }
    }
}

internal object MoveKit {
    val catalog by lazy {
        Graph.app.assets.open("movekit.tsv").bufferedReader().useLines { MoveKitCatalog(it) }
    }

    private val preferences get() = Graph.app.getSharedPreferences("training_setup", 0)
    private const val REMOVED = "deleted_"

    // Кэш нужен существующим плеерам и генератору обложек, которые работают с путями.
    // В резервную копию и в пользовательские медиа эти файлы не попадают.
    private val clips by lazy { Graph.app.assets.list("movekit").orEmpty().toSet() }

    @Synchronized
    fun video(exercise: Exercise): String? {
        val id = catalog.find(exercise)?.key?.removePrefix("movekit:") ?: return null
        val name = "$id.mp4"
        if (name !in clips) return null
        val dir = java.io.File(Graph.app.cacheDir, "movekit")
        val file = java.io.File(dir, name)
        return try {
            if (file.length() == 0L) {
                dir.mkdirs()
                val part = java.io.File(dir, "$name.tmp")
                try {
                    Graph.app.assets.open("movekit/$name").use { input ->
                        part.outputStream().use { input.copyTo(it) }
                    }
                    if (!part.renameTo(file)) return null
                } finally { part.delete() }
            }
            file.absolutePath
        } catch (_: java.io.IOException) { null }
    }

    fun rememberRemoval(exercise: Exercise) {
        val key = catalog.find(exercise)?.key ?: return
        preferences.edit().putBoolean(REMOVED + key, true).apply()
    }

    suspend fun seed() = withContext(Dispatchers.IO) {
        val source = catalog
        Graph.extraDb.withTransaction {
            val dao = Graph.training
            val deleted = preferences.all.keys.filter { it.startsWith(REMOVED) }.mapTo(hashSetOf()) { it.removePrefix(REMOVED) }
            val additions = source.missing(dao.exercisesNow(), deleted, System.currentTimeMillis())
            if (additions.isNotEmpty()) dao.putExercises(additions)
        }
    }
}

internal fun Exercise.matchesSearch(query: String) = query.isBlank() || MoveKit.catalog.matches(this, query)
