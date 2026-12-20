package com.kaylakautai.inkle.ui.settings

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.common.DebugFlag
import com.kaylakautai.inkle.common.DebugFlagReset
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.nav.Account
import com.kaylakautai.inkle.nav.NavigateBack
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.nav.Onboarding
import com.kaylakautai.inkle.reminder.ReadingReminderScheduler
import com.kaylakautai.inkle.reminder.ReminderSetting
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.settings.ThemePreference
import com.kaylakautai.inkle.settings.WeekStart
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.FakeSharedPreferences
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.TestData.UID
import com.kaylakautai.inkle.testing.collectNavigation
import com.kaylakautai.inkle.testing.str
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.time.Month
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    private val authRepository = FakeAuthRepository().apply { current = TestData.authUser }
    private val fireRepository = mockk<FireRepository>()
    private val reminderScheduler = FakeReminderScheduler()
    private val clock = FakeClock().apply { set(2026, Month.DECEMBER, 20) }

    private fun viewModel() =
        SettingsViewModel(settings, reminderScheduler, debugFlags, fireRepository, authRepository, clock, services())

    /** Books with real dates, as saved ones have (the shared reading and finished fixtures use mocks). */
    private val savedBooks = listOf(TestData.libraryBook, TestData.datedFinishedBook)

    private fun givenSavedData(books: List<MBook> = savedBooks, sessions: List<MSession> = listOf(TestData.session)) {
        coEvery { fireRepository.fetchSavedBooksByUser(UID) } returns Result.success(books)
        coEvery { fireRepository.fetchSessions(UID) } returns sessions
    }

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

    // region Daily reading reminder

    @Test
    fun reminder_startsWithWhatIsSaved() {
        settings.setReminderEnabled(true)
        settings.setReminderTime(hour = 19, minute = 15)

        assertEquals(ReminderSetting(enabled = true, hour = 19, minute = 15), viewModel().uiState.value.reminder)
    }

    @Test
    fun reminder_turningOn_savesAndSchedulesAtTheSavedTime() {
        settings.setReminderTime(hour = 21, minute = 30)
        val viewModel = viewModel()

        viewModel.onReminderToggled(true)

        assertTrue(viewModel.uiState.value.reminder.enabled)
        assertTrue(AppSettings(prefs).reminder.value.enabled)
        assertEquals(listOf(21 to 30), reminderScheduler.scheduled)
        assertEquals(0, reminderScheduler.cancellations)
    }

    @Test
    fun reminder_turningOff_savesAndCancels() {
        settings.setReminderEnabled(true)
        val viewModel = viewModel()

        viewModel.onReminderToggled(false)

        assertFalse(viewModel.uiState.value.reminder.enabled)
        assertFalse(AppSettings(prefs).reminder.value.enabled)
        assertEquals(1, reminderScheduler.cancellations)
    }

    @Test
    fun reminder_decliningNotificationPermission_keepsItOffAndExplainsHowToEnable() = runTest {
        val viewModel = viewModel()

        viewModel.onNotificationPermissionDenied()

        assertFalse(viewModel.uiState.value.reminder.enabled)
        assertEquals(1, reminderScheduler.cancellations)
        assertEquals(str(R.string.reminder_permission_title), dialog().title)
        assertEquals(str(R.string.reminder_permission_message), dialog().message)
        assertEquals(str(R.string.reminder_permission_open_settings), dialog().primaryButtonText)
        assertEquals(str(R.string.reminder_permission_dismiss), dialog().secondaryButtonText)

        dialog().onPrimaryClick!!()

        assertNull(appUi.dialogFlow.value)
        assertTrue(viewModel.uiState.value.openNotificationSettings)

        viewModel.onOpenNotificationSettingsHandled()
        assertFalse(viewModel.uiState.value.openNotificationSettings)
    }

    @Test
    fun reminder_dismissingPermissionDialog_doesNotOpenSettings() = runTest {
        val viewModel = viewModel()
        viewModel.onNotificationPermissionDenied()

        dialog().onSecondaryClick!!()

        assertNull(appUi.dialogFlow.value)
        assertFalse(viewModel.uiState.value.openNotificationSettings)
    }

    @Test
    fun reminder_openingAndDismissingTimePicker_updatesVisibility() {
        val viewModel = viewModel()

        viewModel.onReminderTimeClick()
        assertTrue(viewModel.uiState.value.showReminderTimePicker)

        viewModel.onReminderTimeDismissed()
        assertFalse(viewModel.uiState.value.showReminderTimePicker)
    }

    @Test
    fun reminder_pickingATimeWhileOn_savesClosesPickerAndReschedules() {
        settings.setReminderEnabled(true)
        val viewModel = viewModel()
        viewModel.onReminderTimeClick()

        viewModel.onReminderTimeSelected(hour = 18, minute = 45)

        assertFalse(viewModel.uiState.value.showReminderTimePicker)
        assertEquals(ReminderSetting(enabled = true, hour = 18, minute = 45), viewModel.uiState.value.reminder)
        assertEquals(listOf(18 to 45), reminderScheduler.scheduled)
    }

    @Test
    fun reminder_pickingATimeWhileOff_savesWithoutScheduling() {
        val viewModel = viewModel()
        viewModel.onReminderTimeClick()

        viewModel.onReminderTimeSelected(hour = 18, minute = 45)

        assertFalse(viewModel.uiState.value.showReminderTimePicker)
        assertEquals(ReminderSetting(enabled = false, hour = 18, minute = 45), viewModel.uiState.value.reminder)
        assertTrue(reminderScheduler.scheduled.isEmpty())
    }

    // endregion

    // region AI chapter summaries

    @Test
    fun aiSummaries_startsWithWhatIsSaved() {
        settings.setAiSummariesEnabled(false)

        assertFalse(viewModel().uiState.value.aiSummariesEnabled)
    }

    @Test
    fun aiSummaries_toggling_savesAndShowsIt() {
        val viewModel = viewModel()

        viewModel.onAiSummariesToggled(false)

        assertFalse(viewModel.uiState.value.aiSummariesEnabled)
        assertFalse(AppSettings(prefs).aiSummariesEnabled.value)

        viewModel.onAiSummariesToggled(true)

        assertTrue(viewModel.uiState.value.aiSummariesEnabled)
        assertTrue(AppSettings(prefs).aiSummariesEnabled.value)
    }

    // endregion

    // region Start of week

    @Test
    fun weekStart_startsWithWhatIsSaved() {
        settings.setWeekStart(WeekStart.SUNDAY)

        assertEquals(WeekStart.SUNDAY, viewModel().uiState.value.weekStart)
    }

    @Test
    fun weekStart_dialogOffersMondayAndSunday_andPickingOneSavesAndDismisses() = runTest {
        val viewModel = viewModel()

        viewModel.onWeekStartClick()

        assertEquals(str(R.string.settings_week_start_title), dialog().title)
        assertEquals(
            listOf(str(R.string.settings_week_start_monday), str(R.string.settings_week_start_sunday)),
            dialog().choices.map { it.text }
        )
        assertEquals(listOf(true, false), dialog().choices.map { it.selected })

        dialog().choices[1].onClick()

        assertNull(appUi.dialogFlow.value)
        assertEquals(WeekStart.SUNDAY, viewModel.uiState.value.weekStart)
        assertEquals(WeekStart.SUNDAY, AppSettings(prefs).weekStart.value)
    }

    @Test
    fun weekStart_dismissingDialog_leavesChoiceUnchanged() = runTest {
        val viewModel = viewModel()
        viewModel.onWeekStartClick()

        dialog().onDismissRequest!!()

        assertNull(appUi.dialogFlow.value)
        assertEquals(WeekStart.MONDAY, viewModel.uiState.value.weekStart)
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

    @Test
    fun privacyPolicy_whenBrowserCantOpen_showsAToast() = runTest {
        viewModel().onPrivacyPolicyFailed()

        assertEquals(str(R.string.settings_privacy_error), appUi.toastFlow.value)
    }

    // endregion

    // region Export: the choice

    @Test
    fun export_whereItCanBeSaved_asksWhetherToShareOrSave_andGathersNothingYet() = runTest {
        givenSavedData()
        val viewModel = viewModel()

        viewModel.onExportClick(canSaveToDownloads = true)

        assertEquals(str(R.string.export_choice_title), dialog().title)
        assertEquals(str(R.string.export_choice_share), dialog().primaryButtonText)
        assertEquals(str(R.string.export_choice_save), dialog().secondaryButtonText)
        coVerify(exactly = 0) { fireRepository.fetchSavedBooksByUser(any<String>()) }
        assertFalse(viewModel.uiState.value.exporting)
    }

    @Test
    fun export_choosingShare_gathersTheFilesToShare() = runTest {
        givenSavedData()
        val viewModel = viewModel()
        viewModel.onExportClick(canSaveToDownloads = true)

        dialog().onPrimaryClick!!()

        assertEquals(ExportAction.SHARE, viewModel.uiState.value.exportReady!!.action)
        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun export_choosingSave_gathersTheSameFilesToSave() = runTest {
        givenSavedData()
        val viewModel = viewModel()
        viewModel.onExportClick(canSaveToDownloads = true)

        dialog().onSecondaryClick!!()

        val ready = viewModel.uiState.value.exportReady!!
        assertEquals(ExportAction.SAVE, ready.action)
        assertEquals("inkle-books-2026-12-20.csv", ready.files.booksFileName)
        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun export_tappingOutsideTheChoice_doesNothing() = runTest {
        givenSavedData()
        val viewModel = viewModel()
        viewModel.onExportClick(canSaveToDownloads = true)

        dialog().onDismissRequest!!()

        assertNull(appUi.dialogFlow.value)
        assertNull(viewModel.uiState.value.exportReady)
        coVerify(exactly = 0) { fireRepository.fetchSavedBooksByUser(any<String>()) }
    }

    @Test
    fun export_whereItCantBeSaved_goesStraightToTheShareSheet() = runTest {
        givenSavedData()
        val viewModel = viewModel()

        viewModel.onExportClick(canSaveToDownloads = false)

        assertNull(appUi.dialogFlow.value)
        assertEquals(ExportAction.SHARE, viewModel.uiState.value.exportReady!!.action)
    }

    @Test
    fun export_whileAlreadyGathering_isIgnored_whichEverWayItWasStarted() = runTest {
        val gate = CompletableDeferred<Result<List<MBook>>>()
        coEvery { fireRepository.fetchSavedBooksByUser(UID) } coAnswers { gate.await() }
        coEvery { fireRepository.fetchSessions(UID) } returns listOf(TestData.session)
        val viewModel = viewModel()

        viewModel.onExportClick(canSaveToDownloads = false)
        assertTrue(viewModel.uiState.value.exporting)
        // Neither a second tap nor a choice dialog while the first is under way.
        viewModel.onExportClick(canSaveToDownloads = true)
        assertNull(appUi.dialogFlow.value)
        gate.complete(Result.success(savedBooks))

        coVerify(exactly = 1) { fireRepository.fetchSavedBooksByUser(UID) }
        assertEquals(ExportAction.SHARE, viewModel.uiState.value.exportReady!!.action)
    }

    @Test
    fun export_whileFinishedExportIsWaitingForTheScreen_isIgnored() = runTest {
        givenSavedData()
        val viewModel = viewModel()
        viewModel.onExportClick(canSaveToDownloads = false)

        viewModel.onExportClick(canSaveToDownloads = true)

        assertNull(appUi.dialogFlow.value)
        coVerify(exactly = 1) { fireRepository.fetchSavedBooksByUser(UID) }
    }

    // endregion

    // region Export: gathering the files

    @Test
    fun export_gathersBothFilesFromWhatIsSaved_namedForToday() = runTest {
        givenSavedData()
        val viewModel = viewModel()

        viewModel.onExportClick(canSaveToDownloads = false)

        val export = viewModel.uiState.value.exportReady!!.files
        assertEquals("inkle-books-2026-12-20.csv", export.booksFileName)
        assertEquals("inkle-sessions-2026-12-20.csv", export.sessionsFileName)
        savedBooks.forEach { assertTrue(export.booksCsv.contains(it.title!!)) }
        assertTrue(export.sessionsCsv.contains(TestData.session.googleBookId!!))
        assertFalse(viewModel.uiState.value.exporting)
    }

    @Test
    fun export_readsEverythingAfresh_notJustWhatIsLoaded() = runTest {
        givenSavedData()

        viewModel().onExportClick(canSaveToDownloads = false)

        coVerify(exactly = 1) { fireRepository.fetchSavedBooksByUser(UID) }
        coVerify(exactly = 1) { fireRepository.fetchSessions(UID) }
    }

    @Test
    fun export_withNothingSaved_tellsTheReader_andSharesNothing() = runTest {
        givenSavedData(books = emptyList(), sessions = emptyList())
        val viewModel = viewModel()

        viewModel.onExportClick(canSaveToDownloads = false)

        assertNull(viewModel.uiState.value.exportReady)
        assertEquals(str(R.string.export_empty), appUi.toastFlow.value)
        assertFalse(viewModel.uiState.value.exporting)
    }

    @Test
    fun export_aBookWithNoSessionsYet_isStillWorthExporting() = runTest {
        givenSavedData(books = savedBooks, sessions = emptyList())
        val viewModel = viewModel()

        viewModel.onExportClick(canSaveToDownloads = false)

        assertNotNull(viewModel.uiState.value.exportReady)
    }

    @Test
    fun export_sessionsWithNoBooksLeftOnTheShelf_areStillWorthExporting() = runTest {
        givenSavedData(books = emptyList(), sessions = listOf(TestData.session))
        val viewModel = viewModel()

        viewModel.onExportClick(canSaveToDownloads = false)

        assertNotNull(viewModel.uiState.value.exportReady)
    }

    @Test
    fun export_booksCantBeRead_showsAnError() = runTest {
        coEvery { fireRepository.fetchSavedBooksByUser(UID) } returns Result.failure(IllegalStateException("offline"))
        val viewModel = viewModel()

        viewModel.onExportClick(canSaveToDownloads = false)

        assertNull(viewModel.uiState.value.exportReady)
        assertEquals(str(R.string.export_error), appUi.toastFlow.value)
        assertFalse(viewModel.uiState.value.exporting)
    }

    @Test
    fun export_sessionsCantBeRead_showsAnError() = runTest {
        coEvery { fireRepository.fetchSavedBooksByUser(UID) } returns Result.success(savedBooks)
        coEvery { fireRepository.fetchSessions(UID) } throws IllegalStateException("offline")
        val viewModel = viewModel()

        viewModel.onExportClick(canSaveToDownloads = false)

        assertNull(viewModel.uiState.value.exportReady)
        assertEquals(str(R.string.export_error), appUi.toastFlow.value)
    }

    @Test
    fun export_signedOut_doesNothing() = runTest {
        authRepository.current = null
        val viewModel = viewModel()

        viewModel.onExportClick(canSaveToDownloads = false)
        viewModel.onExportClick(canSaveToDownloads = true)

        assertNull(appUi.dialogFlow.value)
        coVerify(exactly = 0) { fireRepository.fetchSavedBooksByUser(any<String>()) }
        assertFalse(viewModel.uiState.value.exporting)
    }

    // endregion

    // region Export: afterwards

    @Test
    fun export_onceTheScreenHasTakenIt_isClearedSoItIsHandledOnlyOnce() = runTest {
        givenSavedData()
        val viewModel = viewModel()
        viewModel.onExportClick(canSaveToDownloads = false)

        viewModel.onExportHandled()

        assertNull(viewModel.uiState.value.exportReady)
    }

    @Test
    fun export_whenSaved_saysSo() = runTest {
        viewModel().onExportSaved()

        assertEquals(str(R.string.export_saved), appUi.toastFlow.value)
    }

    @Test
    fun export_ifTheFilesCantBeSharedOrSaved_saysSo() = runTest {
        viewModel().onExportFailed()

        assertEquals(str(R.string.export_error), appUi.toastFlow.value)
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

    @Test
    fun debugSetReminderInOneMinute_enablesSavesOneMinuteAheadAndSchedules() = runTest {
        clock.set(2026, Month.DECEMBER, 20, hour = 13, minute = 54)
        val viewModel = viewModel()

        viewModel.onDebugSetReminderInOneMinute()

        assertEquals(ReminderSetting(enabled = true, hour = 13, minute = 55), viewModel.uiState.value.reminder)
        assertEquals(listOf(13 to 55), reminderScheduler.scheduled)
        assertEquals(str(R.string.debug_reminder_in_one_minute_done), appUi.toastFlow.value)
    }

    @Test
    fun debugSetReminderInOneMinute_rollsOverMidnight() = runTest {
        clock.set(2026, Month.DECEMBER, 20, hour = 23, minute = 59)
        val viewModel = viewModel()

        viewModel.onDebugSetReminderInOneMinute()

        assertEquals(ReminderSetting(enabled = true, hour = 0, minute = 0), viewModel.uiState.value.reminder)
        assertEquals(listOf(0 to 0), reminderScheduler.scheduled)
    }

    @Test
    fun debugOpenOnboarding_opensTheOnboardingScreen() = runTest {
        val events = mutableListOf<NavigationEvent?>()
        collectNavigation(appUi, into = events)

        viewModel().onDebugOpenOnboarding()

        assertEquals(listOf<NavigationEvent?>(NavigateTo(Onboarding())), events)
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
