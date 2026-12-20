package com.kaylakautai.inkle.ui.session

import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.repo.PageUpdate
import com.kaylakautai.inkle.repo.WriteResult
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.TestData.UID
import com.kaylakautai.inkle.ui.dashboard.PendingDashboardTab
import com.kaylakautai.inkle.ui.stamps.StampCelebrations
import io.mockk.CapturingSlot
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Before
import java.util.Calendar
import java.util.Locale

/**
 * What every [SessionViewModel] test starts from: a signed-in reader with three books (two being
 * read, one finished) and one logged session, behind a fake repository whose listeners are
 * [liveBooks] and [liveSessions]. The tests are split by what they're about
 * ([SessionViewModelLoadTest], [SessionViewModelLogFormTest], [SessionViewModelSaveTest],
 * [SessionViewModelFinishTest] and [SessionViewModelRemoveTest]) and share only this.
 */
abstract class SessionViewModelTestBase : BaseViewModelTest() {

    protected val authRepository = FakeAuthRepository().apply { current = TestData.authUser }
    protected val liveBooks = MutableStateFlow<List<MBook>>(emptyList())
    protected val liveSessions = MutableStateFlow<List<MSession>>(emptyList())
    protected val fireRepository = mockk<FireRepository>().also { repo ->
        every { repo.savedBooks } returns liveBooks
        every { repo.sessions } returns liveSessions
    }
    protected val clock = FakeClock()
    protected val celebrations = StampCelebrations(clock)
    protected val pendingSessionLog = PendingSessionLog()
    protected val pendingTab = PendingDashboardTab()
    protected lateinit var viewModel: SessionViewModel

    protected val state get() = viewModel.uiState.value

    private val today = Calendar.getInstance()
    protected val todayYear = today.get(Calendar.YEAR)
    protected val todayMonth = today.get(Calendar.MONTH) + 1
    protected val todayDay = today.get(Calendar.DAY_OF_MONTH)
    protected val todayDisplay = "%02d/%02d/%d".format(Locale.UK, todayDay, todayMonth, todayYear)

    /** A second session, for another sitting of [TestData.readingBook]. */
    protected val newSession = MSession(id = "session-2", userId = UID, pages = 12)

    @Before
    fun setUp() {
        givenSavedBooks(TestData.books + TestData.otherReadingBook)
        givenSessions(listOf(TestData.session))
        coEvery { fireRepository.logSession(any(), any()) } coAnswers { savedAndSynced() }
        coEvery { fireRepository.deleteSession(any(), any()) } coAnswers { savedAndSynced() }
        coEvery { fireRepository.updateBook(any(), any()) } returns WriteResult.SAVED

        viewModel = SessionViewModel(
            fireRepository,
            authRepository,
            celebrations,
            clock,
            pendingSessionLog,
            pendingTab,
            services()
        )
    }

    protected fun givenSavedBooks(books: List<MBook>?, error: Exception? = null) {
        coEvery { fireRepository.fetchSavedBooksByUser(UID) } returns
            if (error != null) Result.failure(error) else Result.success(books.orEmpty())
    }

    /** The sessions Firestore holds: what the first load reads, and what the listener sends after a write. */
    private var storedSessions = emptyList<MSession>()

    protected fun givenSessions(sessions: List<MSession>) {
        storedSessions = sessions
        // Like the real fetch, a read also publishes what it found.
        coEvery { fireRepository.fetchSessions(UID) } coAnswers {
            liveSessions.value = sessions
            sessions
        }
    }

    /** A saved write reaches the screen through the repository's listener, not a re-read. */
    protected fun savedAndSynced(): WriteResult {
        liveSessions.value = storedSessions
        return WriteResult.SAVED
    }

    /** Loads, opens the log form and fills in a valid entry for [TestData.readingBook]. */
    protected fun fillValidLog(pages: String = "12", note: String = "") {
        viewModel.onLoad()
        viewModel.onStartLog()
        viewModel.onBookSelected(TestData.readingBook.googleBookId!!)
        viewModel.onPagesChanged(pages)
        viewModel.onNoteChanged(note)
    }

    protected fun assertNothingSaved() = coVerify(exactly = 0) { fireRepository.logSession(any(), any()) }

    /** Captures what the next save logs (the session, and the book's new page), and reports it saved. */
    protected fun captureLog(): Pair<CapturingSlot<MSession>, CapturingSlot<PageUpdate>> {
        val session = slot<MSession>()
        val page = slot<PageUpdate>()
        coEvery { fireRepository.logSession(capture(session), capture(page)) } coAnswers { savedAndSynced() }
        return session to page
    }
}
