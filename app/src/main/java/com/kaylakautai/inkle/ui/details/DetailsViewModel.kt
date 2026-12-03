package com.kaylakautai.inkle.ui.details

import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.timestamp
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.ErrorType
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.data.RemoteResult
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.isManualBookId
import com.kaylakautai.inkle.nav.AddBook
import com.kaylakautai.inkle.nav.Details
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.UpdateBook
import com.kaylakautai.inkle.network.ConnectivityObserver
import com.kaylakautai.inkle.repo.BookRepository
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.repo.WriteResult
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.ui.components.DialogChoice
import com.kaylakautai.inkle.ui.components.DialogFinishedDate
import com.kaylakautai.inkle.ui.components.DialogStartPage
import com.kaylakautai.inkle.ui.components.DialogState
import com.kaylakautai.inkle.ui.components.shelfKey
import com.kaylakautai.inkle.ui.stamps.StampCelebrations
import com.kaylakautai.inkle.ui.details.update.FinishedOn
import com.kaylakautai.inkle.ui.details.update.FinishedParts
import com.kaylakautai.inkle.ui.details.update.MIN_FINISHED_YEAR
import com.kaylakautai.inkle.ui.details.update.currentFinishedParts
import com.kaylakautai.inkle.ui.details.update.finishedDateLabel
import com.kaylakautai.inkle.ui.details.update.finishedParts
import com.kaylakautai.inkle.ui.details.update.maxFinishedYear
import com.kaylakautai.inkle.ui.details.update.toFinishedOn
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.ui.session.readingPlace
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock

@HiltViewModel(assistedFactory = DetailsViewModel.Factory::class)
class DetailsViewModel @AssistedInject constructor(
    private val bookRepository: BookRepository,
    private val fireRepository: FireRepository,
    private val authRepository: AuthRepository,
    private val connectivity: ConnectivityObserver,
    private val celebrations: StampCelebrations,
    private val clock: Clock,
    /** The book this screen is for: the route it was opened with. */
    @Assisted private val args: Details,
    services: ViewModelServices
) : BaseViewModel(services), DefaultLifecycleObserver {

    val uiState: StateFlow<DetailsUiState>
        field: MutableStateFlow<DetailsUiState> = MutableStateFlow(DetailsUiState())

    /** Added by hand (see [isManualBookId]): the saved copy is the only copy there is. */
    private val isManual = args.bookId.isManualBookId()

    private var isWatchingSavedBooks = false
    private var shelfYear: Int = 0
    private var shelfMonth: Int? = null
    private var shelfDay: String = ""
    private var shelfDayError: Boolean = false
    private var shelfPickingFinished: Boolean = false
    private var shelfStartPage: String = ""
    private var shelfStartPageError: Boolean = false
    private var shelfPickingReading: Boolean = false

    fun loadBook() {
        // A manual book is resolved by the shelf watcher below, which may finish before this
        // returns, so the loader is shown first.
        if (isManual && uiState.value.book == null) updateLoadingState(LoadingState.Loading())
        if (!isWatchingSavedBooks) {
            isWatchingSavedBooks = true
            viewModelScope.launch {
                fireRepository.fetchSavedBooksByUser()
                // Sessions are what make progress when no page is saved. The listener can still
                // be empty here; the Session tab was the only place that fetched them.
                fetchShelfSessions()
                combine(fireRepository.savedBooks, fireRepository.sessions) { allSavedBooks, sessions ->
                    val savedBook = allSavedBooks.find { it.googleBookId == args.bookId }
                    savedBook to (savedBook?.readingPlace(sessions) ?: 0)
                }.collect { (savedBook, place) ->
                    uiState.update { state ->
                        state.copy(
                            bookId = savedBook?.id,
                            savedBook = savedBook,
                            isSaved = savedBook != null,
                            readingPlace = place,
                            finishedDateLabel = savedBook?.finishedDateLabel(clock),
                            // A book added by hand has no Google Books copy: its saved copy is the book.
                            book = if (isManual) savedBook ?: state.book else state.book
                        )
                    }
                    if (isManual) showManualBookOrError()
                }
            }
            // Showing the saved copy (offline)? Load the full book as soon as we're back online,
            // as the callout promises.
            viewModelScope.launch {
                connectivity.isOnline
                    .drop(1) // the current state, not a change
                    .filter { online -> online }
                    .collect { if (uiState.value.showingShelfCopy) loadBook() }
            }
        }

        if (isManual) {
            // Nothing to fetch from Google Books: the shelf copy (above) is the whole book, so
            // the offline callout (showingShelfCopy) never applies to it.
            return
        }

        viewModelScope.launch {
            try {
                bookRepository.getBookInfo(args.bookId).collect { result ->
                    when (result) {
                        is RemoteResult.Loading -> updateLoadingState(LoadingState.Loading())
                        is RemoteResult.Success -> {
                            updateLoadingState(LoadingState.Success)
                            uiState.update { state ->
                                state.copy(book = result.data, showingShelfCopy = false)
                            }
                        }
                        is RemoteResult.Error -> showWhatWeHaveOrError(result.exception)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showWhatWeHaveOrError(e)
            }
        }
    }

    /** A manual book's shelf copy is the book. If it isn't there, there's nothing to show. */
    private fun showManualBookOrError() {
        if (uiState.value.book != null) {
            updateLoadingState(LoadingState.Success)
        } else {
            updateLoadingState(LoadingState.Failed(null))
            showErrorDialog(ErrorType.UnknownBookException)
        }
    }

    private suspend fun fetchShelfSessions() {
        val userId = authRepository.currentUserId ?: return
        try {
            fireRepository.fetchSessions(userId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d("DetailsViewModel", "No sessions to count progress from: $e")
        }
    }

    /**
     * Google Books couldn't be reached (usually offline). Rather than a dead end, keep showing
     * the book if it already loaded, or fall back to the copy on the user's shelf. Only a book
     * that's neither shows the error.
     */
    private suspend fun showWhatWeHaveOrError(error: Throwable?) {
        if (uiState.value.book != null) {
            updateLoadingState(LoadingState.Success)
            return
        }
        // Read from the device cache when offline, so this is quick.
        val shelfCopy = try {
            fireRepository.fetchSavedBooksByUser().getOrNull()?.find { it.googleBookId == args.bookId }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d("DetailsViewModel", "No shelf copy to fall back to: $e")
            null
        }
        if (shelfCopy != null) {
            uiState.update { it.copy(book = shelfCopy, showingShelfCopy = true) }
            updateLoadingState(LoadingState.Success)
        } else {
            updateLoadingState(LoadingState.Failed(error?.message))
            showErrorDialog(error)
        }
    }

    fun toggleSavedBook() = viewModelScope.launch {
        val savedCopies = fireRepository.fetchSavedBooksByUser().getOrNull()
            ?.filter { it.googleBookId == args.bookId && !it.id.isNullOrBlank() }
            .orEmpty()
        if (savedCopies.isNotEmpty()) {
            showDialog(
                DialogState(
                    title = getString(R.string.remove_book_title),
                    message = getString(R.string.remove_book_message),
                    primaryButtonText = getString(R.string.remove_book_primary_button),
                    secondaryButtonText = getString(R.string.remove_book_secondary_button),
                    onPrimaryClick = {
                        dismissDialog()
                        removeBooks(savedCopies.mapNotNull { it.id })
                    },
                    onSecondaryClick = { dismissDialog() }
                )
            )
        } else {
            showStatusDialog()
        }
    }

    fun onChooseStatus() {
        if (uiState.value.isSaved) showStatusDialog()
    }

    private fun showStatusDialog() {
        val saved = uiState.value.savedBook
        val alreadyFinished = saved?.bookStatus == BookStatus.FINISHED
        val parts = saved?.takeIf { it.bookStatus == BookStatus.FINISHED }?.finishedParts(clock)
            ?: currentFinishedParts(clock)
        shelfYear = parts.year
        shelfMonth = if (alreadyFinished) parts.month else null
        shelfDay = if (alreadyFinished) parts.day else ""
        shelfDayError = false
        shelfPickingFinished = alreadyFinished
        shelfStartPage = ""
        shelfStartPageError = false
        shelfPickingReading = false
        publishStatusDialog()
    }

    private fun publishStatusDialog() {
        val saved = uiState.value.savedBook
        val selected = when {
            shelfPickingFinished -> BookStatus.FINISHED
            shelfPickingReading -> BookStatus.READING
            else -> saved?.bookStatus
        }
        val confirming = shelfPickingFinished || shelfPickingReading
        showDialog(
            DialogState(
                title = getString(
                    if (saved == null) R.string.details_add_shelf else R.string.details_update_status
                ),
                choices = listOf(
                    statusChoice(BookStatus.LIBRARY, R.string.home_filter_want_to_read, selected),
                    statusChoice(BookStatus.READING, R.string.home_filter_reading, selected),
                    statusChoice(BookStatus.FINISHED, R.string.home_filter_finished, selected)
                ),
                finishedDate = if (shelfPickingFinished) shelfFinishedDate() else null,
                startPage = if (shelfPickingReading) shelfStartPageField() else null,
                primaryButtonText = if (confirming) getString(R.string.update_save) else null,
                onPrimaryClick = {
                    if (shelfPickingReading) confirmReading() else confirmFinished()
                },
                secondaryButtonText = getString(R.string.update_cancel),
                onSecondaryClick = { dismissDialog() },
                onDismissRequest = { dismissDialog() }
            )
        )
    }

    private fun shelfFinishedDate(): DialogFinishedDate {
        return DialogFinishedDate(
            year = shelfYear,
            maxYear = maxFinishedYear(clock),
            month = shelfMonth,
            day = shelfDay,
            dayError = shelfDayError,
            onYearChanged = ::onShelfYearChanged,
            onMonthChanged = ::onShelfMonthChanged,
            onDayChanged = ::onShelfDayChanged
        )
    }

    private fun shelfStartPageField(): DialogStartPage {
        return DialogStartPage(
            value = shelfStartPage,
            error = if (shelfStartPageError) getString(R.string.details_start_page_error) else null,
            onValueChange = ::onShelfStartPageChanged
        )
    }

    private fun statusChoice(status: BookStatus, label: Int, current: BookStatus?): DialogChoice {
        return DialogChoice(
            text = getString(label),
            selected = status == current,
            onClick = {
                when (status) {
                    BookStatus.FINISHED -> selectFinished()
                    BookStatus.READING -> selectReading()
                    else -> applyStatus(status)
                }
            }
        )
    }

    private fun selectReading() {
        shelfPickingReading = true
        shelfPickingFinished = false
        shelfStartPageError = false
        publishStatusDialog()
    }

    private fun selectFinished() {
        if (shelfYear == 0) shelfYear = maxFinishedYear(clock)
        shelfPickingFinished = true
        shelfPickingReading = false
        shelfDayError = false
        publishStatusDialog()
    }

    private fun onShelfStartPageChanged(input: String) {
        shelfStartPage = input.filter(Char::isDigit).take(6)
        shelfStartPageError = false
        publishStatusDialog()
    }

    private fun confirmReading() {
        val page = startPageOrNull()
        if (shelfStartPage.isNotEmpty() && page == null) {
            shelfStartPageError = true
            publishStatusDialog()
            return
        }
        dismissDialog()
        val saved = uiState.value.savedBook
        if (saved == null) {
            saveBook(BookStatus.READING, startPage = page)
        } else {
            updateStatus(saved, BookStatus.READING, startPage = page)
        }
    }

    /** A blank field is "at the beginning". A typed page must be inside the stored range. */
    private fun startPageOrNull(): Int? {
        if (shelfStartPage.isEmpty()) return null
        return shelfStartPage.toIntOrNull()?.takeIf { it in 1..StoredBook.MAX_PAGE }
    }

    private fun onShelfYearChanged(year: Int) {
        shelfYear = year.coerceIn(MIN_FINISHED_YEAR, maxFinishedYear(clock))
        shelfDayError = false
        publishStatusDialog()
    }

    private fun onShelfMonthChanged(month: Int?) {
        shelfMonth = month
        if (month == null) shelfDay = ""
        shelfDayError = false
        publishStatusDialog()
    }

    private fun onShelfDayChanged(input: String) {
        shelfDay = input.filter(Char::isDigit).take(2)
        shelfDayError = false
        publishStatusDialog()
    }

    private fun confirmFinished() {
        val finished = FinishedParts(
            year = shelfYear,
            month = shelfMonth,
            day = shelfDay
        ).toFinishedOn()
        if (finished == null) {
            shelfDayError = true
            publishStatusDialog()
            return
        }
        dismissDialog()
        val saved = uiState.value.savedBook
        if (saved == null) {
            saveBook(BookStatus.FINISHED, finished)
        } else {
            updateStatus(saved, BookStatus.FINISHED, finished)
        }
    }

    private fun applyStatus(status: BookStatus) {
        dismissDialog()
        val saved = uiState.value.savedBook
        if (saved == null) {
            saveBook(status)
        } else if (saved.bookStatus != status) {
            updateStatus(saved, status)
        }
    }

    private fun saveBook(
        status: BookStatus,
        finishedOn: FinishedOn? = null,
        startPage: Int? = null
    ) {
        val book = uiState.value.book ?: return
        val userId = authRepository.currentUserId ?: return
        if (fireRepository.savedBooks.value.any { it.googleBookId == args.bookId }) return

        val (started, finished) = readingTimes(
            status = status,
            savedStarted = null,
            savedFinished = null,
            finishedOn = finishedOn,
            now = clock.timestamp()
        )
        val storedBook = book.copy(
            userId = userId,
            googleBookId = book.googleBookId ?: args.bookId,
            startedReading = started,
            finishedReading = finished,
            finishedOn = finishedOn?.display,
            currentPage = startPage,
            rating = null,
            notes = null
        )
        viewModelScope.launch {
            val result = try {
                fireRepository.addBook(storedBook)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Error", "saveBook: Error saving book", e)
                showToast(getString(R.string.book_save_error))
                return@launch
            }
            showWriteToast(result, savedRes = R.string.book_saved_toast)
            if (status == BookStatus.FINISHED) {
                celebrations.bookFinished(storedBook.shelfKey(), finished)
            }
        }
    }

    private fun updateStatus(
        saved: MBook,
        status: BookStatus,
        finishedOn: FinishedOn? = null,
        startPage: Int? = null
    ) {
        val bookId = saved.id ?: return
        val (started, finished) = readingTimes(
            status = status,
            savedStarted = saved.startedReading,
            savedFinished = saved.finishedReading,
            finishedOn = finishedOn,
            now = clock.timestamp()
        )
        val updates = statusUpdates(status, started, finished, finishedOn, startPage)
        viewModelScope.launch {
            val result = try {
                fireRepository.updateBook(bookId, updates)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Error", "updateStatus: Error updating book", e)
                showToast(getString(R.string.update_book_error))
                return@launch
            }
            showWriteToast(result, savedRes = R.string.update_book_success)
            if (status == BookStatus.FINISHED && saved.bookStatus != BookStatus.FINISHED) {
                celebrations.bookFinished(saved.shelfKey(), finished)
            }
        }
    }

    private fun removeBooks(bookIds: List<String>) {
        val ids = bookIds.distinct()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                val result = fireRepository.deleteBooks(ids)
                showToast(
                    getString(
                        if (result == WriteResult.SAVED_OFFLINE) {
                            R.string.removed_offline_toast
                        } else {
                            R.string.book_removed_toast
                        }
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Error", "removeBooks: Error deleting books", e)
                showToast(getString(R.string.book_remove_error))
            }
        }
    }

    fun navToUpdateScreen() {
        navigate(NavigateTo(UpdateBook(args.bookId)))
    }

    /** Whether this book's title, authors and pages can be fixed: only a saved manual book's can. */
    val canEditDetails: Boolean get() = isManual && uiState.value.isSaved

    /** Opens the add-a-book form on this saved manual book, to fix its title, authors or pages. */
    fun onEditDetailsClick() {
        if (canEditDetails) navigate(NavigateTo(AddBook(editBookId = args.bookId)))
    }

    @AssistedFactory
    interface Factory {
        fun create(args: Details): DetailsViewModel
    }
}