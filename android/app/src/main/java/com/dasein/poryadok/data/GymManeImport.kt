package com.dasein.poryadok.data

import androidx.room.withTransaction
import com.dasein.poryadok.Graph
import java.util.Locale

internal object GymManeImport {
    private const val SOURCE = "Импортировано из GymMane"
    data class Result(val added: Int, val alreadyImported: Int)

    suspend fun insert(sessions: List<GymManeHistory.Session>): Result = Graph.extraDb.withTransaction {
        val dao = Graph.training
        val seen = dao.sessionsNow().filter { it.note.lineSequence().firstOrNull() == SOURCE }
            .mapNotNull { it.finishedAt }.toHashSet()
        val known = dao.exercisesNow().sortedBy { it.id }.groupBy { key(it.name, it.kind) }
            .mapValues { it.value.first().id }.toMutableMap()
        var added = 0
        var alreadyImported = 0
        for (session in sessions) {
            if (!seen.add(session.end)) {
                alreadyImported++
                continue
            }
            val sid = dao.upsertSession(WorkoutSession(
                title = session.title, day = session.day, startedAt = session.start,
                finishedAt = session.end, note = SOURCE,
            ))
            val nextIndex = mutableMapOf<Long, Int>()
            val logs = mutableListOf<SetLog>()
            for (exercise in session.exercises) {
                val kind = when {
                    exercise.sets.any { it.weight != 0.0 } -> ExKind.WEIGHT
                    exercise.sets.any { it.reps > 0 } -> ExKind.REPS
                    else -> ExKind.TIME
                }
                val exerciseId = known.getOrPut(key(exercise.name, kind)) {
                    dao.upsertExercise(Exercise(
                        name = exercise.name, muscle = exercise.muscle, kind = kind, createdAt = session.start,
                    ))
                }
                for (set in exercise.sets) {
                    val index = nextIndex.getOrDefault(exerciseId, 0)
                    logs += SetLog(
                        sessionId = sid, exerciseId = exerciseId, setIndex = index,
                        reps = set.reps, weight = set.weight, seconds = set.seconds, done = true, at = session.end,
                    )
                    nextIndex[exerciseId] = index + 1
                }
            }
            dao.upsertSets(logs)
            added++
        }
        Result(added, alreadyImported)
    }

    private fun key(name: String, kind: Int) = name.trim().lowercase(Locale.ROOT) to kind
}
