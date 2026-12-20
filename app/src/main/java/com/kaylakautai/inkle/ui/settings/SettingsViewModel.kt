package com.kaylakautai.inkle.ui.settings

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.BuildConfig
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.DebugFlag
import com.kaylakautai.inkle.common.DebugFlagReset
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.export.buildReadingExport
import com.kaylakautai.inkle.nav.Account
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.Onboarding
import com.kaylakautai.inkle.reminder.ReadingReminderScheduler
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.settings.ThemePreference
import com.kaylakautai.inkle.settings.WeekStart
import com.kaylakautai.inkle.ui.components.DialogChoice
import com.kaylakautai.inkle.ui.components.DialogState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val appSettings: AppSettings,
    private val reminderScheduler: ReadingReminderScheduler,
    private val debugFlags: DebugFlagReset,
    private val fireRepository: FireRepository,
    private val authRepository: AuthRepository,
    private val clock: Clock,
    services: ViewModelServices
) : BaseViewModel(services) {

    val uiState: StateFlow<SettingsUiState>
        field: MutableStateFlow<SettingsUiState> = MutableStateFlow(
            SettingsUiState(
                theme = appSettings.themePreference.value,
                reminder = appSettings.reminder.value,
                aiSummariesEnabled = appSettings.aiSummariesEnabled.value,
                weekStart = appSettings.weekStart.value
            )
        )

    init {
        // The settings are the source of truth, so the screen shows what is really in effect.
        viewModelScope.launch {
            appSettings.themePreference.collect { theme -> uiState.update { it.copy(theme = theme) } }
        }
        viewModelScope.launch {
            appSettings.reminder.collect { reminder -> uiState.update { it.copy(reminder = reminder) } }
        }
        viewModelScope.launch {
            appSettings.aiSummariesEnabled.collect { enabled ->
                uiState.update { it.copy(aiSummariesEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            appSettings.weekStart.collect { weekStart ->
                uiState.update { it.copy(weekStart = weekStart) }
            }
        }
    }

    /** Takes effect straight away across the app; the choice is kept for next time. */
    fun onThemeSelected(preference: ThemePreference) {
        appSettings.setThemePreference(preference)
    }

    /**
     * Turns the daily reading reminder on or off. On Android 13+ the screen asks for notification
     * permission before calling this with `enabled = true`.
     */
    fun onReminderToggled(enabled: Boolean) {
        appSettings.setReminderEnabled(enabled)
        if (enabled) {
            val reminder = appSettings.reminder.value
            reminderScheduler.schedule(reminder.hour, reminder.minute)
        } else {
            reminderScheduler.cancel()
        }
    }

    /**
     * The reader declined notification permission (or notifications are turned off in the phone's
     * settings). Keeps the reminder off and explains how to turn notifications on.
     */
    fun onNotificationPermissionDenied() {
        appSettings.setReminderEnabled(false)
        reminderScheduler.cancel()
        showDialog(
            DialogState(
                title = getString(R.string.reminder_permission_title),
                message = getString(R.string.reminder_permission_message),
                primaryButtonText = getString(R.string.reminder_permission_open_settings),
                onPrimaryClick = {
                    dismissDialog()
                    uiState.update { it.copy(openNotificationSettings = true) }
                },
                secondaryButtonText = getString(R.string.reminder_permission_dismiss),
                onSecondaryClick = { dismissDialog() },
                onDismissRequest = { dismissDialog() }
            )
        )
    }

    /** The screen has opened the phone's notification settings. */
    fun onOpenNotificationSettingsHandled() {
        uiState.update { it.copy(openNotificationSettings = false) }
    }

    fun onReminderTimeClick() {
        uiState.update { it.copy(showReminderTimePicker = true) }
    }

    fun onReminderTimeDismissed() {
        uiState.update { it.copy(showReminderTimePicker = false) }
    }

    /** Saves the chosen reminder time and reschedules if reminders are on. */
    fun onReminderTimeSelected(hour: Int, minute: Int) {
        appSettings.setReminderTime(hour, minute)
        uiState.update { it.copy(showReminderTimePicker = false) }
        val reminder = appSettings.reminder.value
        if (reminder.enabled) {
            reminderScheduler.schedule(reminder.hour, reminder.minute)
        }
    }

    /** Turns AI chapter summaries on or off; takes effect straight away on the Session screen. */
    fun onAiSummariesToggled(enabled: Boolean) {
        appSettings.setAiSummariesEnabled(enabled)
    }

    /** Asks whether the reading week should start on Monday or Sunday. */
    fun onWeekStartClick() {
        val current = uiState.value.weekStart
        showDialog(
            DialogState(
                title = getString(R.string.settings_week_start_title),
                message = getString(R.string.settings_week_start_message),
                choices = WeekStart.entries.map { option ->
                    DialogChoice(
                        text = getString(
                            when (option) {
                                WeekStart.MONDAY -> R.string.settings_week_start_monday
                                WeekStart.SUNDAY -> R.string.settings_week_start_sunday
                            }
                        ),
                        selected = option == current,
                        onClick = {
                            appSettings.setWeekStart(option)
                            dismissDialog()
                        }
                    )
                },
                onDismissRequest = { dismissDialog() }
            )
        )
    }

    fun onAccountClick() = navigate(NavigateTo(Account))

    /** Opening the privacy policy link failed (for example, no browser is installed). */
    fun onPrivacyPolicyFailed() {
        showToast(getString(R.string.settings_privacy_error))
    }

    /**
     * Starts an export. Where it can be saved ([canSaveToDownloads]) the reader is asked whether
     * to share the files or save them to Downloads; where it can't, there's nothing to ask and
     * they go straight to the share sheet. Ignored while one is already being gathered.
     */
    fun onExportClick(canSaveToDownloads: Boolean) {
        if (uiState.value.isExportBusy) return
        if (authRepository.currentUserId == null) return
        if (!canSaveToDownloads) {
            gatherExport(ExportAction.SHARE)
            return
        }
        showDialog(
            DialogState(
                title = getString(R.string.export_choice_title),
                message = getString(R.string.export_choice_message),
                primaryButtonText = getString(R.string.export_choice_share),
                onPrimaryClick = {
                    dismissDialog()
                    gatherExport(ExportAction.SHARE)
                },
                secondaryButtonText = getString(R.string.export_choice_save),
                onSecondaryClick = {
                    dismissDialog()
                    gatherExport(ExportAction.SAVE)
                },
                // Tapping outside is "never mind".
                onDismissRequest = { dismissDialog() }
            )
        )
    }

    /**
     * Gathers the reader's books and sessions into CSV files to [action]. They're read afresh
     * first, so the files hold everything saved and not just what happens to be loaded. With
     * nothing saved there's nothing to share or save, and the reader is told.
     */
    private fun gatherExport(action: ExportAction) {
        if (uiState.value.isExportBusy) return
        val userId = authRepository.currentUserId ?: return
        viewModelScope.launch {
            uiState.update { it.copy(exporting = true) }
            try {
                val books = fireRepository.fetchSavedBooksByUser(userId).getOrThrow()
                val sessions = fireRepository.fetchSessions(userId)
                if (books.isEmpty() && sessions.isEmpty()) {
                    showToast(getString(R.string.export_empty))
                } else {
                    val export = buildReadingExport(books, sessions, clock.zone, LocalDate.now(clock))
                    uiState.update { it.copy(exportReady = ReadyExport(export, action)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Gathering the export failed: $e")
                showToast(getString(R.string.export_error))
            } finally {
                uiState.update { it.copy(exporting = false) }
            }
        }
    }

    /** The files were saved to the Downloads folder. */
    fun onExportSaved() {
        showToast(getString(R.string.export_saved))
    }

    /** The screen has taken the finished export (to share or save it, or because that failed). */
    fun onExportHandled() {
        uiState.update { it.copy(exportReady = null) }
    }

    /** The files couldn't be written, saved or shared. */
    fun onExportFailed() {
        showToast(getString(R.string.export_error))
    }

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

    /**
     * Debug builds only, from the developer menu on the version: turns the daily reminder on and
     * sets it one minute ahead of now so the notification can be tested straight away.
     */
    fun onDebugSetReminderInOneMinute() {
        if (!BuildConfig.DEBUG) return
        val target = ZonedDateTime.now(clock).plusMinutes(1)
        appSettings.setReminderTime(target.hour, target.minute)
        appSettings.setReminderEnabled(true)
        reminderScheduler.schedule(target.hour, target.minute)
        showToast(getString(R.string.debug_reminder_in_one_minute_done))
    }

    /** Debug builds only, from the developer menu on the version: opens Onboarding to retest it. */
    fun onDebugOpenOnboarding() {
        if (!BuildConfig.DEBUG) return
        navigate(NavigateTo(Onboarding()))
    }

    private companion object {
        const val TAG = "SettingsViewModel"
    }
}
