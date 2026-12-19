package com.kaylakautai.inkle.settings

import com.kaylakautai.inkle.testing.FakeSharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {

    private val prefs = FakeSharedPreferences()

    // region The theme

    @Test
    fun theme_startsAsThePhonesChoice() {
        assertEquals(ThemePreference.SYSTEM, AppSettings(prefs).themePreference.value)
    }

    @Test
    fun theme_isKeptForNextTime() {
        AppSettings(prefs).setThemePreference(ThemePreference.DARK)

        // A new instance over the same storage, as after the app restarts.
        assertEquals(ThemePreference.DARK, AppSettings(prefs).themePreference.value)
    }

    @Test
    fun theme_changeShowsAtOnce_throughTheFlow() {
        val settings = AppSettings(prefs)

        settings.setThemePreference(ThemePreference.LIGHT)

        assertEquals(ThemePreference.LIGHT, settings.themePreference.value)
    }

    @Test
    fun theme_savedAsSomethingUnknown_fallsBackToThePhonesChoice() {
        prefs.edit().putString("theme", "sepia").commit()

        assertEquals(ThemePreference.SYSTEM, AppSettings(prefs).themePreference.value)
    }

    // endregion

    // region ThemePreference

    @Test
    fun systemPreference_followsThePhone() {
        assertTrue(ThemePreference.SYSTEM.useDarkTheme(systemInDarkTheme = true))
        assertFalse(ThemePreference.SYSTEM.useDarkTheme(systemInDarkTheme = false))
    }

    @Test
    fun lightAndDark_ignoreThePhone() {
        listOf(true, false).forEach { phoneIsDark ->
            assertFalse(ThemePreference.LIGHT.useDarkTheme(phoneIsDark))
            assertTrue(ThemePreference.DARK.useDarkTheme(phoneIsDark))
        }
    }

    @Test
    fun keys_roundTrip_andAreStable() {
        ThemePreference.entries.forEach { assertEquals(it, ThemePreference.fromKey(it.key)) }
        // Saved on people's phones, so these can't change.
        assertEquals(listOf("system", "light", "dark"), ThemePreference.entries.map { it.key })
    }

    @Test
    fun noKeyOrAnUnknownOne_isThePhonesChoice() {
        assertEquals(ThemePreference.SYSTEM, ThemePreference.fromKey(null))
        assertEquals(ThemePreference.SYSTEM, ThemePreference.fromKey("sepia"))
    }

    // endregion
}
