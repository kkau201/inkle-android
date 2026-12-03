package com.kaylakautai.inkle.ui.addbook

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.timestamp
import com.kaylakautai.inkle.data.RemoteResult
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.model.limitTo
import com.kaylakautai.inkle.model.newManualBookId
import com.kaylakautai.inkle.nav.AddBook
import com.kaylakautai.inkle.nav.Details
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.repo.BookRepository
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.ui.components.DialogState
import com.kaylakautai.inkle.ui.components.shelfKey
import com.kaylakautai.inkle.ui.details.readingTimes
import com.kaylakautai.inkle.ui.details.update.FinishedOn
import com.kaylakautai.inkle.ui.details.update.FinishedParts
import com.kaylakautai.inkle.ui.details.update.MIN_FINISHED_YEAR
import com.kaylakautai.inkle.ui.details.update.maxFinishedYear
import com.kaylakautai.inkle.ui.details.update.toFinishedOn
import com.kaylakautai.inkle.ui.stamps.StampCelebrations
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

/** How many Google Books matches to offer for a scanned cover. */
private const val MAX_MATCHES = 3

@HiltViewModel(assistedFactory = AddBookViewModel.Factory::class)
class AddBookViewModel @AssistedInject constructor(
    private val fireRepository: FireRepository,
    private val bookRepository: BookRepository,
    private val authRepository: AuthRepository,
    private val celebrations: StampCelebrations,
    private val clock: Clock,
    /** The fields to start with: the route this screen was opened with. */
    @Assisted private val args: AddBook,
    services: ViewModelServices
) : BaseViewModel(services) {

    /** The saved manual book being edited, if this is an edit (it is on the shelf Details came from). */
    private val editing: MBook? = args.editBookId?.let { id ->
        fireRepository.savedBooks.value.firstOrNull { it.googleBookId == id }
    }

    val uiState: StateFlow<AddBookUiState>
        field: MutableStateFlow<AddBookUiState> = MutableStateFlow(
            AddBookUiState(
                isEditing = args.editBookId != null,
                checkBeforeSaving = args.fromCover,
                coverLines = args.coverLines,
                findingMatches = args.fromCover,
                title = (editing?.title ?: args.title).limitTo(TextLimits.TITLE),
                authors = editing?.authors?.map { it.trim() }?.filter { it.isNotEmpty() }
                    ?: args.authors.toAuthorNames(),
                pages = (editing?.pageCount ?: args.pageCount)
                    ?.takeIf { it in 1..StoredBook.MAX_PAGE }?.toString().orEmpty(),
                finishedYear = maxFinishedYear(clock),
                maxFinishedYear = maxFinishedYear(clock)
            )
        )

    /** Set synchronously on a save, so a second tap before the first is processed is ignored. */
    private var saving = false

    /** The Google ids of the books on the shelf, kept up to date while matches are shown. */
    private var shelfIds: Set<String> = emptySet()

    /** The match opened from here that wasn't on the shelf yet: if it is when we're back, we're done. */
    private var openedUnsavedMatch: String? = null

    init {
        if (args.fromCover) {
            watchShelf()
            findMatches()
        }
    }

    private fun watchShelf() {
        viewModelScope.launch {
            fireRepository.savedBooks.collect { books ->
                shelfIds = books.mapNotNull { it.googleBookId }.toSet()
                uiState.update { state ->
                    state.copy(matches = state.matches.map { it.copy(onShelf = it.bookId in shelfIds) })
                }
            }
        }
    }

    /**
     * Looks the cover up in Google Books, trying the most precise query first. No match (or
     * being offline) just leaves the prefilled form to carry on with.
     */
    private fun findMatches() {
        viewModelScope.launch {
            val matches = lookUpMatches()
            uiState.update {
                it.copy(
                    matches = matches.map { match -> match.copy(onShelf = match.bookId in shelfIds) },
                    findingMatches = false
                )
            }
        }
    }

    private suspend fun lookUpMatches(): List<CoverMatch> {
        for (query in coverSearchQueries(args.title, args.coverLines)) {
            val result = try {
                bookRepository.getBooksByQuery(query).first { it !is RemoteResult.Loading }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AddBookViewModel", "Couldn't look up the cover", e)
                return emptyList()
            }
            // An error (e.g. offline) won't be fixed by a looser query.
            val books = (result as? RemoteResult.Success)?.data ?: return emptyList()
            val found = books.mapNotNull { book ->
                val id = book.googleBookId ?: return@mapNotNull null
                val title = book.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                CoverMatch(
                    bookId = id,
                    title = title,
                    authors = book.authors.orEmpty().joinToString(", "),
                    imageUrl = book.imgUrl?.takeIf { it.isNotBlank() },
                    pageCount = book.pageCount,
                    description = book.description?.takeIf { it.isNotBlank() },
                    authorNames = book.authors.orEmpty()
                )
            }
            // Same results as searching the title in Search; the author only reorders them.
            val matches = rankByAuthor(found, args.authors).take(MAX_MATCHES)
            if (matches.isNotEmpty()) return matches
        }
        return emptyList()
    }

    /** A match was tapped: preview it without leaving this form. */
    fun onMatchClick(bookId: String) = uiState.update { it.copy(previewMatchId = bookId) }

    fun onDismissPreview() = uiState.update { it.copy(previewMatchId = null) }

    /**
     * The previewed match is the book: save it to the shelf as Library, exactly as saving it from
     * its Details page does, and go back to Search. (Reading or Finished are set from Details.)
     */
    fun onAddMatchToShelf(bookId: String) {
        val match = uiState.value.matches.firstOrNull { it.bookId == bookId } ?: return
        if (match.onShelf) return onOpenMatch(bookId)
        if (saving) return
        startSaving()
        viewModelScope.launch {
            val userId = authRepository.currentUserId
            if (userId == null) {
                stopSaving()
                showToast(getString(R.string.book_save_error))
                return@launch
            }
            val book = MBook(
                googleBookId = match.bookId,
                userId = userId,
                title = match.title,
                authors = match.authorNames,
                pageCount = match.pageCount
            )
            val result = try {
                fireRepository.addBook(book)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Error", "onAddMatchToShelf: Error adding book", e)
                stopSaving()
                showToast(getString(R.string.book_save_error))
                return@launch
            }
            showWriteToast(result, savedRes = R.string.book_saved_toast)
            // Leaving this screen: `saving` stays set so nothing saves twice.
            uiState.update { it.copy(previewMatchId = null) }
            navigateBack()
        }
    }

    /** The previewed match is the book: open it like any searched book. Back returns to this form. */
    fun onOpenMatch(bookId: String) {
        uiState.update { it.copy(previewMatchId = null) }
        openedUnsavedMatch = bookId.takeIf { id -> uiState.value.matches.none { it.bookId == id && it.onShelf } }
        navigate(NavigateTo(Details(bookId)))
    }

    /**
     * The form is on screen (again). If the match opened from here was saved meanwhile there's
     * nothing left to do on it, so it closes rather than leave Back landing on a stale form.
     */
    fun onScreenShown() {
        val opened = openedUnsavedMatch ?: return
        openedUnsavedMatch = null
        if (opened in shelfIds) navigateBack()
    }

    /** A line read off the cover is the title. */
    fun onUseLineAsTitle(line: String) = onTitleChanged(line)

    /** A line read off the cover is an author. */
    fun onUseLineAsAuthor(line: String) {
        onAuthorInputChanged(line)
        onAddAuthor()
    }

    fun onTitleChanged(input: String) {
        uiState.update { it.copy(title = input.limitTo(TextLimits.TITLE), titleError = null) }
    }

    fun onAuthorInputChanged(input: String) {
        uiState.update {
            it.copy(authorInput = input.limitTo(TextLimits.AUTHOR_NAME), authorsError = null)
        }
    }

    /** Turns the typed name into a pill (Enter, or the add button). */
    fun onAddAuthor() {
        val state = uiState.value
        val name = state.authorInput.trim()
        if (name.isEmpty()) return
        val alreadyAdded = state.authors.any { it.equals(name, ignoreCase = true) }
        when {
            alreadyAdded -> uiState.update { it.copy(authorInput = "", authorsError = null) }
            state.authors.size >= StoredBook.MAX_AUTHORS -> uiState.update {
                it.copy(authorsError = getString(R.string.add_book_authors_too_many, StoredBook.MAX_AUTHORS.toString()))
            }
            else -> uiState.update {
                it.copy(authors = it.authors + name, authorInput = "", authorsError = null)
            }
        }
    }

    fun onRemoveAuthor(name: String) {
        uiState.update { it.copy(authors = it.authors - name, authorsError = null) }
    }

    fun onPagesChanged(input: String) {
        uiState.update { it.copy(pages = input.digitsOnly(), pagesError = null) }
    }

    fun onStatusChanged(status: BookStatus) {
        uiState.update {
            it.copy(
                status = status,
                currentPageError = null,
                finishedDayError = false,
                finishedDateError = null
            )
        }
    }

    fun onCurrentPageChanged(input: String) {
        uiState.update { it.copy(currentPage = input.digitsOnly(), currentPageError = null) }
    }

    fun onFinishedYearChanged(year: Int) {
        if (year !in MIN_FINISHED_YEAR..maxFinishedYear(clock)) return
        uiState.update { it.copy(finishedYear = year, finishedDayError = false, finishedDateError = null) }
    }

    fun onFinishedMonthChanged(month: Int?) {
        uiState.update {
            it.copy(
                finishedMonth = month,
                finishedDay = if (month == null) "" else it.finishedDay,
                finishedDayError = false,
                finishedDateError = null
            )
        }
    }

    fun onFinishedDayChanged(input: String) {
        uiState.update {
            it.copy(finishedDay = input.digitsOnly(maxDigits = 2), finishedDayError = false, finishedDateError = null)
        }
    }

    fun onSaveClick() {
        if (saving) return
        val draft = validate() ?: return
        startSaving()
        if (args.editBookId != null) saveEdit(draft) else save(draft, checkDuplicate = true)
    }

    /**
     * Saves the new title, authors and pages onto the book being edited. Nothing else changes: its
     * id (so its sessions), status, progress, rating and notes stay as they are.
     */
    private fun saveEdit(draft: Draft) {
        val saved = editing
        val documentId = saved?.id
        if (saved == null || documentId == null) {
            stopSaving()
            showToast(getString(R.string.book_save_error))
            return
        }
        // Fewer pages than the reader has already reached would make their progress impossible.
        val reached = saved.currentPage
        if (draft.pageCount != null && reached != null && reached > draft.pageCount) {
            stopSaving()
            uiState.update {
                it.copy(pagesError = getString(R.string.edit_book_pages_below_progress, reached.toString()))
            }
            return
        }
        val unchanged = draft.title == saved.title.orEmpty() &&
            draft.authors == saved.authors.orEmpty() &&
            draft.pageCount == saved.pageCount
        if (unchanged) {
            showToast(getString(R.string.update_no_changes_made))
            navigateBack()
            return
        }
        viewModelScope.launch {
            // A blank value removes the optional field (see FireRepository.updateBook).
            val updates = mapOf(
                StoredBook.TITLE to draft.title,
                StoredBook.AUTHORS to draft.authors.takeIf { it.isNotEmpty() },
                StoredBook.PAGE_COUNT to draft.pageCount
            )
            val result = try {
                fireRepository.updateBook(documentId, updates)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Error", "saveEdit: Error updating book", e)
                stopSaving()
                showToast(getString(R.string.update_book_error))
                return@launch
            }
            showWriteToast(result, savedRes = R.string.update_book_success)
            // Leaving this screen: `saving` stays set so nothing saves twice.
            navigateBack()
        }
    }

    /** Checks the form and shows what's wrong under each field. Null if something is. */
    private fun validate(): Draft? {
        val state = uiState.value

        val title = state.title.trim()
        val titleError = if (title.isEmpty()) getString(R.string.add_book_title_required) else null

        // A name typed but not yet entered still counts, so it isn't lost on save.
        val pending = state.authorInput.trim()
        val authors = if (pending.isNotEmpty() && state.authors.none { it.equals(pending, ignoreCase = true) }) {
            state.authors + pending
        } else {
            state.authors
        }
        val authorsError = if (authors.size > StoredBook.MAX_AUTHORS) {
            getString(R.string.add_book_authors_too_many, StoredBook.MAX_AUTHORS.toString())
        } else {
            null
        }

        val pageCount = state.pages.toPageOrNull(StoredBook.MAX_PAGE)
        val pagesError = if (state.pages.isNotEmpty() && pageCount == null) {
            getString(R.string.add_book_pages_error, StoredBook.MAX_PAGE.grouped())
        } else {
            null
        }

        val reading = state.status == BookStatus.READING
        // A page you're on can't be past the end of the book, when its length is known.
        val pageLimit = pageCount ?: StoredBook.MAX_PAGE
        val currentPage = if (reading) state.currentPage.toPageOrNull(pageLimit) else null
        val currentPageError = if (reading && state.currentPage.isNotEmpty() && currentPage == null) {
            getString(R.string.add_book_page_range_error, pageLimit.grouped())
        } else {
            null
        }

        val finished = state.status == BookStatus.FINISHED
        val finishedOn = if (finished) {
            FinishedParts(
                year = state.finishedYear,
                month = state.finishedMonth,
                day = state.finishedDay
            ).toFinishedOn()
        } else {
            null
        }
        val finishedDayError = finished && finishedOn == null
        val finishedDateError = if (finishedOn != null && finishedOn.isAfter(LocalDate.now(clock))) {
            getString(R.string.add_book_finished_future)
        } else {
            null
        }

        uiState.update {
            it.copy(
                titleError = titleError,
                authorsError = authorsError,
                pagesError = pagesError,
                currentPageError = currentPageError,
                finishedDayError = finishedDayError,
                finishedDateError = finishedDateError
            )
        }
        if (titleError != null || authorsError != null || pagesError != null ||
            currentPageError != null || finishedDayError || finishedDateError != null
        ) {
            return null
        }
        return Draft(
            title = title,
            authors = authors,
            pageCount = pageCount,
            status = state.status,
            currentPage = currentPage,
            finishedOn = finishedOn
        )
    }

    private fun save(draft: Draft, checkDuplicate: Boolean) {
        viewModelScope.launch {
            val userId = authRepository.currentUserId
            if (userId == null) {
                stopSaving()
                showToast(getString(R.string.book_save_error))
                return@launch
            }
            if (checkDuplicate && isOnShelf(draft)) {
                stopSaving()
                showDuplicateDialog(draft)
                return@launch
            }

            // The same rules as saving from Details: the dates follow the status.
            val (started, finished) = readingTimes(
                status = draft.status,
                savedStarted = null,
                savedFinished = null,
                finishedOn = draft.finishedOn,
                now = clock.timestamp()
            )
            val id = newManualBookId()
            val book = MBook(
                googleBookId = id,
                userId = userId,
                title = draft.title,
                authors = draft.authors,
                pageCount = draft.pageCount,
                currentPage = draft.currentPage,
                startedReading = started,
                finishedReading = finished,
                finishedOn = draft.finishedOn?.display
            )
            val result = try {
                fireRepository.addBook(book)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Error", "save: Error adding book", e)
                stopSaving()
                showToast(getString(R.string.book_save_error))
                return@launch
            }
            showWriteToast(result, savedRes = R.string.book_saved_toast)
            if (draft.status == BookStatus.FINISHED) {
                celebrations.bookFinished(book.shelfKey(), finished)
            }
            // Leaving this screen: `saving` stays set so nothing saves twice.
            navigate(NavigateTo(Details(id), popCurrent = true))
        }
    }

    /** Whether the shelf already has a book with this title and these authors. */
    private suspend fun isOnShelf(draft: Draft): Boolean {
        val shelf = try {
            fireRepository.fetchSavedBooksByUser().getOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d("AddBookViewModel", "Couldn't read the shelf to check for a duplicate: $e")
            null
        } ?: fireRepository.savedBooks.value
        val key = bookKey(draft.title, draft.authors)
        return shelf.any { bookKey(it.title.orEmpty(), it.authors.orEmpty()) == key }
    }

    private fun showDuplicateDialog(draft: Draft) {
        showDialog(
            DialogState(
                message = getString(R.string.add_book_duplicate_message),
                primaryButtonText = getString(R.string.add_book_duplicate_add),
                onPrimaryClick = {
                    dismissDialog()
                    startSaving()
                    save(draft, checkDuplicate = false)
                },
                secondaryButtonText = getString(R.string.update_cancel),
                onSecondaryClick = { dismissDialog() },
                onDismissRequest = { dismissDialog() }
            )
        )
    }

    private fun startSaving() {
        saving = true
        uiState.update { it.copy(saving = true) }
    }

    private fun stopSaving() {
        saving = false
        uiState.update { it.copy(saving = false) }
    }

    @AssistedFactory
    interface Factory {
        fun create(args: AddBook): AddBookViewModel
    }

    /** The values of a valid form, ready to save. */
    private data class Draft(
        val title: String,
        val authors: List<String>,
        val pageCount: Int?,
        val status: BookStatus,
        val currentPage: Int?,
        val finishedOn: FinishedOn?
    )
}

/** The names in a comma or new line separated list (as a route passes them): trimmed, no blanks or repeats. */
private fun String.toAuthorNames(): List<String> =
    split(',', '\n')
        .map { it.trim().limitTo(TextLimits.AUTHOR_NAME) }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .take(StoredBook.MAX_AUTHORS)

/** Keeps the digits typed, up to [maxDigits] (a page can't have more than the page limit does). */
private fun String.digitsOnly(maxDigits: Int = StoredBook.MAX_PAGE.toString().length): String =
    filter(Char::isDigit).take(maxDigits)

/** A typed page from 1 to [max], or null if blank or out of range. */
private fun String.toPageOrNull(max: Int): Int? =
    takeIf { it.isNotEmpty() }?.toIntOrNull()?.takeIf { it in 1..max }

private fun Int.grouped(): String = "%,d".format(this)

/** Whether this date is after [today]: a month later in this year, or a day later. */
private fun FinishedOn.isAfter(today: LocalDate): Boolean {
    val pickedYear = year
    val pickedMonth = month
    val pickedDay = day
    return when {
        pickedMonth == null -> pickedYear > today.year
        pickedDay == null -> pickedYear > today.year ||
            (pickedYear == today.year && pickedMonth > today.monthValue)
        else -> LocalDate.of(pickedYear, pickedMonth, pickedDay).isAfter(today)
    }
}

/** Same title and authors, ignoring case, spacing and author order. */
private fun bookKey(title: String, authors: List<String>): String {
    fun String.normalised(): String =
        trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
    val authorKey = authors.map { it.normalised() }.filter { it.isNotEmpty() }.sorted().joinToString(";")
    return title.normalised() + "|" + authorKey
}
