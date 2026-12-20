package com.kaylakautai.inkle.ui.settings

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.BuildConfig
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.DebugFlag
import com.kaylakautai.inkle.reminder.ReminderSetting
import com.kaylakautai.inkle.reminder.formatReminderTime
import com.kaylakautai.inkle.settings.ThemePreference
import com.kaylakautai.inkle.settings.WeekStart
import com.kaylakautai.inkle.ui.components.InkleDropdownMenu
import com.kaylakautai.inkle.ui.components.InkleMenuItem
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.Muted

/** The settings, in sections. Each section is a titled card of choices. */
@Composable
fun SettingsContent(
    state: SettingsUiState,
    onThemeSelected: (ThemePreference) -> Unit,
    onReminderToggle: (Boolean) -> Unit,
    onReminderTimeClick: () -> Unit,
    onAiSummariesToggle: (Boolean) -> Unit,
    onWeekStartClick: () -> Unit,
    onExportClick: () -> Unit,
    onAccountClick: () -> Unit,
    onPrivacyPolicyClick: () -> Unit,
    onResetDebugFlag: (DebugFlag?) -> Unit,
    onDebugReminderInOneMinute: () -> Unit,
    onDebugOpenOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppTheme.spacing.mdSpacing, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        SettingsSection(title = stringResource(R.string.settings_appearance)) {
            ThemePreference.entries.forEach { option ->
                SettingsChoiceRow(
                    label = stringResource(option.labelRes()),
                    selected = state.theme == option,
                    onClick = { onThemeSelected(option) }
                )
            }
        }
        SettingsSection(title = stringResource(R.string.settings_reading)) {
            SettingsSwitchRow(
                title = stringResource(R.string.settings_reminder_title),
                supporting = stringResource(R.string.settings_reminder_summary),
                checked = state.reminder.enabled,
                onCheckedChange = onReminderToggle
            )
            if (state.reminder.enabled) {
                SettingsRow(
                    title = stringResource(R.string.settings_reminder_time_title),
                    supporting = formatReminderTime(state.reminder.hour, state.reminder.minute, is24Hour),
                    onClick = onReminderTimeClick
                )
            }
            SettingsSwitchRow(
                title = stringResource(R.string.settings_ai_summaries_title),
                supporting = stringResource(R.string.settings_ai_summaries_summary),
                checked = state.aiSummariesEnabled,
                onCheckedChange = onAiSummariesToggle
            )
            SettingsRow(
                title = stringResource(R.string.settings_week_start_title),
                supporting = stringResource(state.weekStart.labelRes()),
                onClick = onWeekStartClick
            )
        }
        SettingsSection(title = stringResource(R.string.settings_data)) {
            SettingsRow(
                title = stringResource(R.string.settings_export_title),
                supporting = stringResource(
                    if (state.isExportBusy) R.string.settings_export_preparing else R.string.settings_export_summary
                ),
                // Ignored while an export is being gathered or handed off, so a second tap doesn't start another.
                onClick = onExportClick.takeUnless { state.isExportBusy }
            )
        }
        SettingsSection(title = stringResource(R.string.settings_account)) {
            SettingsRow(
                title = stringResource(R.string.settings_account_title),
                supporting = stringResource(R.string.settings_account_summary),
                onClick = onAccountClick
            )
        }
        SettingsSection(title = stringResource(R.string.settings_about)) {
            SettingsRow(
                title = stringResource(R.string.settings_privacy_title),
                supporting = stringResource(R.string.settings_privacy_summary),
                onClick = onPrivacyPolicyClick
            )
        }
        VersionText(
            onResetDebugFlag = onResetDebugFlag,
            onDebugReminderInOneMinute = onDebugReminderInOneMinute,
            onDebugOpenOnboarding = onDebugOpenOnboarding
        )
    }
}

@StringRes
private fun ThemePreference.labelRes(): Int = when (this) {
    ThemePreference.SYSTEM -> R.string.settings_theme_system
    ThemePreference.LIGHT -> R.string.settings_theme_light
    ThemePreference.DARK -> R.string.settings_theme_dark
}

@StringRes
private fun WeekStart.labelRes(): Int = when (this) {
    WeekStart.MONDAY -> R.string.settings_week_start_monday
    WeekStart.SUNDAY -> R.string.settings_week_start_sunday
}

/**
 * The app version. In debug builds a long-press opens the developer menu, to forget what the app
 * remembers having shown (one flag, or all of them), schedule the daily reminder 1 minute ahead,
 * or reopen onboarding.
 */
@Composable
private fun VersionText(
    onResetDebugFlag: (DebugFlag?) -> Unit,
    onDebugReminderInOneMinute: () -> Unit,
    onDebugOpenOnboarding: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.profile_version, BuildConfig.VERSION_NAME),
            color = Muted,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = if (BuildConfig.DEBUG) {
                Modifier
                    .padding(vertical = 8.dp)
                    .pointerInput(Unit) { detectTapGestures(onLongPress = { menuOpen = true }) }
            } else {
                Modifier.padding(vertical = 8.dp)
            }
        )
        if (BuildConfig.DEBUG) {
            InkleDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DebugFlag.entries.forEach { flag ->
                    InkleMenuItem(
                        text = stringResource(flag.label),
                        onClick = {
                            menuOpen = false
                            onResetDebugFlag(flag)
                        }
                    )
                }
                InkleMenuItem(
                    text = stringResource(R.string.debug_reset_all),
                    onClick = {
                        menuOpen = false
                        onResetDebugFlag(null)
                    }
                )
                InkleMenuItem(
                    text = stringResource(R.string.debug_reminder_in_one_minute),
                    onClick = {
                        menuOpen = false
                        onDebugReminderInOneMinute()
                    }
                )
                InkleMenuItem(
                    text = stringResource(R.string.debug_open_onboarding),
                    onClick = {
                        menuOpen = false
                        onDebugOpenOnboarding()
                    }
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun SettingsContentPreview() {
    AppTheme {
        SettingsContent(
            state = SettingsUiState(
                theme = ThemePreference.DARK,
                reminder = ReminderSetting(enabled = true, hour = 20, minute = 0)
            ),
            onThemeSelected = {},
            onReminderToggle = {},
            onReminderTimeClick = {},
            onAiSummariesToggle = {},
            onWeekStartClick = {},
            onExportClick = {},
            onAccountClick = {},
            onPrivacyPolicyClick = {},
            onResetDebugFlag = {},
            onDebugReminderInOneMinute = {},
            onDebugOpenOnboarding = {}
        )
    }
}
