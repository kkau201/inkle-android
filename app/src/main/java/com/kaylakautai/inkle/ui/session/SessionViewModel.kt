package com.kaylakautai.inkle.ui.session

import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.ErrorType
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.model.limitTo
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.repo.PageUpdate
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.ui.components.DialogState
import com.kaylakautai.inkle.ui.components.shelfKey
import com.kaylakautai.inkle.ui.dashboard.DashboardTab
import com.kaylakautai.inkle.ui.dashboard.PendingDashboardTab
import com.kaylakautai.inkle.ui.details.statusUpdates
import com.kaylakautai.inkle.ui.stamps.StampCelebrations
import com.kaylakautai.inkle.common.timestamp
import com.kaylakautai.inkle.ui.details.update.FinishedOn
import com.kaylakautai.inkle.ui.details.update.FinishedParts
import com.kaylakautai.inkle.ui.details.update.MIN_FINISHED_YEAR
import com.kaylakautai.inkle.ui.details.update.finishedOn
import com.kaylakautai.inkle.ui.details.update.maxFinishedYear
import com.kaylakautai.inkle.ui.details.update.toFinishedOn
import com.kaylakautai.inkle.ui.details.update.todaySessionParts
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

@HiltViewModel
class SessionViewModel @Inject constructor(
    private val fireRepository: FireRepository,
    private val authRepository: AuthRepository,
    private val celebrations: StampCelebrations,
    private val clock: Clock,
    private val pendingSessionLog: PendingSessionLog,
    private val pendingTab: PendingDashboardTab,
    services: ViewModelServices
) : BaseViewModel(services), DefaultLifecycleObserver {

    val uiState: StateFlow<SessionUiState>
        field = MutableStateFlow(SessionUiState().withToday(clock))

    init {
        watchForChanges()
    }

    fun onLoad() {
        uiState.update { it.copy(loadFailed = false) }
        viewModelScope.launch {
            try {
                val userId = authRepository.currentUserId
                    ?: throw ErrorType.UnknownUserException
                val books = fireRepository.fetchSavedBooksByUser(userId).getOrThrow()
                val sessions = fireRepository.fetchSessions(userId)
                uiState.update { state ->
                    // The sessions first: the books are ordered by when each was last read.
                    state.copy(sessions = sessions).withShelf(books)
                        .copy(booksLoaded = true, loadFailed = false)
                }
                applyPendingSessionLog()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Error", "onLoad: Error loading sessions", e)
                uiState.update { it.copy(loadFailed = true) }
            }
        }
    }

    fun onRetryClick() = onLoad()

    fun onFindBooksClick() = pendingTab.request(DashboardTab.Search)

    /** Marks a Want to read book as Reading so it appears in the carousel right away. */
    fun onStartBook(book: MBook) {
        val bookId = book.id ?: return
        if (uiState.value.saving) return
        val updates = statusUpdates(
            status = BookStatus.READING,
            started = clock.timestamp(),
            finished = null,
            finishedOn = null,
            startPage = null
        )
        uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            val result = try {
                fireRepository.updateBook(bookId, updates)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Error", "onStartBook: Error starting book", e)
                uiState.update { it.copy(saving = false) }
                showToast(getString(R.string.update_book_error))
                return@launch
            }
            uiState.update { it.copy(saving = false, selectedBookId = book.shelfId()) }
            showWriteToast(result, savedRes = R.string.session_started_book)
        }
    }

    /** Once loaded, keeps the journal and the books to pick from current as they change. */
    private fun watchForChanges() {
        viewModelScope.launch {
            fireRepository.savedBooks.collect { books ->
                uiState.update { if (it.booksLoaded) it.withShelf(books) else it }
            }
        }
        viewModelScope.launch {
            fireRepository.sessions.collect { sessions ->
                // Reading a book moves it to the front, so the order follows the sessions.
                uiState.update {
                    if (it.booksLoaded) it.copy(sessions = sessions, books = it.books.byLastRead(sessions)) else it
                }
            }
        }
        viewModelScope.launch {
            pendingSessionLog.requestedBookId.filterNotNull().collect {
                applyPendingSessionLog()
            }
        }
    }

    private fun applyPendingSessionLog() {
        val bookId = pendingSessionLog.requestedBookId.value ?: return
        if (!uiState.value.booksLoaded) return
        pendingSessionLog.clear()
        if (uiState.value.books.none { it.shelfId() == bookId }) return
        onStartLog(bookId)
    }

    fun onStartLog(bookId: String? = null) {
        uiState.update { state ->
            val targetId = bookId ?: state.selectedBookId
            state.withToday(clock).copy(
                logging = true,
                changingDate = false,
                pagesInput = "",
                noteInput = "",
                bookError = false,
                pagesError = null,
                dateError = false,
                selectedBookId = targetId?.takeIf { id ->
                    state.books.any { it.shelfId() == id }
                } ?: state.books.firstOrNull()?.shelfId()
            ).withUsableLogBy()
        }
    }

    fun onCancelLog() {
        uiState.update {
            it.withToday(clock).copy(
                logging = false,
                changingDate = false,
                pagesInput = "",
                noteInput = "",
                bookError = false,
                pagesError = null,
                dateError = false
            )
        }
    }

    fun onChangeDay() {
        uiState.update { it.copy(changingDate = true, dateError = false) }
    }

    fun onUseToday() {
        uiState.update { it.withToday(clock).copy(changingDate = false, dateError = false) }
    }

    fun onBookSelected(bookId: String) {
        uiState.update {
            it.copy(selectedBookId = bookId, bookError = false, pagesError = null).withUsableLogBy()
        }
    }

    fun onLogByChanged(logBy: SessionLogBy) {
        uiState.update {
            it.copy(logBy = logBy, pagesInput = "", pagesError = null).withUsableLogBy()
        }
    }

    fun onPagesChanged(input: String) {
        uiState.update {
            it.copy(
                pagesInput = input.filter(Char::isDigit).take(it.logBy.maxDigits()),
                pagesError = null
            )
        }
    }

    fun onNoteChanged(input: String) {
        uiState.update { it.copy(noteInput = input.limitTo(TextLimits.SESSION_NOTE)) }
    }

    fun onYearChanged(year: Int) {
        uiState.update {
            it.copy(year = year.coerceIn(MIN_FINISHED_YEAR, maxFinishedYear(clock)), dateError = false)
        }
    }

    fun onMonthChanged(month: Int?) {
        uiState.update { state ->
            state.copy(
                month = month,
                day = if (month == null) "" else state.day,
                dateError = false
            )
        }
    }

    fun onDayChanged(input: String) {
        uiState.update {
            it.copy(day = input.filter(Char::isDigit).take(2), dateError = false)
        }
    }

    fun onSaveSession() {
        if (uiState.value.saving) return
        val state = uiState.value
        val book = state.books.find { it.shelfId() == state.selectedBookId }
        val place = book?.readingPlace(state.sessions) ?: 0
        val entry = readingEntry(state.logBy, state.pagesInput, place, book?.pageCount)
        val readOn = FinishedParts(state.year, state.month, state.day).toFinishedOn()
            ?.takeIf { it.day != null }
        if (book == null || entry !is ReadingEntry.Valid || readOn == null) {
            uiState.update {
                it.copy(
                    bookError = book == null,
                    pagesError = (entry as? ReadingEntry.Invalid)?.error,
                    dateError = readOn == null
                )
            }
            return
        }
        val userId = authRepository.currentUserId ?: return
        val session = MSession(
            userId = userId,
            googleBookId = book.shelfId(),
            title = book.title,
            pages = entry.pages,
            endPage = entry.pageReached,
            note = state.noteInput.trim().takeIf { it.isNotEmpty() },
            readOn = readOn.display,
            readAt = readOn.toSessionTimestamp(clock)
        )
        // Saved with the session, so the book's progress can't fall out of step with it.
        val page = book.id?.let { PageUpdate(bookId = it, page = entry.pageReached) }
        uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val result = fireRepository.logSession(session, page)
                // The new session reaches the journal through the repository's listener, even
                // offline (Firestore applies the write to its cache straight away).
                uiState.update {
                    it.withToday(clock).copy(
                        logging = false,
                        changingDate = false,
                        pagesInput = "",
                        noteInput = "",
                        bookError = false,
                        pagesError = null,
                        dateError = false
                    )
                }
                showWriteToast(result, savedRes = R.string.session_saved)
                if (book.reachedTheEnd(entry.pageReached)) offerToFinish(book, finishedOn = readOn)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Error", "onSaveSession: Error saving session", e)
                showToast(getString(R.string.session_error))
            } finally {
                uiState.update { it.copy(saving = false) }
            }
        }
    }

    /**
     * Every page has now been logged, so the book is probably done. Asks rather than marking it
     * straight away, as Google Books page counts don't always match the reader's edition.
     */
    private fun offerToFinish(book: MBook, finishedOn: FinishedOn) {
        confirmFinish(
            book = book,
            finishedOn = finishedOn,
            title = getString(R.string.session_finish_title),
            message = getString(R.string.session_finish_message, book.title.orEmpty()),
            cancelText = getString(R.string.session_finish_not_yet)
        )
    }

    /** The selected book is done, whatever has been logged. Finished today. */
    fun onMarkFinishedClick() {
        val state = uiState.value
        val book = state.books.find { it.shelfId() == state.selectedBookId } ?: return
        val today = todaySessionParts(clock).toFinishedOn() ?: return
        confirmFinish(
            book = book,
            finishedOn = today,
            title = getString(R.string.session_mark_finished_title, book.title.orEmpty()),
            message = getString(R.string.session_mark_finished_message),
            cancelText = getString(R.string.update_cancel)
        )
    }

    /** Opens the finish form, starting from the book's current rating and note. */
    private fun confirmFinish(
        book: MBook,
        finishedOn: FinishedOn,
        title: String,
        message: String,
        cancelText: String
    ) {
        if (book.id == null) return
        uiState.update {
            it.copy(
                finishing = PendingFinish(
                    form = FinishForm(
                        title = title,
                        message = message,
                        cancelText = cancelText,
                        rating = initialFinishRating(book.rating),
                        noteInput = book.notes.orEmpty()
                    ),
                    book = book,
                    year = finishedOn.year,
                    month = finishedOn.month,
                    day = finishedOn.day
                )
            )
        }
    }

    /** Tapping the chosen star again clears the rating, as it's optional. */
    fun onFinishRatingChanged(rating: Int) {
        uiState.update { state ->
            val pending = state.finishing ?: return@update state
            val form = pending.form
            state.copy(
                finishing = pending.copy(form = form.copy(rating = ratingAfterTap(form.rating, rating)))
            )
        }
    }

    fun onFinishNoteChanged(input: String) {
        uiState.update { state ->
            val pending = state.finishing ?: return@update state
            state.copy(
                finishing = pending.copy(
                    form = pending.form.copy(noteInput = input.limitTo(TextLimits.BOOK_NOTES))
                )
            )
        }
    }

    fun onCancelFinish() {
        uiState.update { it.copy(finishing = null) }
    }

    fun onConfirmFinish() {
        val pending = uiState.value.finishing ?: return
        onCancelFinish()
        markFinished(pending.book, finishedOn(pending.year, pending.month, pending.day), pending.form)
    }

    /** The shelf listener then moves the book off this screen and onto the Finished shelf. */
    private fun markFinished(book: MBook, finishedOn: FinishedOn, form: FinishForm) {
        val bookId = book.id ?: return
        val updates = finishUpdates(finishedOn, form.rating, form.noteInput, book.notes)
        viewModelScope.launch {
            val result = try {
                fireRepository.updateBook(bookId, updates)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Error", "markFinished: Error updating book", e)
                showToast(getString(R.string.update_book_error))
                return@launch
            }
            showWriteToast(result, savedRes = R.string.session_marked_finished)
            celebrations.bookFinished(book.shelfKey(), finishedOn.toTimestamp())
        }
    }

    fun onRemoveSession(session: MSession) {
        // Not saved yet (no id), so there's nothing to remove.
        if (session.id == null) return
        showDialog(
            DialogState(
                title = getString(R.string.session_remove_title),
                message = getString(R.string.session_remove_message),
                primaryButtonText = getString(R.string.session_remove),
                secondaryButtonText = getString(R.string.update_cancel),
                onPrimaryClick = {
                    dismissDialog()
                    deleteSession(session)
                },
                onSecondaryClick = { dismissDialog() },
                onDismissRequest = { dismissDialog() }
            )
        )
    }

    private fun deleteSession(session: MSession) {
        val sessionId = session.id ?: return
        val book = uiState.value.books.find { it.shelfId() == session.googleBookId }
        // Removed together, so the book's page and its journal stay in step.
        val page = book?.pageAfterRemoving(session)
        viewModelScope.launch {
            try {
                val result = fireRepository.deleteSession(sessionId, page)
                showWriteToast(
                    result,
                    savedRes = R.string.session_removed,
                    offlineRes = R.string.removed_offline_toast
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Error", "deleteSession: Error removing session", e)
                showToast(getString(R.string.session_error))
            }
        }
    }
}

/** Percentages need the book's length: without it, fall back to pages read. */
private fun SessionUiState.withUsableLogBy(): SessionUiState {
    if (logBy != SessionLogBy.PERCENT) return this
    val book = books.find { it.shelfId() == selectedBookId }
    return if (book?.pageCount?.takeIf { it > 0 } != null) this else copy(logBy = SessionLogBy.PAGES)
}

/**
 * Offers the books being read from [shelf], the one read most recently first (see [byLastRead]),
 * keeping the selection if it's still one of them.
 */
private fun SessionUiState.withShelf(shelf: List<MBook>): SessionUiState {
    val books = shelf
        .filter { it.bookStatus == BookStatus.READING }
        .byLastRead(sessions)
    val wantToRead = shelf.filter { it.bookStatus == BookStatus.LIBRARY }
    val selected = selectedBookId?.takeIf { id -> books.any { it.shelfId() == id } }
        ?: books.firstOrNull()?.shelfId()
    return copy(books = books, wantToReadBooks = wantToRead, selectedBookId = selected)
}

private fun SessionUiState.withToday(clock: Clock): SessionUiState {
    val today = todaySessionParts(clock)
    return copy(
        year = today.year,
        month = today.month,
        day = today.day,
        todayYear = today.year,
        todayMonth = today.month,
        todayDay = today.day
    )
}
