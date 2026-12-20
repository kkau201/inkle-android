package com.kaylakautai.inkle.ui.onboarding

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.model.MAX_READING_GOAL
import com.kaylakautai.inkle.model.MIN_READING_GOAL
import com.kaylakautai.inkle.model.READING_GOAL
import com.kaylakautai.inkle.model.REWARD
import com.kaylakautai.inkle.model.REWARD_YEAR
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.nav.Dashboard
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.nav.Onboarding
import com.kaylakautai.inkle.reminder.ReadingReminderScheduler
import com.kaylakautai.inkle.reminder.ReminderSetting
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.repo.WriteResult
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.FakeSharedPreferences
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.TestData.UID
import com.kaylakautai.inkle.testing.collectNavigation
import com.kaylakautai.inkle.testing.str
import com.kaylakautai.inkle.ui.dashboard.DashboardTab
import com.kaylakautai.inkle.ui.dashboard.PendingDashboardTab
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import java.time.Month
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingViewModelTest : BaseViewModelTest() {

    private val authRepository = FakeAuthRepository().apply { current = TestData.authUser }
    private val fireRepository = mockk<FireRepository>().also {
        coEvery { it.updateUser(any(), any()) } returns WriteResult.SAVED
    }
    private val prefs = FakeSharedPreferences()
    private val appSettings = AppSettings(prefs)
    private val reminderScheduler = FakeReminderScheduler()
    private val pendingTab = PendingDashboardTab()
    private val clock = FakeClock().apply { set(2026, Month.DECEMBER, 20) }

    private fun viewModel(route: Onboarding = Onboarding()) = OnboardingViewModel(
        route = route,
        fireRepository = fireRepository,
        authRepository = authRepository,
        appSettings = appSettings,
        reminderScheduler = reminderScheduler,
        pendingTab = pendingTab,
        clock = clock,
        services = services()
    )

    // region Step 1: Goal

    @Test
    fun startsOnGoalStepWithCurrentYearAndSavedReminderTime() {
        appSettings.setReminderTime(hour = 19, minute = 30)

        val state = viewModel().uiState.value

        assertEquals(OnboardingStep.GOAL, state.step)
        assertEquals(2026, state.year)
        assertEquals(19, state.reminderHour)
        assertEquals(30, state.reminderMinute)
    }

    @Test
    fun goalIsClampedAndRewardIsLimited() {
        val viewModel = viewModel()

        viewModel.onGoalChanged(0)
        assertEquals(MIN_READING_GOAL, viewModel.uiState.value.goal)

        viewModel.onGoalChanged(999)
        assertEquals(MAX_READING_GOAL, viewModel.uiState.value.goal)

        val oversized = "a".repeat(TextLimits.REWARD + 20)
        viewModel.onRewardChanged(oversized)
        assertEquals(TextLimits.REWARD, viewModel.uiState.value.reward.length)
    }

    @Test
    fun saveGoalAndContinue_writesGoalAndRewardThenAdvancesToReminder() = runTest {
        val updates = slot<Map<String, Any?>>()
        coEvery { fireRepository.updateUser(UID, capture(updates)) } returns WriteResult.SAVED
        val viewModel = viewModel()
        viewModel.onGoalChanged(12)
        viewModel.onRewardChanged("  Bookshop trip  ")

        viewModel.onSaveGoalAndContinue()

        assertEquals(12, updates.captured[READING_GOAL])
        assertEquals("Bookshop trip", updates.captured[REWARD])
        assertEquals(2026, updates.captured[REWARD_YEAR])
        assertEquals(OnboardingStep.REMINDER, viewModel.uiState.value.step)
        assertFalse(viewModel.uiState.value.savingGoal)
    }

    @Test
    fun saveGoalAndContinue_whenWriteFails_toastsAndStaysOnGoalStep() = runTest {
        coEvery { fireRepository.updateUser(UID, any()) } throws IllegalStateException("offline")
        val viewModel = viewModel()

        viewModel.onSaveGoalAndContinue()

        assertEquals(OnboardingStep.GOAL, viewModel.uiState.value.step)
        assertEquals(str(R.string.stamp_card_save_error), appUi.toastFlow.value)
        assertFalse(viewModel.uiState.value.savingGoal)
    }

    @Test
    fun saveGoalAndContinue_whileAlreadySaving_ignoresSecondTap() = runTest {
        val gate = CompletableDeferred<WriteResult>()
        coEvery { fireRepository.updateUser(UID, any()) } coAnswers { gate.await() }
        val viewModel = viewModel()

        viewModel.onSaveGoalAndContinue()
        assertTrue(viewModel.uiState.value.savingGoal)
        viewModel.onSaveGoalAndContinue()
        gate.complete(WriteResult.SAVED)

        coVerify(exactly = 1) { fireRepository.updateUser(UID, any()) }
        assertEquals(OnboardingStep.REMINDER, viewModel.uiState.value.step)
    }

    @Test
    fun skipGoal_advancesWithoutWriting() = runTest {
        val viewModel = viewModel()

        viewModel.onSkipGoal()

        assertEquals(OnboardingStep.REMINDER, viewModel.uiState.value.step)
        coVerify(exactly = 0) { fireRepository.updateUser(any(), any()) }
    }

    // endregion

    // region Step 2: Reminder

    @Test
    fun reminderTimePicker_opensUpdatesAndDismisses() {
        val viewModel = viewModel()

        viewModel.onReminderTimeClick()
        assertTrue(viewModel.uiState.value.showReminderTimePicker)

        viewModel.onReminderTimeSelected(hour = 21, minute = 15)
        assertFalse(viewModel.uiState.value.showReminderTimePicker)
        assertEquals(21, viewModel.uiState.value.reminderHour)
        assertEquals(15, viewModel.uiState.value.reminderMinute)

        viewModel.onReminderTimeClick()
        viewModel.onReminderTimeDismissed()
        assertFalse(viewModel.uiState.value.showReminderTimePicker)
    }

    @Test
    fun enableReminder_savesSchedulesAndAdvancesToFirstBook() {
        val viewModel = viewModel()
        viewModel.onSkipGoal()
        viewModel.onReminderTimeSelected(hour = 19, minute = 45)

        viewModel.onEnableReminder()

        assertEquals(ReminderSetting(enabled = true, hour = 19, minute = 45), AppSettings(prefs).reminder.value)
        assertEquals(listOf(19 to 45), reminderScheduler.scheduled)
        assertEquals(OnboardingStep.FIRST_BOOK, viewModel.uiState.value.step)
    }

    @Test
    fun notificationPermissionDenied_keepsOffAndExplainsHowToEnable() = runTest {
        val viewModel = viewModel()
        viewModel.onSkipGoal()

        viewModel.onNotificationPermissionDenied()

        assertFalse(AppSettings(prefs).reminder.value.enabled)
        assertEquals(1, reminderScheduler.cancellations)
        assertEquals(OnboardingStep.REMINDER, viewModel.uiState.value.step)
        assertEquals(str(R.string.reminder_permission_title), dialog().title)

        dialog().onPrimaryClick!!()

        assertNull(appUi.dialogFlow.value)
        assertTrue(viewModel.uiState.value.openNotificationSettings)

        viewModel.onOpenNotificationSettingsHandled()
        assertFalse(viewModel.uiState.value.openNotificationSettings)
    }

    @Test
    fun skipReminder_advancesWithoutEnablingOrScheduling() {
        val viewModel = viewModel()
        viewModel.onSkipGoal()

        viewModel.onSkipReminder()

        assertEquals(OnboardingStep.FIRST_BOOK, viewModel.uiState.value.step)
        assertFalse(AppSettings(prefs).reminder.value.enabled)
        assertTrue(reminderScheduler.scheduled.isEmpty())
    }

    // endregion

    // region Step 3 & navigation

    @Test
    fun findBook_requestsSearchTabAndOpensDashboard() = runTest {
        val events = mutableListOf<NavigationEvent?>()
        collectNavigation(appUi, into = events)
        val viewModel = viewModel()

        viewModel.onFindBookClick()

        assertEquals(DashboardTab.Search, pendingTab.requested.value)
        assertEquals(listOf<NavigationEvent?>(NavigateTo(Dashboard, clearBackStack = true)), events)
    }

    @Test
    fun exploreAndSkipAll_openDashboardWithoutChangingTab() = runTest {
        val events = mutableListOf<NavigationEvent?>()
        collectNavigation(appUi, into = events)

        viewModel().onExploreClick()

        assertNull(pendingTab.requested.value)
        assertEquals(listOf<NavigationEvent?>(NavigateTo(Dashboard, clearBackStack = true)), events)
    }

    @Test
    fun verifyEmailOnRoute_showsCheckYourEmailDialogWhenFinishing() = runTest {
        val events = mutableListOf<NavigationEvent?>()
        collectNavigation(appUi, into = events)
        val viewModel = viewModel(Onboarding(verifyEmail = "reader@example.com"))
        assertNull(appUi.dialogFlow.value)

        viewModel.onSkipAll()

        assertEquals(str(R.string.verify_email_sent_title), dialog().title)
        assertEquals(str(R.string.verify_email_sent_message), dialog().message)
        assertEquals(listOf<NavigationEvent?>(NavigateTo(Dashboard, clearBackStack = true)), events)
    }

    @Test
    fun back_stepsBackThroughTheFlow() {
        val viewModel = viewModel()
        viewModel.onSkipGoal()
        viewModel.onSkipReminder()
        assertEquals(OnboardingStep.FIRST_BOOK, viewModel.uiState.value.step)

        viewModel.onBackClick()
        assertEquals(OnboardingStep.REMINDER, viewModel.uiState.value.step)

        viewModel.onBackClick()
        assertEquals(OnboardingStep.GOAL, viewModel.uiState.value.step)

        viewModel.onBackClick()
        assertEquals(OnboardingStep.GOAL, viewModel.uiState.value.step)
    }

    // endregion

    private class FakeReminderScheduler : ReadingReminderScheduler {
        val scheduled = mutableListOf<Pair<Int, Int>>()
        var cancellations = 0

        override fun schedule(hour: Int, minute: Int) {
            scheduled += hour to minute
        }

        override fun ensureScheduled(hour: Int, minute: Int) {
            scheduled += hour to minute
        }

        override fun cancel() {
            cancellations++
        }
    }
}
