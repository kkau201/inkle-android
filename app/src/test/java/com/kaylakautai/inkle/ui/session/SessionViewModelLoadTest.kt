package com.kaylakautai.inkle.ui.session

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.nav.Details
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.TestData.UID
import com.kaylakautai.inkle.testing.str
import com.kaylakautai.inkle.ui.dashboard.DashboardTab
import io.mockk.coEvery
import io.mockk.coVerify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Month

/** Loading the Session tab: which books it offers, in what order, and keeping them current. */
class SessionViewModelLoadTest : SessionViewModelTestBase() {

    // region Loading

    @Test
    fun initialState_dateIsTodayAndBooksNotYetLoaded() {
        assertEquals(todayYear, state.year)
        assertEquals(todayMonth, state.month)
        assertEquals(todayDay.toString(), state.day)
        assertFalse(state.booksLoaded)
    }

    @Test
    fun onLoad_succeeds_hasNoLoadError() = runTest {
        viewModel.onLoad()

        assertFalse(state.loadFailed)
    }

    @Test
    fun onLoad_signedOut_showsLoadErrorAndFetchesNothing() = runTest {
        authRepository.current = null

        viewModel.onLoad()

        coVerify(exactly = 0) { fireRepository.fetchSavedBooksByUser(any<String>()) }
        assertFalse(state.booksLoaded)
        assertTrue(state.loadFailed)
    }

    @Test
    fun onLoad_booksFetchFails_showsLoadErrorNotSaveToast() = runTest {
        givenSavedBooks(null, error = IllegalStateException("Firestore unavailable"))

        viewModel.onLoad()

        assertFalse(state.booksLoaded)
        assertTrue(state.loadFailed)
        assertNull(appUi.toastFlow.value)
    }

    @Test
    fun onLoad_sessionsFetchFails_showsLoadError() = runTest {
        coEvery { fireRepository.fetchSessions(UID) } throws IllegalStateException("offline")

        viewModel.onLoad()

        assertFalse(state.booksLoaded)
        assertTrue(state.loadFailed)
    }

    @Test
    fun onRetryClick_afterFailedLoad_loadsAndClearsError() = runTest {
        givenSavedBooks(null, error = IllegalStateException("Firestore unavailable"))
        viewModel.onLoad()
        givenSavedBooks(TestData.books + TestData.otherReadingBook)

        viewModel.onRetryClick()

        assertTrue(state.booksLoaded)
        assertFalse(state.loadFailed)
        assertEquals(listOf(TestData.otherReadingBook, TestData.readingBook), state.books)
        assertEquals(listOf(TestData.session), state.sessions)
    }

    @Test
    fun onRetryClick_failsAgain_keepsShowingError() = runTest {
        givenSavedBooks(null, error = IllegalStateException("Firestore unavailable"))
        viewModel.onLoad()

        viewModel.onRetryClick()

        assertFalse(state.booksLoaded)
        assertTrue(state.loadFailed)
    }

    // endregion

    // region Which books are offered

    @Test
    fun onLoad_showsOnlyReadingBooks_andWithNothingReadYetSortsThemByTitle() = runTest {
        viewModel.onLoad()

        assertEquals(listOf(TestData.otherReadingBook, TestData.readingBook), state.books)
        assertTrue(state.booksLoaded)
        assertEquals(listOf(TestData.session), state.sessions)
        assertEquals(TestData.otherReadingBook.googleBookId, state.selectedBookId)
    }

    @Test
    fun onLoad_noReadingBooks_loadedButEmptyWithNoSelection() = runTest {
        givenSavedBooks(listOf(TestData.libraryBook, TestData.finishedBook))

        viewModel.onLoad()

        assertTrue(state.booksLoaded)
        assertTrue(state.books.isEmpty())
        assertNull(state.selectedBookId)
    }

    @Test
    fun onLoad_keepsSelectedBookIfStillReading() = runTest {
        viewModel.onBookSelected(TestData.readingBook.googleBookId!!)

        viewModel.onLoad()

        assertEquals(TestData.readingBook.googleBookId, state.selectedBookId)
    }

    @Test
    fun onLoad_selectedBookNoLongerReading_selectsFirstReadingBook() = runTest {
        viewModel.onBookSelected(TestData.finishedBook.googleBookId!!)

        viewModel.onLoad()

        assertEquals(TestData.otherReadingBook.googleBookId, state.selectedBookId)
    }

    @Test
    fun onLoad_bookWithoutGoogleId_isSelectedByDocumentId() = runTest {
        val legacy = TestData.readingBook.copy(googleBookId = null)
        givenSavedBooks(listOf(legacy))

        viewModel.onLoad()

        assertEquals(legacy.id, state.selectedBookId)
    }

    // endregion

    // region The order: the book read most recently first

    /** A session for [book], read on [day] of March 2026. */
    private fun readOn(book: MBook, day: Int) = TestData.session.copy(
        id = "read-${book.googleBookId}-$day",
        googleBookId = book.googleBookId,
        readAt = FakeClock.timestampAt(2026, Month.MARCH, day)
    )

    @Test
    fun onLoad_showsTheBookReadMostRecentlyFirst_andSelectsIt() = runTest {
        // Mansfield Park sorts first by title, but Persuasion was read more recently.
        givenSessions(listOf(readOn(TestData.otherReadingBook, 2), readOn(TestData.readingBook, 5)))

        viewModel.onLoad()

        assertEquals(listOf(TestData.readingBook, TestData.otherReadingBook), state.books)
        assertEquals(TestData.readingBook.googleBookId, state.selectedBookId)
    }

    @Test
    fun aBookNotReadYet_comesAfterTheOnesThatHave() = runTest {
        // Mansfield Park sorts first by title but has nothing read.
        givenSessions(listOf(readOn(TestData.readingBook, 5)))

        viewModel.onLoad()

        assertEquals(listOf(TestData.readingBook, TestData.otherReadingBook), state.books)
    }

    @Test
    fun readingAnotherBook_movesItToTheFront_withoutChangingTheSelection() = runTest {
        givenSessions(listOf(readOn(TestData.otherReadingBook, 2), readOn(TestData.readingBook, 5)))
        viewModel.onLoad()
        viewModel.onBookSelected(TestData.otherReadingBook.googleBookId!!)

        // The other book is read again, later, and the listener sends the new session.
        liveSessions.value = listOf(
            readOn(TestData.otherReadingBook, 9),
            readOn(TestData.otherReadingBook, 2),
            readOn(TestData.readingBook, 5)
        )

        assertEquals(listOf(TestData.otherReadingBook, TestData.readingBook), state.books)
        assertEquals(TestData.otherReadingBook.googleBookId, state.selectedBookId)
    }

    @Test
    fun onStartLog_offersTheBookReadMostRecentlyFirst() = runTest {
        givenSessions(listOf(readOn(TestData.otherReadingBook, 2), readOn(TestData.readingBook, 5)))
        viewModel.onLoad()
        // Nothing chosen by hand: the form starts on the book last read.
        viewModel.onBookSelected("nothing-selected")

        viewModel.onStartLog()

        assertEquals(TestData.readingBook.googleBookId, state.selectedBookId)
    }

    // endregion

    // region Staying current

    @Test
    fun sessionsChangeAfterLoad_updatesJournal() = runTest {
        viewModel.onLoad()

        liveSessions.value = listOf(newSession, TestData.session)

        assertEquals(listOf(newSession, TestData.session), state.sessions)
    }

    @Test
    fun booksChangeAfterLoad_updatesBooksAndMovesSelectionOffFinishedBook() = runTest {
        viewModel.onLoad()

        // otherReadingBook (selected) was finished on another device.
        liveBooks.value = listOf(TestData.readingBook)

        assertEquals(listOf(TestData.readingBook), state.books)
        assertEquals(TestData.readingBook.googleBookId, state.selectedBookId)
    }

    @Test
    fun changesAfterFailedLoad_areIgnored() = runTest {
        givenSavedBooks(null, error = IllegalStateException("Firestore unavailable"))
        viewModel.onLoad()

        liveSessions.value = listOf(newSession)
        liveBooks.value = listOf(TestData.readingBook)

        assertFalse(state.booksLoaded)
        assertTrue(state.sessions.isEmpty())
        assertTrue(state.books.isEmpty())
    }

    @Test
    fun pendingSessionLog_requestedBeforeLoad_selectsBookAndOpensLogOnLoad() = runTest {
        pendingSessionLog.request(TestData.otherReadingBook.googleBookId!!)

        viewModel.onLoad()

        assertEquals(TestData.otherReadingBook.googleBookId, state.selectedBookId)
        assertTrue(state.logging)
        assertNull(pendingSessionLog.requestedBookId.value)
    }

    @Test
    fun pendingSessionLog_requestedAfterLoad_selectsBookAndOpensLogImmediately() = runTest {
        viewModel.onLoad()
        assertFalse(state.logging)

        pendingSessionLog.request(TestData.otherReadingBook.googleBookId!!)

        assertEquals(TestData.otherReadingBook.googleBookId, state.selectedBookId)
        assertTrue(state.logging)
        assertNull(pendingSessionLog.requestedBookId.value)
    }

    @Test
    fun emptyState_listsWantToReadBooksAndCanStartOneOrFindMore() = runTest {
        givenSavedBooks(listOf(TestData.libraryBook, TestData.finishedBook))
        viewModel.onLoad()

        assertTrue(state.books.isEmpty())
        assertEquals(listOf(TestData.libraryBook), state.wantToReadBooks)

        viewModel.onStartBook(TestData.libraryBook)

        coVerify {
            fireRepository.updateBook(
                TestData.libraryBook.id!!,
                match {
                    it[StoredBook.STARTED_READING] != null &&
                        it[StoredBook.FINISHED_READING] == null &&
                        it[StoredBook.DID_NOT_FINISH] == null
                }
            )
        }
        assertEquals(TestData.libraryBook.googleBookId, state.selectedBookId)
        assertEquals(str(R.string.session_started_book), appUi.toastFlow.value)

        viewModel.onFindBooksClick()
        assertEquals(DashboardTab.Search, pendingTab.requested.value)
    }

    @Test
    fun onStartBook_failure_showsErrorToastAndClearsSaving() = runTest {
        coEvery { fireRepository.updateBook(any(), any()) } throws IllegalStateException("offline")
        givenSavedBooks(listOf(TestData.libraryBook))
        viewModel.onLoad()

        viewModel.onStartBook(TestData.libraryBook)

        assertFalse(state.saving)
        assertEquals(str(R.string.update_book_error), appUi.toastFlow.value)
    }

    @Test
    fun onOpenBookDetails_navigatesToSelectedBooksDetails() = runTest {
        collectNavigation()
        viewModel.onLoad()

        viewModel.onOpenBookDetails()

        assertEquals(
            listOf(NavigateTo(Details(TestData.otherReadingBook.googleBookId!!))),
            navigationEvents
        )
    }

    // endregion
}
