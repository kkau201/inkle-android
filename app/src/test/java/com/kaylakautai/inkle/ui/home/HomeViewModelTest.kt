package com.kaylakautai.inkle.ui.home

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.common.DependencyContextWrapper
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MUser
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.TestData.UID
import com.kaylakautai.inkle.testing.collectNavigation
import com.kaylakautai.inkle.testing.fakeContext
import com.kaylakautai.inkle.ui.destinations.DetailsScreenDestination
import com.kaylakautai.inkle.ui.model.Avatar
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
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
    private val fireRepository = mockk<FireRepository>().also { repo ->
        every { repo.user } returns cachedUser
        every { repo.savedBooks } returns liveBooks
    }
    private lateinit var viewModel: HomeViewModel

    @Before
    fun setUp() {
        viewModel = HomeViewModel(
            fireRepository,
            authRepository,
            DependencyContextWrapper(fakeContext())
        )
        viewModel.setMainViewModel(mainViewModel)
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
                userAvatar = Avatar.AVATAR_3,
                displayName = TestData.DISPLAY_NAME,
                readingList = TestData.books
            ),
            viewModel.uiState.value
        )
        assertEquals(LoadingState.Success, mainViewModel.loadingFlow.value)
        assertNull(mainViewModel.dialogFlow.value)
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
        assertEquals(LoadingState.Success, mainViewModel.loadingFlow.value)
    }

    @Test
    fun onLoad_signedOut_showsUnknownUserErrorAndFetchesNothing() = runTest {
        authRepository.current = null

        viewModel.onLoad()

        coVerify(exactly = 0) { fireRepository.fetchUser(any()) }
        coVerify(exactly = 0) { fireRepository.fetchSavedBooksByUser() }
        assertNull(viewModel.uiState.value)
        assertTrue(mainViewModel.loadingFlow.value is LoadingState.Failed)
        assertErrorDialog(R.string.error_unknown_user)
    }

    @Test
    fun onLoad_userFetchFails_showsErrorAndSkipsBooks() = runTest {
        givenUserFetch(null, error = IllegalStateException("Firestore unavailable"))

        viewModel.onLoad()

        coVerify(exactly = 0) { fireRepository.fetchSavedBooksByUser() }
        assertNull(viewModel.uiState.value)
        assertEquals(LoadingState.Failed("Firestore unavailable"), mainViewModel.loadingFlow.value)
        assertErrorDialog(R.string.error_unknown)
    }

    @Test
    fun onLoad_cancelled_showsNoError() = runTest {
        givenUserFetch(TestData.profile)
        // e.g. the user leaves the screen mid-load: cancellation isn't a failure.
        coEvery { fireRepository.fetchSavedBooksByUser() } throws CancellationException("left")

        viewModel.onLoad()

        assertNull(mainViewModel.dialogFlow.value)
        assertTrue(mainViewModel.loadingFlow.value !is LoadingState.Failed)
    }

    @Test
    fun onLoad_booksFetchFails_showsErrorAndLeavesStateEmpty() = runTest {
        givenUserFetch(TestData.profile)
        givenBooksFetch(null, error = IllegalStateException("Firestore unavailable"))

        viewModel.onLoad()

        assertNull(viewModel.uiState.value)
        assertEquals(LoadingState.Failed("Firestore unavailable"), mainViewModel.loadingFlow.value)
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

        mainViewModel.dialogFlow.value!!.onPrimaryClick!!()

        assertNull(mainViewModel.dialogFlow.value)
    }

    // endregion

    @Test
    fun onBookClick_navigatesToThatBooksDetails() = runTest {
        val events = mutableListOf<NavigationEvent?>()
        collectNavigation(mainViewModel, into = events)

        viewModel.onBookClick(TestData.readingBook.id!!)

        val event = events.filterIsInstance<NavigateTo>().single()
        assertEquals(DetailsScreenDestination(TestData.readingBook.id!!).route, event.to.route)
    }

    // region HomeUiState

    @Test
    fun currentReadingList_onlyBooksStartedButNotFinished() {
        val state = HomeUiState(readingList = TestData.books)

        assertEquals(listOf(TestData.readingBook), state.currentReadingList)
    }

    // endregion
}
