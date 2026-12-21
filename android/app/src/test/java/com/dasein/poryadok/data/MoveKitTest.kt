package com.dasein.poryadok.data

import com.dasein.poryadok.logic.HomeGear
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveKitTest {
    private val catalog = File("src/main/assets/movekit.tsv").useLines { MoveKitCatalog(it) }
    private val exercises = catalog.missing(emptyList(), emptySet(), 1L)

    @Test fun allEntriesWorkInTrainingAndSearch() {
        assertEquals(321, exercises.size)
        assertEquals(exercises.size, exercises.map { it.seedKey }.distinct().size)
        assertEquals(exercises.size, exercises.map { it.name }.distinct().size)
        val equipment = setOf("Гантели", "Штанга", "Турник", "Без инвентаря", "Велотренажёр", "Беговая дорожка", "Скамья")
        assertEquals(equipment, exercises.flatMap { it.equipment.split(", ") }.toSet())
        assertTrue(exercises.all { !it.custom && it.seedKey!!.startsWith("movekit:") })
        val bench = exercises.single { it.name == "Жим штанги лёжа" }
        assertEquals(ExKind.WEIGHT, bench.kind)
        assertTrue(catalog.matches(bench, "жим лежа"))
        assertTrue(catalog.matches(bench, "BB Bench Press"))
        assertTrue(catalog.matches(bench, "трицепс"))
        assertFalse(HomeGear.fits(bench.equipment, setOf("Штанга")))
        assertFalse(HomeGear.fits(bench.equipment, setOf("Штанга", "Стул")))
        assertTrue(HomeGear.fits(bench.equipment, setOf("Штанга", "Скамья")))
        assertEquals(ExKind.TIME, exercises.single { it.name == "Планка на предплечьях" }.kind)
        assertEquals(ExKind.REPS, exercises.single { it.name == "Отжимания" }.kind)
    }

    @Test fun existingEditedAndRemovedExercisesAreNotDuplicated() {
        val plank = Exercise(id = 9, name = "Планка на предплечьях", equipment = "Фитнес-коврик")
        assertEquals(plank.copy(equipment = "Без инвентаря"), catalog.baseCard(plank))
        assertTrue(catalog.matches(plank, "без инвентаря"))
        assertEquals("Фитнес-коврик", plank.equipment)
        val home = Exercise(id = 3, name = "Отжимания", description = "Моя техника")
        val edited = exercises.first().copy(name = "Моё название")
        val deleted = exercises.last().seedKey!!
        val additions = catalog.missing(listOf(home, edited), setOf(deleted), 2L)
        assertEquals(exercises.size - 3, additions.size)
        assertTrue(catalog.matches(home, "Push Up"))
        assertTrue(catalog.missing(additions + home + edited, setOf(deleted), 3L).isEmpty())
    }
}
