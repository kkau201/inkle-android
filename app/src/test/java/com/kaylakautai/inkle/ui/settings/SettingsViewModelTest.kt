package com.kaylakautai.inkle.ui.settings

import com.kaylakautai.inkle.nav.NavigateBack
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.settings.ThemePreference
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.FakeSharedPreferences
import com.kaylakautai.inkle.testing.collectNavigation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsViewModelTest : BaseViewModelTest() {

    private val prefs = FakeSharedPreferences()
    private val settings = AppSettings(prefs)

    private fun viewModel() = SettingsViewModel(settings, services())

    @Test
    fun startsWithWhatIsSaved() {
        settings.setThemePreference(ThemePreference.DARK)

        assertEquals(ThemePreference.DARK, viewModel().uiState.value.theme)
    }

    @Test
    fun choosingATheme_savesItAndShowsIt() {
        val viewModel = viewModel()

        viewModel.onThemeSelected(ThemePreference.LIGHT)

        assertEquals(ThemePreference.LIGHT, settings.themePreference.value)
        assertEquals(ThemePreference.LIGHT, viewModel.uiState.value.theme)
        assertEquals(ThemePreference.LIGHT, AppSettings(prefs).themePreference.value)
    }

    @Test
    fun aChangeMadeElsewhere_isShown() {
        val viewModel = viewModel()

        settings.setThemePreference(ThemePreference.DARK)

        assertEquals(ThemePreference.DARK, viewModel.uiState.value.theme)
    }

    @Test
    fun back_leavesTheScreen() = runTest {
        val events = mutableListOf<NavigationEvent?>()
        collectNavigation(appUi, into = events)

        viewModel().navigateBack()

        assertEquals(listOf<NavigationEvent?>(NavigateBack), events)
    }
}
