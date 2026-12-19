package com.kaylakautai.inkle.ui.settings

import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.ViewModelServices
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
}
