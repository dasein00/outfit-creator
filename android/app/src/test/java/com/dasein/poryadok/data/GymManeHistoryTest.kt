package com.dasein.poryadok.data

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class GymManeHistoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val zone = ZoneId.of("Europe/Stockholm")
    private val backup = """
        {"sessions":[{"d":"2026-12-20T00:15:00.000","dur":1800,"n":"Силовая","ex":[
            {"id":"bench","n":"Жим","p":"chest","s":[{"r":8,"w":30,"k":1},{"r":5,"w":62.5}]},
            {"id":"plank","n":"Планка","p":"core","s":[{"r":0,"w":0,"t":75}]}
        ]}],"nutrition":{"unrelated":"ignore"}}
    """.trimIndent()

    @Test fun importsWorkingSetsAndAssignsSessionToStartDate() {
        val session = GymManeHistory.parse(backup, zone).single()
        assertEquals("Силовая", session.title)
        assertEquals(LocalDate.of(2026, 12, 19).toEpochDay(), session.day)
        assertEquals(Instant.parse("2026-12-19T23:15:00Z").toEpochMilli(), session.end)
        assertEquals(30 * 60 * 1000L, session.end - session.start)
        assertEquals(listOf(GymManeHistory.Set(5, 62.5, 0)), session.exercises.first().sets)
        assertEquals(75, session.exercises.last().sets.single().seconds)
    }

    @Test fun acceptsTimestampWithOffset() {
        val offset = backup.replace("00:15:00.000", "00:15:00.000+01:00")
        assertEquals(GymManeHistory.parse(backup, zone), GymManeHistory.parse(offset, zone))
    }

    @Test fun readsOnlyGymManeJsonFromZip() {
        val zip = folder.newFile()
        ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(ZipEntry("../other-data.txt"))
            it.write("ignored".toByteArray())
            it.closeEntry()
            it.putNextEntry(ZipEntry("gymmane.json"))
            it.write(backup.toByteArray())
            it.closeEntry()
        }
        val cache = folder.newFolder()
        assertEquals(1, zip.inputStream().use { GymManeHistory.read(it, cache, zone) }.size)
        assertEquals(0, cache.listFiles()!!.size)
        assertFalse(folder.root.resolve("other-data.txt").exists())
    }

    @Test fun rejectsNonWorkoutBackup() {
        assertThrows(IllegalArgumentException::class.java) {
            GymManeHistory.parse("""{"payments":[]}""", zone)
        }
    }

    @Test fun emptyHistoryDoesNotCreateRows() {
        assertTrue(GymManeHistory.parse("""{"sessions":[]}""", zone).isEmpty())
    }
}
