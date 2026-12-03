package com.kaylakautai.inkle.ui.addbook

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.timestamp
import com.kaylakautai.inkle.data.RemoteResult
import com.kaylakautai.inkle.model.AuthorEntry
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.model.digitsOnly
import com.kaylakautai.inkle.model.enter
import com.kaylakautai.inkle.model.grouped
import com.kaylakautai.inkle.model.limitTo
import com.kaylakautai.inkle.model.newManualBookId
import com.kaylakautai.inkle.model.toPageOrNull
import com.kaylakautai.inkle.model.withPending
import com.kaylakautai.inkle.nav.AddBook
import com.kaylakautai.inkle.nav.Details
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.repo.BookRepository
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.ui.components.DialogState
import com.kaylakautai.inkle.ui.components.shelfKey
import com.kaylakautai.inkle.ui.details.StatusPick
import com.kaylakautai.inkle.ui.details.StatusPicker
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

    val uiState: StateFlow<AddBookUiState>
        field: MutableStateFlow<AddBookUiState> = MutableStateFlow(
            AddBookUiState(
                checkBeforeSaving = args.fromCover,
                coverLines = args.coverLines,
                findingMatches = args.fromCover,
                title = args.title.limitTo(TextLimits.TITLE),
                authors = args.authors.toAuthorNames(),
                pages = args.pageCount?.takeIf { it in 1..StoredBook.MAX_PAGE }?.toString().orEmpty(),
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

    /** The previewed match is the book: asks which status to save it with, as Details does. */
    fun onAddMatchToShelf(bookId: String) {
        val match = uiState.value.matches.firstOrNull { it.bookId == bookId } ?: return
        if (match.onShelf) return onOpenMatch(bookId)
        if (saving) return
        pickingStatusFor = match.bookId
        statusPicker.open(title = R.string.details_add_shelf, current = null)
    }

    /** The match whose status is being asked for. */
    private var pickingStatusFor: String? = null

    /** Asks for the status, in the same dialog Details uses to save a book. */
    private val statusPicker = StatusPicker(
        clock = clock,
        getString = { getString(it) },
        showDialog = { showDialog(it) },
        dismissDialog = { dismissDialog() },
        onPick = ::onStatusPicked
    )

    private fun onStatusPicked(pick: StatusPick) {
        val match = uiState.value.matches.firstOrNull { it.bookId == pickingStatusFor } ?: return
        pickingStatusFor = null
        saveMatch(match, pick)
    }

    /**
     * Saves the match to the shelf with the picked status, exactly as saving it from its Details
     * page does, and goes back to Search.
     */
    private fun saveMatch(match: CoverMatch, pick: StatusPick) {
        if (saving) return
        startSaving()
        viewModelScope.launch {
            val userId = authRepository.currentUserId
            if (userId == null) {
                stopSaving()
                showToast(getString(R.string.book_save_error))
                return@launch
            }
            val (started, finished) = readingTimes(
                status = pick.status,
                savedStarted = null,
                savedFinished = null,
                finishedOn = pick.finishedOn,
                now = clock.timestamp()
            )
            val book = MBook(
                googleBookId = match.bookId,
                userId = userId,
                title = match.title,
                authors = match.authorNames,
                pageCount = match.pageCount,
                currentPage = pick.startPage,
                startedReading = started,
                finishedReading = finished,
                finishedOn = pick.finishedOn?.display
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
            if (pick.status == BookStatus.FINISHED) {
                celebrations.bookFinished(book.shelfKey(), finished)
            }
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
        save(draft, checkDuplicate = true)
    }

    /** Checks the form and shows what's wrong under each field. Null if something is. */
    private fun validate(): Draft? {
        val state = uiState.value

        val title = state.title.trim()
        val titleError = if (title.isEmpty()) getString(R.string.add_book_title_required) else null

        // A name typed but not yet entered still counts, so it isn't lost on save.
        val authors = state.authors.withPending(state.authorInput)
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
