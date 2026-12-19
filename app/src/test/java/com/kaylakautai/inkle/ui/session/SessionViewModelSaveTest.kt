package com.kaylakautai.inkle.ui.session

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.repo.PageUpdate
import com.kaylakautai.inkle.repo.WriteResult
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.TestData.UID
import com.kaylakautai.inkle.testing.str
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.slot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Saving a sitting: what is written, what's rejected before anything is, and how a save can end. */
class SessionViewModelSaveTest : SessionViewModelTestBase() {

    // region What is saved

    @Test
    fun onSaveSession_valid_savesRefreshesClosesAndConfirms() = runTest {
        fillValidLog(pages = "12", note = "  Chapter 3  ")
        givenSessions(listOf(newSession, TestData.session))
        val saved = slot<MSession>()
        coEvery { fireRepository.logSession(capture(saved), any()) } coAnswers { savedAndSynced() }

        viewModel.onSaveSession()

        with(saved.captured) {
            assertEquals(UID, userId)
            assertEquals(TestData.readingBook.googleBookId, googleBookId)
            assertEquals(TestData.readingBook.title, title)
            assertEquals(12, pages)
            assertEquals("Chapter 3", note)
            assertEquals(todayDisplay, readOn)
            assertNotNull(readAt)
        }
        assertEquals(listOf(newSession, TestData.session), state.sessions)
        assertFalse(state.logging)
        assertEquals("", state.pagesInput)
        assertEquals(str(R.string.session_saved), appUi.toastFlow.value)
    }

    @Test
    fun onSaveSession_doesNotReReadSessions_theListenerDeliversThem() = runTest {
        fillValidLog()
        givenSessions(listOf(newSession, TestData.session))

        viewModel.onSaveSession()

        // Only the first load read them; the journal got the new one from the listener.
        coVerify(exactly = 1) { fireRepository.fetchSessions(UID) }
        assertEquals(listOf(newSession, TestData.session), state.sessions)
    }

    @Test
    fun onSaveSession_blankNote_isSavedWithoutNote() = runTest {
        fillValidLog(note = "   ")
        val saved = slot<MSession>()
        coEvery { fireRepository.logSession(capture(saved), any()) } coAnswers { savedAndSynced() }

        viewModel.onSaveSession()

        assertNull(saved.captured.note)
    }

    @Test
    fun onSaveSession_pastDay_usesThatDate() = runTest {
        fillValidLog()
        viewModel.onChangeDay()
        viewModel.onYearChanged(2024)
        viewModel.onMonthChanged(2)
        viewModel.onDayChanged("29")
        val saved = slot<MSession>()
        coEvery { fireRepository.logSession(capture(saved), any()) } coAnswers { savedAndSynced() }

        viewModel.onSaveSession()

        assertEquals("29/02/2024", saved.captured.readOn)
    }

    // endregion

    // region Progress: the sitting and the page reached are saved together

    @Test
    fun onSaveSession_pagesRead_savesTheSittingAndThePageReachedTogether() = runTest {
        fillValidLog(pages = "12")
        val (saved, page) = captureLog()

        viewModel.onSaveSession()

        // 20 pages were already logged for this book, so it's now on page 32.
        assertEquals(12, saved.captured.pages)
        assertEquals(32, saved.captured.endPage)
        assertEquals(PageUpdate(TestData.readingBook.id!!, 32), page.captured)
        // One batched write: the book isn't updated separately.
        coVerify(exactly = 0) { fireRepository.updateBook(any(), any()) }
    }

    @Test
    fun onSaveSession_pageReached_logsThePagesSinceLastTime() = runTest {
        fillValidLog()
        viewModel.onLogByChanged(SessionLogBy.REACHED)
        viewModel.onPagesChanged("35")
        val (saved, page) = captureLog()

        viewModel.onSaveSession()

        assertEquals(15, saved.captured.pages)
        assertEquals(35, saved.captured.endPage)
        assertEquals(35, page.captured.page)
        assertEquals(str(R.string.session_saved), appUi.toastFlow.value)
    }

    @Test
    fun onSaveSession_firstPageReached_countsAsReadingFromTheStart() = runTest {
        // Starting partway is set on the book when it's added; here they began at page 1.
        givenSessions(emptyList())
        viewModel.onLoad()
        viewModel.onStartLog()
        viewModel.onBookSelected(TestData.readingBook.googleBookId!!)
        viewModel.onLogByChanged(SessionLogBy.REACHED)
        viewModel.onPagesChanged("30")
        val (saved, page) = captureLog()

        viewModel.onSaveSession()

        assertEquals(30, saved.captured.pages)
        assertEquals(30, page.captured.page)
        assertFalse(state.logging)
    }

    @Test
    fun onSaveSession_startedPartway_countsOnlyThePagesSinceTheStartingPage() = runTest {
        givenSavedBooks(listOf(TestData.readingBook.copy(currentPage = 120)))
        givenSessions(emptyList())
        viewModel.onLoad()
        viewModel.onStartLog()
        viewModel.onLogByChanged(SessionLogBy.REACHED)
        viewModel.onPagesChanged("150")
        val (saved, _) = captureLog()

        viewModel.onSaveSession()

        assertEquals(30, saved.captured.pages)
        assertEquals(150, saved.captured.endPage)
    }

    @Test
    fun onSaveSession_percent_turnsItIntoPages() = runTest {
        givenSavedBooks(listOf(TestData.readingBook.copy(pageCount = 200)))
        viewModel.onLoad()
        viewModel.onStartLog()
        viewModel.onLogByChanged(SessionLogBy.PERCENT)
        viewModel.onPagesChanged("50")
        val (saved, page) = captureLog()

        viewModel.onSaveSession()

        // Half of 200 is page 100; 20 pages were already logged.
        assertEquals(80, saved.captured.pages)
        assertEquals(100, page.captured.page)
    }

    // endregion

    // region Rejected before anything is saved

    @Test
    fun onSaveSession_nothingFilledIn_flagsBookAndPages() = runTest {
        givenSavedBooks(emptyList())
        viewModel.onLoad()
        viewModel.onStartLog()

        viewModel.onSaveSession()

        assertTrue(state.bookError)
        assertEquals(PagesError.MISSING, state.pagesError)
        assertFalse(state.dateError)
        assertTrue(state.logging)
        assertNothingSaved()
    }

    @Test
    fun onSaveSession_zeroPages_flagsPages() = runTest {
        fillValidLog(pages = "0")

        viewModel.onSaveSession()

        assertEquals(PagesError.MISSING, state.pagesError)
        assertFalse(state.bookError)
        assertNothingSaved()
    }

    @Test
    fun onSaveSession_pageReachedIsWhereTheyAlreadyAre_flagsNotAfter() = runTest {
        fillValidLog()
        viewModel.onLogByChanged(SessionLogBy.REACHED)
        viewModel.onPagesChanged("20")

        viewModel.onSaveSession()

        assertEquals(PagesError.NOT_AFTER, state.pagesError)
        assertTrue(state.logging)
        assertNothingSaved()
    }

    @Test
    fun onSaveSession_pageReachedPastTheLimit_flagsTooMany() = runTest {
        fillValidLog()
        viewModel.onLogByChanged(SessionLogBy.REACHED)
        viewModel.onPagesChanged("100001")

        viewModel.onSaveSession()

        assertEquals(PagesError.TOO_MANY, state.pagesError)
        assertNothingSaved()
    }

    @Test
    fun onSaveSession_dayDoesNotExist_flagsDate() = runTest {
        fillValidLog()
        viewModel.onYearChanged(2023)
        viewModel.onMonthChanged(2)
        viewModel.onDayChanged("29")

        viewModel.onSaveSession()

        assertTrue(state.dateError)
        assertNothingSaved()
    }

    @Test
    fun onSaveSession_noDay_flagsDate() = runTest {
        fillValidLog()
        viewModel.onDayChanged("")

        viewModel.onSaveSession()

        assertTrue(state.dateError)
        assertNothingSaved()
    }

    @Test
    fun onSaveSession_signedOut_savesNothing() = runTest {
        fillValidLog()
        authRepository.current = null

        viewModel.onSaveSession()

        assertNothingSaved()
    }

    // endregion

    // region How a save ends

    @Test
    fun onSaveSession_offline_savesAndSaysItWillSync() = runTest {
        fillValidLog(pages = "12")
        coEvery { fireRepository.logSession(any(), any()) } coAnswers {
            savedAndSynced()
            WriteResult.SAVED_OFFLINE
        }
        givenSessions(listOf(newSession, TestData.session)) // read from the device cache

        viewModel.onSaveSession()

        assertEquals(str(R.string.saved_offline_toast), appUi.toastFlow.value)
        assertFalse(state.logging)
        assertEquals(listOf(newSession, TestData.session), state.sessions)
    }

    @Test
    fun onSaveSession_tappedAgainWhileSaving_logsOnce() = runTest {
        fillValidLog(pages = "12")
        val confirmed = CompletableDeferred<WriteResult>()
        coEvery { fireRepository.logSession(any(), any()) } coAnswers { confirmed.await() }

        viewModel.onSaveSession()
        viewModel.onSaveSession()
        confirmed.complete(WriteResult.SAVED)

        coVerify(exactly = 1) { fireRepository.logSession(any(), any()) }
        assertEquals(str(R.string.session_saved), appUi.toastFlow.value)
    }

    @Test
    fun onSaveSession_marksTheStateSavingUntilItsDone() = runTest {
        fillValidLog(pages = "12")
        val confirmed = CompletableDeferred<WriteResult>()
        coEvery { fireRepository.logSession(any(), any()) } coAnswers { confirmed.await() }
        assertFalse(state.saving)

        viewModel.onSaveSession()
        assertTrue(state.saving)

        confirmed.complete(WriteResult.SAVED)
        assertFalse(state.saving)
    }

    @Test
    fun onSaveSession_saveFails_isNoLongerSaving() = runTest {
        fillValidLog(pages = "12")
        coEvery { fireRepository.logSession(any(), any()) } throws IllegalStateException("rejected")

        viewModel.onSaveSession()

        assertFalse(state.saving)
    }

    @Test
    fun onSaveSession_saveFails_showsErrorAndKeepsForm() = runTest {
        fillValidLog(pages = "12")
        // The batch is all-or-nothing, so neither the session nor the page was saved.
        coEvery { fireRepository.logSession(any(), any()) } throws IllegalStateException("rejected")

        viewModel.onSaveSession()

        assertEquals(str(R.string.session_error), appUi.toastFlow.value)
        assertTrue(state.logging)
        assertEquals("12", state.pagesInput)
    }

    // endregion
}
