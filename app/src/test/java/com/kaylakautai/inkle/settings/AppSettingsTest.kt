package com.kaylakautai.inkle.settings

import com.kaylakautai.inkle.reminder.ReminderSetting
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

    // region Daily reading reminder

    @Test
    fun reminder_startsOffAtDefaultEveningTime() {
        assertEquals(
            ReminderSetting(enabled = false, hour = ReminderSetting.DEFAULT_HOUR, minute = ReminderSetting.DEFAULT_MINUTE),
            AppSettings(prefs).reminder.value
        )
    }

    @Test
    fun reminder_toggleAndTime_persistAndEmitThroughTheFlow() {
        val settings = AppSettings(prefs)

        settings.setReminderEnabled(true)
        settings.setReminderTime(hour = 19, minute = 30)

        val expected = ReminderSetting(enabled = true, hour = 19, minute = 30)
        assertEquals(expected, settings.reminder.value)
        assertEquals(expected, AppSettings(prefs).reminder.value)
    }

    @Test
    fun reminder_savedWithInvalidTime_fallsBackToDefaults() {
        prefs.edit().putBoolean("reminder_enabled", true).putInt("reminder_hour", 99).putInt("reminder_minute", -5).commit()

        assertEquals(
            ReminderSetting(enabled = true, hour = ReminderSetting.DEFAULT_HOUR, minute = ReminderSetting.DEFAULT_MINUTE),
            AppSettings(prefs).reminder.value
        )
    }

    @Test
    fun reminder_setTime_clampsOutOfRangeValues() {
        val settings = AppSettings(prefs)

        settings.setReminderTime(hour = 30, minute = -10)

        assertEquals(ReminderSetting(enabled = false, hour = 23, minute = 0), settings.reminder.value)
    }

    // endregion

    // region AI chapter summaries

    @Test
    fun aiSummaries_startEnabled() {
        assertTrue(AppSettings(prefs).aiSummariesEnabled.value)
    }

    @Test
    fun aiSummaries_togglePersistsAndEmitsThroughTheFlow() {
        val settings = AppSettings(prefs)

        settings.setAiSummariesEnabled(false)

        assertFalse(settings.aiSummariesEnabled.value)
        assertFalse(AppSettings(prefs).aiSummariesEnabled.value)
    }

    // endregion

    // region Start of week

    @Test
    fun weekStart_startsOnMonday() {
        assertEquals(WeekStart.MONDAY, AppSettings(prefs).weekStart.value)
    }

    @Test
    fun weekStart_changePersistsAndEmitsThroughTheFlow() {
        val settings = AppSettings(prefs)

        settings.setWeekStart(WeekStart.SUNDAY)

        assertEquals(WeekStart.SUNDAY, settings.weekStart.value)
        assertEquals(WeekStart.SUNDAY, AppSettings(prefs).weekStart.value)
    }

    @Test
    fun weekStart_savedAsSomethingUnknown_fallsBackToMonday() {
        prefs.edit().putString("week_start", "friday").commit()

        assertEquals(WeekStart.MONDAY, AppSettings(prefs).weekStart.value)
    }

    @Test
    fun weekStart_keysRoundTrip_andAreStable() {
        WeekStart.entries.forEach { assertEquals(it, WeekStart.fromKey(it.key)) }
        assertEquals(listOf("monday", "sunday"), WeekStart.entries.map { it.key })
    }

    // endregion
}
