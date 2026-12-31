package com.dasein.poryadok.ui.training

import com.dasein.poryadok.data.Exercise
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ExerciseDemoTest {
    private val dir = File("src/main/assets/exercise3d")
    private val catalog = File(dir, "catalog.tsv").useLines { DemoCatalog(it) }

    @Test fun demoUsesStableKeysAndOnlyKnownNames() {
        val incline = Exercise(name = "Мой жим", seedKey = "incline_db")
        assertEquals("incline_db", catalog.match(incline, null)?.id)
        assertEquals("incline_db", catalog.match(Exercise(name = "Incline Dumbbell Press"), null)?.id)
        assertEquals("incline_db", catalog.match(Exercise(name = ""), "movekit:109")?.id)
        assertEquals("bike", catalog.match(Exercise(name = "", seedKey = "home:h_bike"), null)?.id)
        assertEquals("pushups", catalog.match(Exercise(name = "  ОТЖИМАНИЯ "), null)?.id)
        assertEquals("bug_db", catalog.match(Exercise(name = ""), "movekit:453")?.id)
        assertEquals("bug", catalog.match(Exercise(name = ""), "movekit:255")?.id)
        assertNull(catalog.match(Exercise(name = "Мой вариант", muscle = "Грудь"), null))
    }

    @Test fun eachExerciseHasAtMostOneDefaultAndLocalAssetsExist() {
        val keys = File(dir, "catalog.tsv").readLines().filter { it.isNotBlank() }
            .flatMap { it.split('\t')[2].split('|') }.filter { it.isNotEmpty() }
        assertEquals(keys.distinct().size, keys.size)
        val moves = File("src/main/assets/movekit.tsv").readLines()
            .map { "movekit:" + it.substringBefore('\t') }.toSet()
        assertTrue(keys.filter { it.startsWith("movekit:") }.all { it in moves })
        assertTrue(catalog.choices.size >= 128)
        assertEquals(catalog.byId.size, catalog.choices.size)
        assertTrue(catalog.choices.all { it.id.matches(Regex("[a-z_]+")) && it.title.isNotBlank() })
        listOf("index.html", "moves.js", "render.js", "player.js", "../measure3d/male.glb").forEach {
            assertTrue(it, File(dir, it).length() > 0)
        }
    }
}
