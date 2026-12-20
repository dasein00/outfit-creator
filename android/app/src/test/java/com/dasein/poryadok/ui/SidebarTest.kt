package com.dasein.poryadok.ui

import com.dasein.poryadok.ui.theme.EclipseMode
import com.dasein.poryadok.ui.theme.LookSettings
import org.junit.Assert.*
import org.junit.Test

class SidebarTest {
    @Test fun kitchenDestinationsCanBePinnedInEitherBar() {
        val selection = listOf(Routes.TODAY, Routes.FRIDGE, Routes.SHOPPING, Routes.MORE)
        assertEquals(selection, NavTabs.resolve(selection).map { it.route })
        assertTrue(SidebarLinks.choices.map { it.route }.containsAll(selection))
        assertEquals(NavTabs.DEFAULT, NavTabs.resolve(selection.dropLast(1)))
        assertEquals(NavTabs.DEFAULT, NavTabs.resolve(listOf(Routes.TODAY, "removed", Routes.MORE)))
        assertEquals(NavTabs.DEFAULT, NavTabs.resolve(listOf(Routes.TODAY, Routes.FRIDGE, Routes.FRIDGE, Routes.MORE)))
    }

    @Test fun keepOrderAndDistinctSubsections() {
        val sections = listOf(Tab("main", "Главное", ""), Tab("health?tab=1", "Вес", ""), Tab("health?tab=2", "Замеры", ""))
        assertEquals(sections.reversed(), SidebarLinks.resolve("health?tab=2;old;health?tab=1;main;main", sections, emptyList()))
        assertEquals(sections.take(1), SidebarLinks.resolve("deleted", sections, emptyList()))
        assertEquals(sections.takeLast(1), SidebarLinks.resolve(null, sections, sections.takeLast(1)))
    }

    @Test fun finishAccordingToSpeedAndDistance() {
        assertTrue(sidebarTarget(.11f, 600f, true))
        assertFalse(sidebarTarget(.89f, -600f, false))
        assertFalse(sidebarTarget(.18f, 0f, true))
        assertTrue(sidebarTarget(.75f, 0f, false))
        assertTrue(sidebarTarget(.6f, 0f, true))
        assertFalse(sidebarTarget(.6f, 0f, false))
    }

    @Test fun keepCustomBackgroundAndAccentAcrossDayNight() {
        val dark = LookSettings(accentRgb = 0xffaa11, bgRgb = 0x101010, bgStyle = 4, bgFx = 2)
        val light = sidebarLook(dark, false, null)
        assertEquals(0, light.bgRgb)
        assertEquals(dark.accentRgb, light.accentRgb)
        assertEquals(dark, sidebarLook(light, true, dark))
        val minimal = dark.copy(eclipse = EclipseMode.Day)
        assertEquals(minimal.copy(eclipse = EclipseMode.Night), sidebarLook(minimal, true, null))
        assertEquals(LookSettings(), sidebarLook(LookSettings(), true, null))
    }
}
