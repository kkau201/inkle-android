package com.kaylakautai.inkle.ui.details.update

import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.timestamp
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.model.AuthorEntry
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.model.digitsOnly
import com.kaylakautai.inkle.model.enter
import com.kaylakautai.inkle.model.grouped
import com.kaylakautai.inkle.model.isManualBookId
import com.kaylakautai.inkle.model.toPageOrNull
import com.kaylakautai.inkle.model.withPending
import com.kaylakautai.inkle.nav.UpdateBook
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.model.limitTo
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.repo.WriteResult
import com.kaylakautai.inkle.ui.components.shelfKey
import com.kaylakautai.inkle.ui.stamps.StampCelebrations
import com.kaylakautai.inkle.model.BookStatus
import com.google.firebase.Timestamp
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import kotlin.coroutines.cancellation.CancellationException

@HiltViewModel(assistedFactory = UpdateViewModel.Factory::class)
class UpdateViewModel @AssistedInject constructor(
    private val fireRepository: FireRepository,
    /** The book being edited: the route this screen was opened with. */
    @Assisted private val args: UpdateBook,
    private val celebrations: StampCelebrations,
    private val clock: Clock,
    services: ViewModelServices
) : BaseViewModel(services), DefaultLifecycleObserver {

    val uiState: StateFlow<UpdateUiState>
        field: MutableStateFlow<UpdateUiState> = MutableStateFlow(UpdateUiState())

    /** True from sending a save until it succeeds or fails, so a second tap is ignored. */
    private var saving = false

    fun loadBook() = viewModelScope.launch {
        try {
            updateLoadingState(LoadingState.Loading())
            val allSavedBooks = fireRepository.fetchSavedBooksByUser().getOrThrow()
            val savedBook = allSavedBooks.find { it.googleBookId == args.bookId }
            val parts = savedBook.finishedParts(clock)
            uiState.update { state ->
                state.copy(
                    bookId = savedBook?.id,
                    book = savedBook,
                    isSaved = savedBook != null,
                    noteInput = (savedBook?.notes ?: ""),
                    selectedStatus = savedBook?.bookStatus ?: BookStatus.LIBRARY,
                    selectedRating = savedBook?.rating?.toInt() ?: 0,
                    finishedYear = parts.year,
                    maxFinishedYear = maxFinishedYear(clock),
                    finishedMonth = parts.month,
                    finishedDay = parts.day,
                    finishedOnError = false,
                    currentPageInput = savedBook?.currentPage?.takeIf { it > 0 }?.toString().orEmpty(),
                    currentPageError = false,
                    isManual = savedBook?.googleBookId?.isManualBookId() == true,
                    titleInput = savedBook?.title.orEmpty().limitTo(TextLimits.TITLE),
                    titleError = null,
                    authors = savedBook?.authors.orEmpty().map { it.trim() }.filter { it.isNotEmpty() },
                    authorInput = "",
                    authorsError = null,
                    pagesInput = savedBook?.pageCount?.takeIf { it in 1..StoredBook.MAX_PAGE }?.toString().orEmpty(),
                    pagesError = null
                )
            }
            updateLoadingState(LoadingState.Success)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            updateLoadingState(LoadingState.Failed(e.message))
            showErrorDialog(e)
        }
    }

    fun onTitleChanged(input: String) {
        uiState.update { it.copy(titleInput = input.limitTo(TextLimits.TITLE), titleError = null) }
    }

    fun onAuthorInputChanged(input: String) {
        uiState.update {
            it.copy(authorInput = input.limitTo(TextLimits.AUTHOR_NAME), authorsError = null)
        }
    }

    /** Turns the typed name into a pill (Enter, or the add button). */
    fun onAddAuthor() {
        val state = uiState.value
        when (val entry = state.authors.enter(state.authorInput)) {
            AuthorEntry.Blank -> Unit
            AuthorEntry.Duplicate -> uiState.update { it.copy(authorInput = "", authorsError = null) }
            AuthorEntry.TooMany -> uiState.update {
                it.copy(authorsError = getString(R.string.add_book_authors_too_many, StoredBook.MAX_AUTHORS.toString()))
            }
            is AuthorEntry.Added -> uiState.update {
                it.copy(authors = entry.authors, authorInput = "", authorsError = null)
            }
        }
    }

    fun onRemoveAuthor(name: String) {
        uiState.update { it.copy(authors = it.authors - name, authorsError = null) }
    }

    fun onPagesChanged(input: String) {
        uiState.update { it.copy(pagesInput = input.digitsOnly(), pagesError = null) }
    }

    fun onNoteInputChanged(input: String) {
        uiState.update { state ->
            state.copy(noteInput = input.limitTo(TextLimits.BOOK_NOTES))
        }
    }

    fun onStatusChanged(status: BookStatus) {
        uiState.update { state ->
            val year = if (status == BookStatus.FINISHED && state.finishedYear == 0) {
                maxFinishedYear(clock)
            } else {
                state.finishedYear
            }
            state.copy(
                selectedStatus = status,
                finishedYear = year,
                finishedOnError = false,
                currentPageError = false
            )
        }
    }

    fun onCurrentPageChanged(input: String) {
        uiState.update { state ->
            state.copy(
                currentPageInput = input.filter(Char::isDigit).take(StoredBook.MAX_PAGE.toString().length),
                currentPageError = false
            )
        }
    }

    fun onFinishedYearChanged(year: Int) {
        if (year !in MIN_FINISHED_YEAR..maxFinishedYear(clock)) return
        uiState.update { it.copy(finishedYear = year, finishedOnError = false) }
    }

    fun onFinishedMonthChanged(month: Int?) {
        uiState.update { state ->
            state.copy(
                finishedMonth = month,
                finishedDay = if (month == null) "" else state.finishedDay,
                finishedOnError = false
            )
        }
    }

    fun onFinishedDayChanged(input: String) {
        uiState.update { state ->
            state.copy(
                finishedDay = input.filter(Char::isDigit).take(2),
                finishedOnError = false
            )
        }
    }

    fun onRatingChanged(rating: Int) {
        uiState.update { state ->
            state.copy(selectedRating = rating)
        }
    }

    fun onSaveClick() {
        if (saving) return
        uiState.value.book?.let { book ->
            var updates = emptyMap<String, Any?>()

            // Notes: no note is stored as missing, but shown as an empty field.
            if ((book.notes ?: "") != uiState.value.noteInput) {
                updates = updates.plus(StoredBook.NOTES to uiState.value.noteInput)
            }

            val selectedStatus: BookStatus = uiState.value.selectedStatus

            // A book added by hand can have its title, authors and pages fixed here too. Checked
            // first, and a problem is shown with any in the status below, not instead of them.
            val reachedPage = when (selectedStatus) {
                BookStatus.READING -> uiState.value.currentPageInput.toPageOrNull(StoredBook.MAX_PAGE)
                BookStatus.LIBRARY -> null
                BookStatus.FINISHED, BookStatus.DID_NOT_FINISH -> book.currentPage
            }
            val detailsUpdates = if (uiState.value.isManual) detailsUpdates(book, reachedPage) else emptyMap()
            if (detailsUpdates != null) updates = updates.plus(detailsUpdates)

            val finished = if (selectedStatus == BookStatus.FINISHED) {
                FinishedParts(
                    year = uiState.value.finishedYear,
                    month = uiState.value.finishedMonth,
                    day = uiState.value.finishedDay
                ).toFinishedOn()
            } else {
                null
            }
            if (selectedStatus == BookStatus.FINISHED && finished == null) {
                uiState.update { it.copy(finishedOnError = true) }
                return@let
            }
            // Blank means no page saved: progress then comes from the logged sessions.
            val currentPage = if (selectedStatus == BookStatus.READING) {
                val typed = uiState.value.currentPageInput
                val page = typed.toIntOrNull()?.takeIf { it in 1..StoredBook.MAX_PAGE }
                if (typed.isNotEmpty() && page == null) {
                    uiState.update { it.copy(currentPageError = true) }
                    return@let
                }
                page
            } else {
                null
            }
            if (detailsUpdates == null) return@let
            val finishedTimeStamp = finished?.toTimestamp()
            val startedTimeStamp: Timestamp? = when {
                selectedStatus == BookStatus.LIBRARY -> null
                book.startedReading != null -> book.startedReading
                else -> finishedTimeStamp ?: clock.timestamp()
            }

            if (startedTimeStamp != book.startedReading) {
                updates = updates.plus(StoredBook.STARTED_READING to startedTimeStamp)
            }
            if (!sameLocalDay(finishedTimeStamp, book.finishedReading)) {
                updates = updates.plus(StoredBook.FINISHED_READING to finishedTimeStamp)
            }
            if (finished?.display != book.finishedOn) {
                updates = updates.plus(StoredBook.FINISHED_ON to finished?.display)
            }
            val isDidNotFinish = selectedStatus == BookStatus.DID_NOT_FINISH
            if (isDidNotFinish != book.didNotFinish) {
                updates = updates.plus(StoredBook.DID_NOT_FINISH to true.takeIf { isDidNotFinish })
            }

            // If book is not finished then ensure the rating is removed (so its reset if prev. set)
            val storedRating = if (selectedStatus != BookStatus.FINISHED) null
            else uiState.value.selectedRating.takeIf { it in 1..5 }?.toDouble()
            if (storedRating != book.rating) {
                updates = updates.plus(StoredBook.RATING to storedRating)
            }

            if (selectedStatus == BookStatus.LIBRARY && book.currentPage != null) {
                updates = updates.plus(StoredBook.CURRENT_PAGE to null)
            } else if (selectedStatus == BookStatus.READING && currentPage != book.currentPage?.takeIf { it > 0 }) {
                updates = updates.plus(StoredBook.CURRENT_PAGE to currentPage)
            }

            if (updates.isNotEmpty()) {
                saving = true
                updateLoadingState(LoadingState.Loading(LoadingState.LoadingType.FULL_SCREEN))
                val changes = updates
                viewModelScope.launch {
                    val result = try {
                        fireRepository.updateBook(book.id.toString(), changes)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("Error", "onSaveClick: Error updating book", e)
                        onSaveFailed()
                        return@launch
                    }
                    if (selectedStatus == BookStatus.FINISHED && book.bookStatus != BookStatus.FINISHED) {
                        celebrations.bookFinished(book.shelfKey(), finishedTimeStamp)
                    }
                    onSaved(result)
                }
            } else {
                showToast(getString(R.string.update_no_changes_made))
            }
        }
    }

    /**
     * The changes to the title, authors and pages of the book being edited, or null (with the
     * problem shown under its field) if what was typed isn't valid. [reachedPage] is how far the
     * reader is, which the book can't have fewer pages than.
     */
    private fun detailsUpdates(book: MBook, reachedPage: Int?): Map<String, Any?>? {
        val state = uiState.value

        val title = state.titleInput.trim()
        val titleError = if (title.isEmpty()) getString(R.string.add_book_title_required) else null

        // A name typed but not yet entered still counts, so it isn't lost on save.
        val authors = state.authors.withPending(state.authorInput)
        val authorsError = if (authors.size > StoredBook.MAX_AUTHORS) {
            getString(R.string.add_book_authors_too_many, StoredBook.MAX_AUTHORS.toString())
        } else {
            null
        }

        val pageCount = state.pagesInput.toPageOrNull(StoredBook.MAX_PAGE)
        val pagesError = when {
            state.pagesInput.isNotEmpty() && pageCount == null ->
                getString(R.string.add_book_pages_error, StoredBook.MAX_PAGE.grouped())
            // Fewer pages than the reader has reached would make their progress impossible.
            pageCount != null && reachedPage != null && reachedPage > pageCount ->
                getString(R.string.update_pages_below_progress, reachedPage.toString())
            else -> null
        }

        uiState.update {
            it.copy(titleError = titleError, authorsError = authorsError, pagesError = pagesError)
        }
        if (titleError != null || authorsError != null || pagesError != null) return null

        // Only what changed. A blank value removes the optional field (see FireRepository.updateBook).
        var changes = emptyMap<String, Any?>()
        if (title != book.title.orEmpty()) changes = changes.plus(StoredBook.TITLE to title)
        if (authors != book.authors.orEmpty()) {
            changes = changes.plus(StoredBook.AUTHORS to authors.takeIf { it.isNotEmpty() })
        }
        if (pageCount != book.pageCount) changes = changes.plus(StoredBook.PAGE_COUNT to pageCount)
        return changes
    }

    /** Details (underneath) shows the change through the repository's listener. */
    private fun onSaved(result: WriteResult) {
        saving = false
        updateLoadingState(LoadingState.Idle)
        showWriteToast(result, savedRes = R.string.update_book_success)
        navigateBack()
    }

    private fun onSaveFailed() {
        saving = false
        updateLoadingState(LoadingState.Idle)
        showToast(getString(R.string.update_book_error))
    }

    fun onCancelClick() {
        navigateBack()
    }

    @AssistedFactory
    interface Factory {
        fun create(args: UpdateBook): UpdateViewModel
    }
}