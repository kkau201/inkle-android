package com.kaylakautai.inkle.ui.settings

import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.DebugFlag
import com.kaylakautai.inkle.common.DebugFlagReset
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.nav.Account
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.settings.ThemePreference
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val appSettings: AppSettings,
    private val debugFlags: DebugFlagReset,
    services: ViewModelServices
) : BaseViewModel(services) {

    val uiState: StateFlow<SettingsUiState>
        field: MutableStateFlow<SettingsUiState> = MutableStateFlow(
            SettingsUiState(theme = appSettings.themePreference.value)
        )

    init {
        // The settings are the source of truth, so the screen shows what is really in effect.
        viewModelScope.launch {
            appSettings.themePreference.collect { theme -> uiState.update { it.copy(theme = theme) } }
        }
    }

    /** Takes effect straight away across the app; the choice is kept for next time. */
    fun onThemeSelected(preference: ThemePreference) {
        appSettings.setThemePreference(preference)
    }

    fun onAccountClick() = navigate(NavigateTo(Account))

    /**
     * Debug builds only, from the developer menu on the version: forgets what the app remembers
     * having shown, so first-time experiences can be retested (see [DebugFlagReset]). Just [flag],
     * or every flag when it's null. Does nothing in a release build.
     */
    fun onResetDebugFlag(flag: DebugFlag?) {
        val done = if (flag == null) debugFlags.resetAll() else debugFlags.reset(flag)
        if (!done) return
        showToast(
            if (flag == null) {
                getString(R.string.debug_reset_all_done)
            } else {
                getString(R.string.debug_reset_one_done, getString(flag.label))
            }
        )
    }
}
