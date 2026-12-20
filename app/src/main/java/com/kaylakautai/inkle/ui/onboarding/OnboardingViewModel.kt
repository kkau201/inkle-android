package com.kaylakautai.inkle.ui.onboarding

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.currentYear
import com.kaylakautai.inkle.model.READING_GOAL
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.model.asReadingGoal
import com.kaylakautai.inkle.model.limitTo
import com.kaylakautai.inkle.nav.Dashboard
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.Onboarding
import com.kaylakautai.inkle.reminder.ReadingReminderScheduler
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.ui.components.DialogState
import com.kaylakautai.inkle.ui.dashboard.DashboardTab
import com.kaylakautai.inkle.ui.dashboard.PendingDashboardTab
import com.kaylakautai.inkle.ui.user.rewardUpdates
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock

@HiltViewModel(assistedFactory = OnboardingViewModel.Factory::class)
class OnboardingViewModel @AssistedInject constructor(
    @Assisted private val route: Onboarding,
    private val fireRepository: FireRepository,
    private val authRepository: AuthRepository,
    private val appSettings: AppSettings,
    private val reminderScheduler: ReadingReminderScheduler,
    private val pendingTab: PendingDashboardTab,
    clock: Clock,
    services: ViewModelServices
) : BaseViewModel(services) {

    @AssistedFactory
    interface Factory {
        fun create(route: Onboarding): OnboardingViewModel
    }

    val uiState: StateFlow<OnboardingUiState>
        field: MutableStateFlow<OnboardingUiState> = MutableStateFlow(
            OnboardingUiState(
                year = clock.currentYear(),
                reminderHour = appSettings.reminder.value.hour,
                reminderMinute = appSettings.reminder.value.minute
            )
        )

    // region Step 1: Yearly reading goal

    fun onGoalChanged(goal: Int) {
        uiState.update { it.copy(goal = goal.asReadingGoal()) }
    }

    fun onRewardChanged(raw: String) {
        uiState.update { it.copy(reward = raw.limitTo(TextLimits.REWARD)) }
    }

    /** Saves the chosen yearly goal and optional reward, then moves on to the reminder step. */
    fun onSaveGoalAndContinue() {
        val state = uiState.value
        if (state.savingGoal) return
        val userId = authRepository.currentUserId
        if (userId == null) {
            advanceTo(OnboardingStep.REMINDER)
            return
        }
        viewModelScope.launch {
            uiState.update { it.copy(savingGoal = true) }
            try {
                fireRepository.updateUser(
                    userId = userId,
                    userUpdates = mapOf(READING_GOAL to state.goal.asReadingGoal()) +
                        rewardUpdates(state.reward.limitTo(TextLimits.REWARD), year = state.year)
                )
                advanceTo(OnboardingStep.REMINDER)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Saving onboarding goal failed: $e")
                showToast(getString(R.string.stamp_card_save_error))
            } finally {
                uiState.update { it.copy(savingGoal = false) }
            }
        }
    }

    fun onSkipGoal() = advanceTo(OnboardingStep.REMINDER)

    // endregion

    // region Step 2: Daily reading reminder

    fun onReminderTimeClick() {
        uiState.update { it.copy(showReminderTimePicker = true) }
    }

    fun onReminderTimeDismissed() {
        uiState.update { it.copy(showReminderTimePicker = false) }
    }

    fun onReminderTimeSelected(hour: Int, minute: Int) {
        uiState.update {
            it.copy(
                reminderHour = hour.coerceIn(0, 23),
                reminderMinute = minute.coerceIn(0, 59),
                showReminderTimePicker = false
            )
        }
    }

    /**
     * Called once notification permission is granted (or not needed): saves and schedules the
     * daily reminder at the chosen time, then moves on to the final step.
     */
    fun onEnableReminder() {
        val state = uiState.value
        appSettings.setReminderTime(state.reminderHour, state.reminderMinute)
        appSettings.setReminderEnabled(true)
        reminderScheduler.schedule(state.reminderHour, state.reminderMinute)
        advanceTo(OnboardingStep.FIRST_BOOK)
    }

    /**
     * The reader declined notification permission (or notifications are turned off in system
     * settings). Keeps reminders off and explains how to turn notifications on.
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

    fun onOpenNotificationSettingsHandled() {
        uiState.update { it.copy(openNotificationSettings = false) }
    }

    fun onSkipReminder() = advanceTo(OnboardingStep.FIRST_BOOK)

    // endregion

    // region Step 3: Start your shelf & navigation

    fun onFindBookClick() {
        pendingTab.request(DashboardTab.Search)
        finishOnboarding()
    }

    fun onExploreClick() = finishOnboarding()

    fun onSkipAll() = finishOnboarding()

    fun onBackClick() {
        val previous = when (uiState.value.step) {
            OnboardingStep.GOAL -> return
            OnboardingStep.REMINDER -> OnboardingStep.GOAL
            OnboardingStep.FIRST_BOOK -> OnboardingStep.REMINDER
        }
        advanceTo(previous)
    }

    private fun advanceTo(step: OnboardingStep) {
        uiState.update { it.copy(step = step) }
    }

    private fun finishOnboarding() {
        route.verifyEmail?.let { email ->
            showDialog(
                DialogState(
                    title = getString(R.string.verify_email_sent_title),
                    message = getString(R.string.verify_email_sent_message, email),
                    primaryButtonText = getString(R.string.verify_email_sent_ok),
                    onPrimaryClick = { dismissDialog() },
                    onDismissRequest = { dismissDialog() }
                )
            )
        }
        navigate(NavigateTo(to = Dashboard, clearBackStack = true))
    }

    // endregion

    private companion object {
        const val TAG = "OnboardingViewModel"
    }
}
