package com.kaylakautai.inkle.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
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

    fun setThemePreference(preference: ThemePreference) {
        prefs.edit { putString(KEY_THEME, preference.key) }
        themePreference.value = preference
    }

    private companion object {
        const val PREFS_NAME = "settings"
        const val KEY_THEME = "theme"
    }
}
