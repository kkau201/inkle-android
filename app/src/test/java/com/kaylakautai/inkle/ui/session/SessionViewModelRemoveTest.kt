package com.kaylakautai.inkle.ui.session

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.repo.PageUpdate
import com.kaylakautai.inkle.repo.WriteResult
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.str
import io.mockk.coEvery
import io.mockk.coVerify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Removing a session from the journal, and what that does to where the book is up to. */
class SessionViewModelRemoveTest : SessionViewModelTestBase() {

    // region Confirming and cancelling

    @Test
    fun onRemoveSession_confirm_deletesRefreshesAndConfirms() = runTest {
        viewModel.onLoad()
        givenSessions(emptyList())

        viewModel.onRemoveSession(TestData.session)
        assertEquals(str(R.string.session_remove_title), dialog().title)
        dialog().onPrimaryClick!!()

        // An older-style session (no end page): the book's place isn't touched.
        coVerify { fireRepository.deleteSession(TestData.session.id!!, null) }
        assertTrue(state.sessions.isEmpty())
        assertNull(appUi.dialogFlow.value)
        assertEquals(str(R.string.session_removed), appUi.toastFlow.value)
    }

    @Test
    fun onRemoveSession_offline_removesAndSaysItWillSync() = runTest {
        viewModel.onLoad()
        coEvery { fireRepository.deleteSession(any(), any()) } coAnswers {
            savedAndSynced()
            WriteResult.SAVED_OFFLINE
        }
        givenSessions(emptyList())

        viewModel.onRemoveSession(TestData.session)
        dialog().onPrimaryClick!!()

        assertTrue(state.sessions.isEmpty())
        assertEquals(str(R.string.removed_offline_toast), appUi.toastFlow.value)
    }

    @Test
    fun onRemoveSession_cancel_deletesNothing() = runTest {
        viewModel.onRemoveSession(TestData.session)

        dialog().onSecondaryClick!!()

        coVerify(exactly = 0) { fireRepository.deleteSession(any(), any()) }
        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun onRemoveSession_unsavedSession_showsNoDialog() {
        viewModel.onRemoveSession(TestData.session.copy(id = null))

        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun onRemoveSession_deleteFails_showsErrorAndKeepsSessions() = runTest {
        viewModel.onLoad()
        coEvery { fireRepository.deleteSession(any(), any()) } throws IllegalStateException("rejected")

        viewModel.onRemoveSession(TestData.session)
        dialog().onPrimaryClick!!()

        assertEquals(listOf(TestData.session), state.sessions)
        assertEquals(str(R.string.session_error), appUi.toastFlow.value)
    }

    // endregion

    // region Where the book goes back to

    /** Two sittings: pages 1-20, then 21-32, with the book saved as on page 32. */
    private val firstSitting = TestData.session.copy(endPage = 20)
    private val latestSitting = newSession.copy(
        id = "session-2",
        googleBookId = TestData.readingBook.googleBookId,
        pages = 12,
        endPage = 32
    )

    private fun removeFromBookOnPage32(session: MSession) {
        givenSavedBooks(listOf(TestData.readingBook.copy(currentPage = 32)))
        givenSessions(listOf(latestSitting, firstSitting))
        viewModel.onLoad()
        viewModel.onRemoveSession(session)
        dialog().onPrimaryClick!!()
    }

    @Test
    fun onRemoveSession_latest_movesTheBookBackToWhereItBegan() = runTest {
        removeFromBookOnPage32(latestSitting)

        coVerify {
            fireRepository.deleteSession(latestSitting.id!!, PageUpdate(TestData.readingBook.id!!, 20))
        }
    }

    @Test
    fun onRemoveSession_older_leavesTheBookWhereItIs() = runTest {
        removeFromBookOnPage32(firstSitting)

        // They're still on page 32: only the journal entry goes.
        coVerify { fireRepository.deleteSession(firstSitting.id!!, null) }
    }

    // endregion
}
