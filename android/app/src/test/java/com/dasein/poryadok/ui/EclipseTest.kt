package com.dasein.poryadok.ui

import androidx.compose.ui.graphics.Color
import com.dasein.poryadok.ui.theme.*
import com.dasein.poryadok.ui.more.END
import com.dasein.poryadok.ui.more.lensPosition
import com.dasein.poryadok.ui.more.timeForDrag
import org.junit.Assert.*
import org.junit.Test

class EclipseTest {
    @Test fun palettesFollowTheirLightOrDarkMode() {
        val modes = EclipseMode.entries.filter { it != EclipseMode.Off }
        assertEquals(modes.size, modes.map { eclipseScheme(it).background }.distinct().size)
        modes.forEach {
            assertEquals(it.dark, eclipseExtra(it).dark)
            assertEquals(it.dark, Look.isDark(eclipseScheme(it).background))
            assertEquals(it, LookSettings(eclipse = it).forDisplay().eclipse)
        }
    }

    @Test fun lensFollowsFingerWithoutAJoltAtRelease() {
        for (i in -100..100) {
            val x = i / 100f
            assertEquals(x, lensPosition(timeForDrag(x)), .0001f)
        }
    }

    @Test fun orbitIsReversibleAndPausesDuringTheEclipse() {
        assertEquals(1f, lensPosition(0f), .0001f)
        assertEquals(-1f, lensPosition(END), .0001f)
        assertEquals(0f, lensPosition(2.1f), .0001f)
        assertEquals(0f, lensPosition(2.48f), .0001f)
        for (i in 1..445) assertTrue(lensPosition(i / 100f) <= lensPosition((i - 1) / 100f))
    }

    @Test fun catalogCoversEveryBuiltInGlyphAndLeavesDishesAlone() {
        val assets = java.io.File("src/main/assets")
        val keys = assets.resolve("eclipse/keys.tsv").readLines().associate { it.substringBefore('	') to it.substringAfter('	') }
        val symbols = assets.resolve("eclipse/symbols.tsv").readLines().map { it.substringBefore('	') }.toSet()
        assertTrue(keys.values.all { it in symbols })
        assertFalse(keys.keys.any { it.startsWith("dish/") })
        val glyphs = assets.resolve("glyphs")
        val originals = glyphs.walkTopDown().filter { it.extension == "webp" }
            .map { it.relativeTo(glyphs).invariantSeparatorsPath.removeSuffix(".webp") }.toSet()
        assertTrue(originals.isNotEmpty())
        assertEquals(originals, keys.keys.filter { '/' in it && !it.startsWith("u:") }.toSet())
        java.util.zip.ZipFile(assets.resolve("defaults/profile.zip")).use { archive ->
            val shipped = archive.entries().asSequence().map { it.name }
                .filter { it.startsWith("iconsets/s") && it.endsWith(".webp") }
                .map { "u:" + it.removePrefix("iconsets/").removeSuffix(".webp") }.toSet()
            assertEquals(shipped, keys.keys.filter { it.startsWith("u:") }.toSet())
        }
    }

    @Test fun oldProfilesKeepTheirAppearance() {
        assertEquals(EclipseMode.Off, EclipseMode.parse(null))
        assertEquals(EclipseMode.Off, EclipseMode.parse("unknown"))
        for (mode in EclipseMode.entries) assertEquals(mode, EclipseMode.parse(mode.name))
    }

    @Test fun displayChangesAreReversible() {
        val original = LookSettings(accentRgb = 123, bgRgb = 456, font = 3, scale = 1.4f, icons = 4,
            iconPalette = 2, cardRound = 9, bgStyle = 1, bgFx = 2, cardStyle = 3, cardFx = 4)
        val day = original.copy(eclipse = EclipseMode.Day)
        val night = day.copy(eclipse = EclipseMode.Night)
        for (stored in listOf(day, night)) {
            val shown = stored.forDisplay()
            assertEquals(original.scale, shown.scale, 0f)
            assertEquals(1, shown.icons)
            assertEquals(20, shown.cardRound)
            assertEquals(0, shown.bgRgb)
            assertEquals(-1, shown.cardFx)
            assertEquals(-1, shown.bgFx)
            assertEquals(stored.eclipse, shown.eclipse)
        }
        assertTrue(day.copy(contrast = true).forDisplay().contrast)
        assertEquals(original, night.copy(eclipse = EclipseMode.Off).forDisplay())
    }

    @Test fun bothStylesHaveReadableLabelsAndActions() {
        for (dark in listOf(false, true)) {
            val c = eclipseScheme(dark)
            val e = eclipseExtra(dark)
            assertEquals(dark, e.dark)
            assertEquals(if (dark) Color(0xFF0E0E0F) else Color(0xFFF4F1EC), c.background)
            for (bg in listOf(c.background, e.card, e.cardHigh, c.surfaceContainerHigh)) {
                for (fg in listOf(c.primary, e.dim, e.ok, e.warn, e.danger)) {
                    assertTrue("Foreground $fg on $bg", Look.contrast(fg, bg) >= 4.5f)
                }
            }
            assertTrue(Look.contrast(c.primary, c.onPrimary) >= 4.5f)
            assertTrue(Look.contrast(c.secondary, c.onSecondary) >= 4.5f)
        }
    }
}
