package com.dasein.poryadok.ui

import androidx.compose.ui.graphics.Color
import com.dasein.poryadok.ui.theme.*
import org.junit.Assert.*
import org.junit.Test

class EclipseTest {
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
