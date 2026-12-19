package com.kaylakautai.inkle.ui.settings

import com.kaylakautai.inkle.settings.ThemePreference

data class SettingsUiState(
    val theme: ThemePreference = ThemePreference.SYSTEM
)
