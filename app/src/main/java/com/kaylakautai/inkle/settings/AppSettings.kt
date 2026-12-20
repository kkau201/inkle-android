package com.kaylakautai.inkle.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.kaylakautai.inkle.reminder.ReminderSetting
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Which colours the app uses: the phone's choice, or one picked in Settings. */
enum class ThemePreference(
    /** How it's written in the saved settings. Fixed, so a rename of the constant can't lose anyone's choice. */
    val key: String
) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    /** Whether the app should use its dark colours, given whether the phone is in dark mode. */
    fun useDarkTheme(systemInDarkTheme: Boolean): Boolean = when (this) {
        SYSTEM -> systemInDarkTheme
        LIGHT -> false
        DARK -> true
    }

    companion object {
        /** The preference saved as [key]; the phone's choice for none or one this version doesn't know. */
        fun fromKey(key: String?): ThemePreference = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

/**
 * What the reader has chosen in Settings, kept on the device. Settings are about this phone (the
 * app backs nothing up), so they aren't in Firestore. Exposed as flows, so a change shows at once
 * wherever it applies.
 */
@Singleton
class AppSettings(private val prefs: SharedPreferences) {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    val themePreference: StateFlow<ThemePreference>
        field = MutableStateFlow(ThemePreference.fromKey(prefs.getString(KEY_THEME, null)))

    val reminder: StateFlow<ReminderSetting>
        field = MutableStateFlow(loadReminder())

    val aiSummariesEnabled: StateFlow<Boolean>
        field = MutableStateFlow(prefs.getBoolean(KEY_AI_SUMMARIES, true))

    fun setThemePreference(preference: ThemePreference) {
        prefs.edit { putString(KEY_THEME, preference.key) }
        themePreference.value = preference
    }

    fun setReminderEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_REMINDER_ENABLED, enabled) }
        reminder.value = reminder.value.copy(enabled = enabled)
    }

    fun setReminderTime(hour: Int, minute: Int) {
        val clampedHour = hour.coerceIn(0, 23)
        val clampedMinute = minute.coerceIn(0, 59)
        prefs.edit {
            putInt(KEY_REMINDER_HOUR, clampedHour)
            putInt(KEY_REMINDER_MINUTE, clampedMinute)
        }
        reminder.value = reminder.value.copy(hour = clampedHour, minute = clampedMinute)
    }

    fun setAiSummariesEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AI_SUMMARIES, enabled) }
        aiSummariesEnabled.value = enabled
    }

    private fun loadReminder(): ReminderSetting = ReminderSetting.fromStored(
        enabled = prefs.getBoolean(KEY_REMINDER_ENABLED, false),
        hour = prefs.getInt(KEY_REMINDER_HOUR, ReminderSetting.DEFAULT_HOUR),
        minute = prefs.getInt(KEY_REMINDER_MINUTE, ReminderSetting.DEFAULT_MINUTE)
    )

    private companion object {
        const val PREFS_NAME = "settings"
        const val KEY_THEME = "theme"
        const val KEY_REMINDER_ENABLED = "reminder_enabled"
        const val KEY_REMINDER_HOUR = "reminder_hour"
        const val KEY_REMINDER_MINUTE = "reminder_minute"
        const val KEY_AI_SUMMARIES = "ai_summaries"
    }
}
