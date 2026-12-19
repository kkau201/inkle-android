package com.kaylakautai.inkle.ui.home

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MUser
import com.kaylakautai.inkle.nav.Details
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.nav.Recap
import com.kaylakautai.inkle.ui.recap.RecapPromptDismissals
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.FakeSharedPreferences
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.TestData.UID
import com.kaylakautai.inkle.testing.collectNavigation
import com.kaylakautai.inkle.testing.fakeContext
import com.kaylakautai.inkle.model.MSession
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.time.Month
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.coroutines.cancellation.CancellationException

class HomeViewModelTest : BaseViewModelTest() {

    private val authRepository = FakeAuthRepository().apply { current = TestData.authUser }
    private val cachedUser = MutableStateFlow<MUser?>(null)
    private val liveBooks = MutableStateFlow<List<MBook>>(emptyList())
    private val liveSessions = MutableStateFlow<List<MSession>>(emptyList())
    private val fireRepository = mockk<FireRepository>().also { repo ->
        every { repo.user } returns cachedUser
        every { repo.savedBooks } returns liveBooks
        every { repo.sessions } returns liveSessions
    }
    private val clock = FakeClock()
    private val dismissals = RecapPromptDismissals(FakeSharedPreferences())
    private lateinit var viewModel: HomeViewModel

    @Before
    fun setUp() {
        clock.set(2026, Month.JUNE, 15)
        viewModel = HomeViewModel(
            fireRepository,
            authRepository,
            clock,
            dismissals,
            services()
        )
    }

    private fun givenUserFetch(user: MUser?, error: Exception? = null) {
        coEvery { fireRepository.fetchUser(UID) } returns
            if (error != null) Result.failure(error) else Result.success(user)
    }

    private fun givenBooksFetch(books: List<MBook>?, error: Exception? = null) {
        coEvery { fireRepository.fetchSavedBooksByUser() } returns
            if (error != null) Result.failure(error) else Result.success(books.orEmpty())
    }

    // region onLoad

    @Test
    fun onLoad_fetchesUserAndBooksIntoUiState() = runTest {
        givenUserFetch(TestData.profile)
        givenBooksFetch(TestData.books)

        viewModel.onLoad()

        assertEquals(
            HomeUiState(
                displayName = TestData.DISPLAY_NAME,
                readingList = TestData.books
            ),
            viewModel.uiState.value
        )
        assertEquals(LoadingState.Success, appUi.loadingFlow.value)
        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun onLoad_userAlreadyCached_doesNotRefetchUser() = runTest {
        cachedUser.value = TestData.profile
        givenBooksFetch(TestData.books)

        viewModel.onLoad()

        coVerify(exactly = 0) { fireRepository.fetchUser(any()) }
        assertEquals(TestData.DISPLAY_NAME, viewModel.uiState.value?.displayName)
    }

    @Test
    fun onLoad_noBooks_showsEmptyReadingList() = runTest {
        givenUserFetch(TestData.profile)
        givenBooksFetch(emptyList())

        viewModel.onLoad()

        assertTrue(viewModel.uiState.value!!.readingList.isEmpty())
        assertEquals(LoadingState.Success, appUi.loadingFlow.value)
    }

    @Test
    fun onLoad_signedOut_showsUnknownUserErrorAndFetchesNothing() = runTest {
        authRepository.current = null

        viewModel.onLoad()

        coVerify(exactly = 0) { fireRepository.fetchUser(any()) }
        coVerify(exactly = 0) { fireRepository.fetchSavedBooksByUser() }
        assertNull(viewModel.uiState.value)
        assertTrue(appUi.loadingFlow.value is LoadingState.Failed)
        assertErrorDialog(R.string.error_unknown_user)
    }

    @Test
    fun onLoad_userFetchFails_showsErrorAndSkipsBooks() = runTest {
        givenUserFetch(null, error = IllegalStateException("Firestore unavailable"))

        viewModel.onLoad()

        coVerify(exactly = 0) { fireRepository.fetchSavedBooksByUser() }
        assertNull(viewModel.uiState.value)
        assertEquals(LoadingState.Failed("Firestore unavailable"), appUi.loadingFlow.value)
        assertErrorDialog(R.string.error_unknown)
    }

    @Test
    fun onLoad_cancelled_showsNoError() = runTest {
        givenUserFetch(TestData.profile)
        // e.g. the user leaves the screen mid-load: cancellation isn't a failure.
        coEvery { fireRepository.fetchSavedBooksByUser() } throws CancellationException("left")

        viewModel.onLoad()

        assertNull(appUi.dialogFlow.value)
        assertTrue(appUi.loadingFlow.value !is LoadingState.Failed)
    }

    @Test
    fun onLoad_booksFetchFails_showsErrorAndLeavesStateEmpty() = runTest {
        givenUserFetch(TestData.profile)
        givenBooksFetch(null, error = IllegalStateException("Firestore unavailable"))

        viewModel.onLoad()

        assertNull(viewModel.uiState.value)
        assertEquals(LoadingState.Failed("Firestore unavailable"), appUi.loadingFlow.value)
        assertErrorDialog(R.string.error_unknown)
    }

    @Test
    fun booksChangeAfterLoad_updatesShelf() = runTest {
        givenUserFetch(TestData.profile)
        givenBooksFetch(TestData.books)
        viewModel.onLoad()

        liveBooks.value = listOf(TestData.readingBook)

        assertEquals(listOf(TestData.readingBook), viewModel.uiState.value?.readingList)
    }

    @Test
    fun profileChangeAfterLoad_updatesGreeting() = runTest {
        givenUserFetch(TestData.profile)
        givenBooksFetch(TestData.books)
        viewModel.onLoad()

        cachedUser.value = TestData.profile.copy(displayName = TestData.EDITED_DISPLAY_NAME)

        assertEquals(TestData.EDITED_DISPLAY_NAME, viewModel.uiState.value?.displayName)
    }

    @Test
    fun booksChangeBeforeLoadSucceeds_staysLoading() = runTest {
        givenUserFetch(null, error = IllegalStateException("Firestore unavailable"))
        viewModel.onLoad()

        liveBooks.value = TestData.books

        assertNull(viewModel.uiState.value)
    }

    @Test
    fun errorDialog_okDismissesIt() = runTest {
        authRepository.current = null
        viewModel.onLoad()

        appUi.dialogFlow.value!!.onPrimaryClick!!()

        assertNull(appUi.dialogFlow.value)
    }

    // endregion

    @Test
    fun onBookClick_navigatesToThatBooksDetails() = runTest {
        val events = mutableListOf<NavigationEvent?>()
        collectNavigation(appUi, into = events)

        viewModel.onBookClick(TestData.readingBook.id!!)

        val event = events.filterIsInstance<NavigateTo>().single()
        assertEquals(Details(TestData.readingBook.id!!), event.to)
    }

    // region Year receipt prompt

    /** Finished during 2026, so a 2026 receipt has something on it. */
    private val finishedIn2026 = TestData.finishedBook.copy(
        startedReading = FakeClock.timestampAt(2026, Month.MARCH, 1),
        finishedReading = FakeClock.timestampAt(2026, Month.MARCH, 20)
    )

    private fun loadOn(year: Int, month: Month, day: Int, books: List<MBook> = listOf(finishedIn2026)) {
        clock.set(year, month, day)
        givenUserFetch(TestData.profile)
        givenBooksFetch(books)
        viewModel.onLoad()
    }

    @Test
    fun recapPrompt_lateDecemberWithReading_offersThisYear() = runTest {
        loadOn(2026, Month.DECEMBER, 22)

        assertEquals(2026, viewModel.uiState.value?.recapPromptYear)
    }

    @Test
    fun recapPrompt_earlyJanuary_offersTheYearThatJustEnded() = runTest {
        loadOn(2027, Month.JANUARY, 3)

        assertEquals(2026, viewModel.uiState.value?.recapPromptYear)
    }

    @Test
    fun recapPrompt_outsideTheWindow_isNotOffered() = runTest {
        loadOn(2026, Month.NOVEMBER, 30)
        assertNull(viewModel.uiState.value?.recapPromptYear)

        loadOn(2027, Month.JANUARY, 8)
        assertNull(viewModel.uiState.value?.recapPromptYear)
    }

    @Test
    fun recapPrompt_aYearWithNothingToPrint_isNotOffered() = runTest {
        loadOn(2026, Month.DECEMBER, 22, books = emptyList())

        assertNull(viewModel.uiState.value?.recapPromptYear)
    }

    @Test
    fun recapPrompt_dismissed_goesAwayAndStaysAway() = runTest {
        loadOn(2026, Month.DECEMBER, 22)

        viewModel.onRecapPromptDismiss()
        assertNull(viewModel.uiState.value?.recapPromptYear)

        viewModel.onLoad()
        assertNull(viewModel.uiState.value?.recapPromptYear)
        assertTrue(dismissals.isDismissed(2026))
    }

    @Test
    fun recapPrompt_dismissingOneYear_doesNotHideTheNext() = runTest {
        loadOn(2026, Month.DECEMBER, 22)
        viewModel.onRecapPromptDismiss()

        loadOn(2027, Month.DECEMBER, 22, books = listOf(finishedIn2026.copy(
            finishedReading = FakeClock.timestampAt(2027, Month.MARCH, 20)
        )))

        assertEquals(2027, viewModel.uiState.value?.recapPromptYear)
    }

    @Test
    fun recapPrompt_click_opensTheYearsReceiptAndClosesThePrompt() = runTest {
        val events = mutableListOf<NavigationEvent?>()
        collectNavigation(appUi, into = events)
        loadOn(2026, Month.DECEMBER, 22)

        viewModel.onRecapPromptClick()

        assertEquals(Recap(year = 2026), events.filterIsInstance<NavigateTo>().single().to)
        assertNull(viewModel.uiState.value?.recapPromptYear)
        assertTrue(dismissals.isDismissed(2026))
    }

    @Test
    fun recapPrompt_clickWithNothingOffered_doesNothing() = runTest {
        val events = mutableListOf<NavigationEvent?>()
        collectNavigation(appUi, into = events)
        loadOn(2026, Month.JUNE, 15)

        viewModel.onRecapPromptClick()

        assertTrue(events.filterIsInstance<NavigateTo>().isEmpty())
    }

    // endregion

    // region HomeUiState

    @Test
    fun currentReadingList_onlyBooksStartedButNotFinished() {
        val state = HomeUiState(readingList = TestData.books)

        assertEquals(listOf(TestData.readingBook), state.currentReadingList)
    }

    // endregion
}
