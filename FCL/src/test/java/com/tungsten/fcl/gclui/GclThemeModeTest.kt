package com.tungsten.fcl.gclui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GclThemeModeTest {

    @Test fun defaultNullFallsBackToDark() = assertEquals(GclThemeMode.DARK, GclThemeMode.normalize(null))

    @Test fun emptyFallsBackToDark() = assertEquals(GclThemeMode.DARK, GclThemeMode.normalize("  "))

    @Test fun lightIsPreserved() = assertEquals(GclThemeMode.LIGHT, GclThemeMode.normalize("light"))

    @Test fun darkIsPreserved() = assertEquals(GclThemeMode.DARK, GclThemeMode.normalize("dark"))

    @Test fun systemIsPreserved() = assertEquals(GclThemeMode.SYSTEM, GclThemeMode.normalize("system"))

    @Test fun uppercaseIsNormalized() = assertEquals(GclThemeMode.LIGHT, GclThemeMode.normalize("LIGHT"))

    @Test fun mixedCaseIsNormalized() = assertEquals(GclThemeMode.SYSTEM, GclThemeMode.normalize("SyStEm"))

    @Test fun surroundingSpacesAreTrimmed() = assertEquals(GclThemeMode.LIGHT, GclThemeMode.normalize("  light "))

    @Test fun unknownValueFallsBackToDark() = assertEquals(GclThemeMode.DARK, GclThemeMode.normalize("solarized"))

    @Test fun lightIsNeverDarkEvenWhenSystemIsDark() = assertFalse(GclThemeMode.isDark("light", true))

    @Test fun lightIsNotDarkWhenSystemIsLight() = assertFalse(GclThemeMode.isDark("light", false))

    @Test fun darkIsAlwaysDarkWhenSystemIsLight() = assertTrue(GclThemeMode.isDark("dark", false))

    @Test fun darkIsDarkWhenSystemIsDark() = assertTrue(GclThemeMode.isDark("dark", true))

    @Test fun systemFollowsSystemDark() = assertTrue(GclThemeMode.isDark("system", true))

    @Test fun systemFollowsSystemLight() = assertFalse(GclThemeMode.isDark("system", false))

    @Test fun nullModeBehavesAsDark() = assertTrue(GclThemeMode.isDark(null, false))

    @Test fun labelForDark() = assertEquals("深色", GclThemeMode.label("dark"))

    @Test fun labelForLight() = assertEquals("浅色", GclThemeMode.label("light"))

    @Test fun labelForSystem() = assertEquals("自动（跟随系统）", GclThemeMode.label("system"))

    @Test fun labelForUnknownFallsBackToDarkLabel() = assertEquals("深色", GclThemeMode.label("???"))
}