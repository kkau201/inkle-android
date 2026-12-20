package com.kaylakautai.inkle.ui.settings

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.DebugFlag
import com.kaylakautai.inkle.common.DebugFlagReset
import com.kaylakautai.inkle.nav.Account
import com.kaylakautai.inkle.nav.NavigateBack
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.settings.ThemePreference
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.FakeSharedPreferences
import com.kaylakautai.inkle.testing.collectNavigation
import com.kaylakautai.inkle.testing.str
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsViewModelTest : BaseViewModelTest() {

    private val prefs = FakeSharedPreferences()
    private val settings = AppSettings(prefs)
    private val promptStore = FakeSharedPreferences().apply { edit().putBoolean("seen", true).commit() }
    private val stampStore = FakeSharedPreferences().apply { edit().putBoolean("seen", true).commit() }
    private val debugFlags = DebugFlagReset(
        mapOf(DebugFlag.RECAP_PROMPT to listOf(promptStore), DebugFlag.STAMPS to listOf(stampStore))
    )

    private fun viewModel() = SettingsViewModel(settings, debugFlags, services())

    // region Appearance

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

    // endregion

    // region Navigation

    @Test
    fun accountRow_opensTheAccountScreen() = runTest {
        val events = mutableListOf<NavigationEvent?>()
        collectNavigation(appUi, into = events)

        viewModel().onAccountClick()

        assertEquals(listOf<NavigationEvent?>(NavigateTo(Account)), events)
    }

    @Test
    fun back_leavesTheScreen() = runTest {
        val events = mutableListOf<NavigationEvent?>()
        collectNavigation(appUi, into = events)

        viewModel().navigateBack()

        assertEquals(listOf<NavigationEvent?>(NavigateBack), events)
    }

    // endregion

    // region Debug tools

    @Test
    fun resetDebugFlag_forgetsOnlyThatFlag_andSaysSo() = runTest {
        viewModel().onResetDebugFlag(DebugFlag.RECAP_PROMPT)

        assertFalse(promptStore.contains("seen"))
        assertTrue(stampStore.contains("seen"))
        // The fake context drops format arguments, so this shows which message it was.
        assertEquals(str(R.string.debug_reset_one_done), appUi.toastFlow.value)
    }

    @Test
    fun resetDebugFlag_null_forgetsEverything() = runTest {
        viewModel().onResetDebugFlag(null)

        assertFalse(promptStore.contains("seen"))
        assertFalse(stampStore.contains("seen"))
        assertEquals(str(R.string.debug_reset_all_done), appUi.toastFlow.value)
    }

    // endregion
}
