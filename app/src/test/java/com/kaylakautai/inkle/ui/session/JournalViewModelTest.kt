package com.kaylakautai.inkle.ui.session

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.nav.Dashboard
import com.kaylakautai.inkle.nav.Journal
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.repo.PageUpdate
import com.kaylakautai.inkle.repo.WriteResult
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.TestData.UID
import com.kaylakautai.inkle.testing.str
import com.kaylakautai.inkle.ui.dashboard.DashboardTab
import com.kaylakautai.inkle.ui.dashboard.PendingDashboardTab
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class JournalViewModelTest : BaseViewModelTest() {

    private val authRepository = FakeAuthRepository().apply { current = TestData.authUser }
    private val liveBooks = MutableStateFlow<List<MBook>>(emptyList())
    private val liveSessions = MutableStateFlow<List<MSession>>(emptyList())
    private val fireRepository = mockk<FireRepository>().also { repo ->
        every { repo.savedBooks } returns liveBooks
        every { repo.sessions } returns liveSessions
    }
    private val pendingTab = PendingDashboardTab()
    private val pendingSessionLog = PendingSessionLog()

    private val firstSitting = TestData.session.copy(endPage = 20)
    private val latestSitting = MSession(
        id = "session-2",
        userId = UID,
        googleBookId = TestData.readingBook.googleBookId,
        pages = 12,
        endPage = 32
    )

    @Before
    fun setUp() {
        liveBooks.value = TestData.books
        liveSessions.value = listOf(TestData.session)
        coEvery { fireRepository.fetchSavedBooksByUser(UID) } returns Result.success(TestData.books)
        coEvery { fireRepository.fetchSessions(UID) } returns listOf(TestData.session)
        coEvery { fireRepository.deleteSession(any(), any()) } returns WriteResult.SAVED
    }

    private fun createViewModel(
        bookId: String = TestData.readingBook.googleBookId!!
    ) = JournalViewModel(
        fireRepository = fireRepository,
        authRepository = authRepository,
        pendingTab = pendingTab,
        pendingSessionLog = pendingSessionLog,
        args = Journal(bookId = bookId),
        services = services()
    )

    @Test
    fun readingBook_exposesOnlyItsSessionsAndAllowsRemoval() = runTest {
        val otherSession = TestData.session.copy(id = "other", googleBookId = "gb-other")
        liveSessions.value = listOf(TestData.session, otherSession)

        val viewModel = createViewModel()
        val state = viewModel.uiState.value

        assertEquals(TestData.readingBook, state.book)
        assertEquals(listOf(TestData.session), state.sessions)
        assertTrue(state.isReading)
    }

    @Test
    fun finishedBook_isReadOnly() = runTest {
        val finishedSession = TestData.session.copy(
            id = "session-fin",
            googleBookId = TestData.finishedBook.googleBookId
        )
        liveSessions.value = listOf(finishedSession)

        val viewModel = createViewModel(bookId = TestData.finishedBook.googleBookId!!)
        val state = viewModel.uiState.value

        assertEquals(TestData.finishedBook, state.book)
        assertEquals(listOf(finishedSession), state.sessions)
        assertFalse(state.isReading)
    }

    @Test
    fun onLogSessionClick_requestsSessionLogAndReturnsToDashboard() = runTest {
        collectNavigation()
        val viewModel = createViewModel()

        viewModel.onLogSessionClick()

        assertEquals(DashboardTab.Session, pendingTab.requested.value)
        assertEquals(TestData.readingBook.googleBookId, pendingSessionLog.requestedBookId.value)
        assertEquals(listOf(NavigateTo(Dashboard, clearBackStack = true)), navigationEvents)
    }

    @Test
    fun onRemoveSession_confirm_deletesAndShowsToast() = runTest {
        val viewModel = createViewModel()

        viewModel.onRemoveSession(TestData.session)
        assertEquals(str(R.string.session_remove_title), dialog().title)
        dialog().onPrimaryClick!!()

        coVerify { fireRepository.deleteSession(TestData.session.id!!, null) }
        assertNull(appUi.dialogFlow.value)
        assertEquals(str(R.string.session_removed), appUi.toastFlow.value)
    }

    @Test
    fun onRemoveSession_offline_saysItWillSync() = runTest {
        coEvery { fireRepository.deleteSession(any(), any()) } returns WriteResult.SAVED_OFFLINE
        val viewModel = createViewModel()

        viewModel.onRemoveSession(TestData.session)
        dialog().onPrimaryClick!!()

        assertEquals(str(R.string.removed_offline_toast), appUi.toastFlow.value)
    }

    @Test
    fun onRemoveSession_cancel_deletesNothing() = runTest {
        val viewModel = createViewModel()

        viewModel.onRemoveSession(TestData.session)
        dialog().onSecondaryClick!!()

        coVerify(exactly = 0) { fireRepository.deleteSession(any(), any()) }
        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun onRemoveSession_unsavedSession_showsNoDialog() {
        val viewModel = createViewModel()

        viewModel.onRemoveSession(TestData.session.copy(id = null))

        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun onRemoveSession_deleteFails_showsErrorToast() = runTest {
        coEvery { fireRepository.deleteSession(any(), any()) } throws IllegalStateException("rejected")
        val viewModel = createViewModel()

        viewModel.onRemoveSession(TestData.session)
        dialog().onPrimaryClick!!()

        assertEquals(str(R.string.session_error), appUi.toastFlow.value)
    }

    @Test
    fun onRemoveSession_latest_movesBookBackToWhereItBegan() = runTest {
        liveBooks.value = listOf(TestData.readingBook.copy(currentPage = 32))
        liveSessions.value = listOf(latestSitting, firstSitting)
        val viewModel = createViewModel()

        viewModel.onRemoveSession(latestSitting)
        dialog().onPrimaryClick!!()

        coVerify {
            fireRepository.deleteSession(latestSitting.id!!, PageUpdate(TestData.readingBook.id!!, 20))
        }
    }

    @Test
    fun onRemoveSession_older_leavesBookPageAlone() = runTest {
        liveBooks.value = listOf(TestData.readingBook.copy(currentPage = 32))
        liveSessions.value = listOf(latestSitting, firstSitting)
        val viewModel = createViewModel()

        viewModel.onRemoveSession(firstSitting)
        dialog().onPrimaryClick!!()

        coVerify { fireRepository.deleteSession(firstSitting.id!!, null) }
    }
}
