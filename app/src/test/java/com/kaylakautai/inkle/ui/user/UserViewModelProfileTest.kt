package com.kaylakautai.inkle.ui.user

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.Settings
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.FakeFirestore
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.TestData.UID
import com.kaylakautai.inkle.testing.collectNavigation
import com.kaylakautai.inkle.testing.fakeContext
import com.google.firebase.firestore.FieldValue
import com.kaylakautai.inkle.model.DISPLAY_NAME
import com.kaylakautai.inkle.model.MAX_READING_GOAL
import com.kaylakautai.inkle.model.QUOTE
import com.kaylakautai.inkle.model.READING_GOAL
import com.kaylakautai.inkle.model.REWARD
import com.kaylakautai.inkle.model.REWARD_YEAR
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.settings.WeekStart
import com.kaylakautai.inkle.testing.FakeSharedPreferences
import com.kaylakautai.inkle.testing.str
import io.mockk.verify
import java.util.Calendar
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Loading the profile screen and keeping it in sync with the repository. */
class UserViewModelProfileTest : BaseViewModelTest() {

    private val authRepository = FakeAuthRepository().apply { current = TestData.authUser }
    private val firestore = FakeFirestore(currentUserId = { authRepository.currentUserId })
    private val fireRepository = firestore.repository
    private val appSettings = AppSettings(FakeSharedPreferences())
    private val clock = FakeClock()
    private lateinit var viewModel: UserViewModel

    private val state get() = viewModel.uiState.value

    /** The profile as read back from Firestore (the document id is filled in). */
    private val loadedProfile = TestData.profile.copy(id = UID)

    @Before
    fun setUp() {
        viewModel = UserViewModel(
            fireRepository,
            authRepository,
            appSettings,
            clock,
            services()
        )
    }

    @Test
    fun weekStart_followsSettings() {
        assertEquals(WeekStart.MONDAY, state.weekStart)

        appSettings.setWeekStart(WeekStart.SUNDAY)

        assertEquals(WeekStart.SUNDAY, state.weekStart)
    }

    // region Loading

    @Test
    fun loadUser_showsProfileAndSavedBooks() = runTest {
        viewModel.loadUser()

        assertEquals(loadedProfile, state.user)
        assertEquals(TestData.books, state.books)
        assertEquals(LoadingState.Success, appUi.loadingFlow.value)
        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun loadUser_onlyShowsThisUsersBooks() = runTest {
        firestore.books = TestData.books + TestData.readingBook.copy(id = "theirs", userId = TestData.OTHER_UID)

        viewModel.loadUser()

        assertEquals(TestData.books, state.books)
    }

    @Test
    fun loadUser_noBooks_showsEmptyShelf() = runTest {
        firestore.books = emptyList()

        viewModel.loadUser()

        assertTrue(state.books.isEmpty())
        assertEquals(LoadingState.Success, appUi.loadingFlow.value)
    }

    @Test
    fun loadUser_signedOut_showsUnknownUserErrorAndFetchesNothing() = runTest {
        authRepository.current = null

        viewModel.loadUser()

        verify(exactly = 0) { firestore.users.document(any()) }
        assertNull(state.user)
        assertTrue(appUi.loadingFlow.value is LoadingState.Failed)
        assertErrorDialog(R.string.error_unknown_user)
    }

    @Test
    fun loadUser_profileReadFails_showsError() = runTest {
        firestore.userError = FakeFirestore.unavailable()

        viewModel.loadUser()

        assertNull(state.user)
        assertEquals(LoadingState.Failed("Firestore unavailable"), appUi.loadingFlow.value)
        assertErrorDialog(R.string.error_unknown)
    }

    @Test
    fun loadUser_profileDocumentMissing_showsError() = runTest {
        firestore.profile = null

        viewModel.loadUser()

        assertNull(state.user)
        assertTrue(appUi.loadingFlow.value is LoadingState.Failed)
        assertErrorDialog(R.string.error_unknown)
    }

    @Test
    fun loadUser_success_doesNotFlagBooks() = runTest {
        viewModel.loadUser()

        assertFalse(state.booksFailed)
    }

    @Test
    fun booksLoaded_falseUntilTheBooksHaveLoaded() = runTest {
        assertFalse(state.booksLoaded)

        viewModel.loadUser()

        assertTrue(state.booksLoaded)
    }

    @Test
    fun booksLoaded_staysFalseWhenTheBooksFailToLoad() = runTest {
        firestore.booksError = FakeFirestore.unavailable()

        viewModel.loadUser()

        assertFalse(state.booksLoaded)
    }

    @Test
    fun booksLoaded_staysTrueIfALaterRefreshFails() = runTest {
        viewModel.loadUser()
        firestore.booksError = FakeFirestore.unavailable()

        viewModel.onRetryBooksClick()

        assertTrue(state.booksLoaded)
    }

    @Test
    fun loadUser_booksReadFails_showsProfileAndFlagsBooks() = runTest {
        firestore.booksError = FakeFirestore.unavailable()

        viewModel.loadUser()

        assertEquals(loadedProfile, state.user)
        assertTrue(state.booksFailed)
        assertTrue(state.books.isEmpty())
        // The profile itself loaded, so no blocking error dialog.
        assertEquals(LoadingState.Success, appUi.loadingFlow.value)
        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun retryBooks_succeeds_showsBooksAndClearsFlag() = runTest {
        firestore.booksError = FakeFirestore.unavailable()
        viewModel.loadUser()

        firestore.booksError = null
        viewModel.onRetryBooksClick()

        assertFalse(state.booksFailed)
        assertEquals(TestData.books, state.books)
        assertEquals(LoadingState.Success, appUi.loadingFlow.value)
    }

    @Test
    fun retryBooks_failsAgain_keepsFlag() = runTest {
        firestore.booksError = FakeFirestore.unavailable()
        viewModel.loadUser()

        viewModel.onRetryBooksClick()

        assertTrue(state.booksFailed)
        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun loadUser_onResumeAfterBooksFailed_clearsFlagWhenTheyLoad() = runTest {
        firestore.booksError = FakeFirestore.unavailable()
        viewModel.loadUser()

        // e.g. connection came back while the app was in the background.
        firestore.booksError = null
        viewModel.loadUser()

        assertFalse(state.booksFailed)
        assertEquals(TestData.books, state.books)
    }

    @Test
    fun loadUser_onResume_picksUpChangesMadeElsewhere() = runTest {
        viewModel.loadUser()

        // e.g. edited on another device, or a book saved from Details.
        firestore.profile = TestData.profile.copy(displayName = TestData.EDITED_DISPLAY_NAME)
        firestore.books = TestData.books + TestData.otherReadingBook
        viewModel.loadUser()

        assertEquals(TestData.EDITED_DISPLAY_NAME, state.user?.displayName)
        assertEquals(TestData.books + TestData.otherReadingBook, state.books)
    }

    // endregion

    // region Staying in sync

    @Test
    fun repositoryUpdates_showWithoutReloading() = runTest {
        viewModel.loadUser()

        // Another screen (e.g. Edit profile) refreshes the shared repository.
        firestore.profile = TestData.profile.copy(quote = "Know your own happiness.")
        fireRepository.fetchUser(UID)

        assertEquals("Know your own happiness.", state.user?.quote)
    }

    @Test
    fun repositoryCleared_clearsTheScreen() = runTest {
        viewModel.loadUser()

        fireRepository.clearUserData()

        assertNull(state.user)
        assertTrue(state.books.isEmpty())
    }

    // endregion

    // region Goal and reward (back of the stamp card)

    private val thisYear = Calendar.getInstance().get(Calendar.YEAR)

    @Test
    fun saveGoalAndReward_savesBothForThisYearAndShowsThem() = runTest {
        // As on the Dashboard: the shared profile updates itself when the document changes.
        fireRepository.startListening(UID)
        viewModel.loadUser()

        viewModel.onSaveGoalAndReward(goal = 6, reward = "  a spa day ")

        assertEquals(
            mapOf(READING_GOAL to 6, REWARD to "a spa day", REWARD_YEAR to thisYear),
            firestore.userUpdates.single()
        )
        assertEquals(6, state.user?.readingGoal)
        assertEquals("a spa day", state.user?.rewardFor(thisYear))
        assertEquals(str(R.string.stamp_card_saved), appUi.toastFlow.value)
    }

    @Test
    fun loadUser_putsTheClocksYearInState() = runTest {
        clock.set(2031, java.time.Month.JANUARY, 2)

        viewModel.loadUser()

        assertEquals(2031, state.year)
    }

    @Test
    fun saveGoalAndReward_savesTheRewardForTheClocksYear() = runTest {
        clock.set(2031, java.time.Month.JANUARY, 2)
        viewModel.loadUser()

        viewModel.onSaveGoalAndReward(goal = 6, reward = "a spa day")

        assertEquals(2031, firestore.userUpdates.single()[REWARD_YEAR])
    }

    @Test
    fun saveGoalAndReward_blankReward_removesIt() = runTest {
        firestore.profile = TestData.profile.copy(reward = "a spa day", rewardYear = thisYear)
        fireRepository.startListening(UID)
        viewModel.loadUser()

        viewModel.onSaveGoalAndReward(goal = 8, reward = "  ")

        val saved = firestore.userUpdates.single()
        assertTrue(saved[REWARD] is FieldValue)
        assertTrue(saved[REWARD_YEAR] is FieldValue)
        assertNull(state.user?.rewardFor(thisYear))
    }

    @Test
    fun saveGoalAndReward_keepsTheGoalInRangeAndLimitsTheReward() = runTest {
        viewModel.loadUser()

        viewModel.onSaveGoalAndReward(goal = MAX_READING_GOAL + 5, reward = "x".repeat(TextLimits.REWARD + 20))

        val saved = firestore.userUpdates.single()
        assertEquals(MAX_READING_GOAL, saved[READING_GOAL])
        assertEquals(TextLimits.REWARD, (saved[REWARD] as String).length)
    }

    @Test
    fun saveGoalAndReward_writeFails_saysSo() = runTest {
        viewModel.loadUser()
        firestore.userWriteError = FakeFirestore.unavailable()

        viewModel.onSaveGoalAndReward(goal = 6, reward = "a spa day")

        assertEquals(str(R.string.stamp_card_save_error), appUi.toastFlow.value)
        assertEquals(TestData.profile.readingGoal, state.user?.readingGoal)
    }

    @Test
    fun saveGoalAndReward_signedOut_savesNothing() = runTest {
        authRepository.current = null

        viewModel.onSaveGoalAndReward(goal = 6, reward = "a spa day")

        assertTrue(firestore.userUpdates.isEmpty())
    }

    // endregion

    // region Inline profile editing

    @Test
    fun startProfileEdit_prefillsAndTrimsLongLegacyValues() = runTest {
        firestore.profile = TestData.profile.copy(
            displayName = "n".repeat(TextLimits.DISPLAY_NAME + 4),
            quote = "q".repeat(TextLimits.QUOTE + 10)
        )
        viewModel.loadUser()

        viewModel.onStartProfileEdit()

        val edit = state.profileEdit!!
        assertEquals(TextLimits.DISPLAY_NAME, edit.displayNameInput.length)
        assertEquals(TextLimits.QUOTE, edit.bioInput.length)
        assertFalse(edit.displayNameError)
    }

    @Test
    fun profileEdit_limitsInputsAndClearsBlankNameError() = runTest {
        viewModel.loadUser()
        viewModel.onStartProfileEdit()

        viewModel.onDisplayNameInputChange("   ")
        viewModel.onSaveProfileEdit()
        assertTrue(state.profileEdit!!.displayNameError)
        assertTrue(firestore.userUpdates.isEmpty())

        viewModel.onDisplayNameInputChange("x".repeat(TextLimits.DISPLAY_NAME + 5))
        viewModel.onBioInputChange("y".repeat(TextLimits.QUOTE + 5))

        assertEquals(TextLimits.DISPLAY_NAME, state.profileEdit!!.displayNameInput.length)
        assertFalse(state.profileEdit!!.displayNameError)
        assertEquals(TextLimits.QUOTE, state.profileEdit!!.bioInput.length)
    }

    @Test
    fun profileEdit_saveWritesTrimmedNameAndBio_closesEditorAndUpdatesHeader() = runTest {
        fireRepository.startListening(UID)
        viewModel.loadUser()
        viewModel.onStartProfileEdit()
        viewModel.onDisplayNameInputChange("  ${TestData.EDITED_DISPLAY_NAME}  ")
        viewModel.onBioInputChange("Know your own happiness.")

        viewModel.onSaveProfileEdit()

        assertEquals(
            mapOf(
                DISPLAY_NAME to TestData.EDITED_DISPLAY_NAME,
                QUOTE to "Know your own happiness."
            ),
            firestore.userUpdates.single()
        )
        assertNull(state.profileEdit)
        assertEquals(str(R.string.update_user_saved), appUi.toastFlow.value)
        assertEquals(TestData.EDITED_DISPLAY_NAME, state.user?.displayName)
        assertEquals("Know your own happiness.", state.user?.quote)
    }

    @Test
    fun profileEdit_saveFailure_keepsEditsOpenAndToastsError() = runTest {
        viewModel.loadUser()
        viewModel.onStartProfileEdit()
        viewModel.onDisplayNameInputChange(TestData.EDITED_DISPLAY_NAME)
        firestore.userWriteError = FakeFirestore.unavailable()

        viewModel.onSaveProfileEdit()

        assertEquals(TestData.EDITED_DISPLAY_NAME, state.profileEdit?.displayNameInput)
        assertFalse(state.profileEdit!!.saving)
        assertEquals(str(R.string.update_user_error), appUi.toastFlow.value)
    }

    @Test
    fun profileEdit_cancelDiscardsEditsAndResumingMidEditKeepsThem() = runTest {
        viewModel.loadUser()
        viewModel.onStartProfileEdit()
        viewModel.onDisplayNameInputChange(TestData.EDITED_DISPLAY_NAME)

        viewModel.loadUser()
        assertEquals(TestData.EDITED_DISPLAY_NAME, state.profileEdit?.displayNameInput)

        viewModel.onCancelProfileEdit()
        assertNull(state.profileEdit)
    }

    @Test
    fun displayNameForSave_trimsSpacesAndRejectsBlank() {
        assertNull(displayNameForSave(""))
        assertNull(displayNameForSave("   "))
        assertNull(displayNameForSave("\n\t"))
        assertEquals(TestData.DISPLAY_NAME, displayNameForSave(TestData.DISPLAY_NAME))
        assertEquals(TestData.DISPLAY_NAME, displayNameForSave("  ${TestData.DISPLAY_NAME} "))
    }

    // endregion

    @Test
    fun navigateToSettings_opensSettings() = runTest {
        val events = mutableListOf<NavigationEvent?>()
        collectNavigation(appUi, into = events)

        viewModel.navigateToSettings()

        assertEquals(listOf<NavigationEvent?>(NavigateTo(Settings)), events)
    }
}
