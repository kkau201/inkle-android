package com.kaylakautai.inkle.ui.search

import android.net.Uri
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.ErrorType
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.coroutines.CoroutineDispatcherProvider
import com.kaylakautai.inkle.data.RemoteResult
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.Isbn
import com.kaylakautai.inkle.nav.AddBook
import com.kaylakautai.inkle.nav.Details
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.repo.BookRepository
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.ui.addbook.guessTitleAndAuthor
import com.kaylakautai.inkle.ui.addbook.readableCoverLines
import com.kaylakautai.inkle.ui.components.DialogState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    services: ViewModelServices,
    private val bookRepository: BookRepository,
    fireRepository: FireRepository,
    private val coverTextReader: CoverTextReader,
    dispatchers: CoroutineDispatcherProvider,
    private val savedStateHandle: SavedStateHandle
) : BaseViewModel(services) {

    /** The text in the search box, exactly as typed. Survives process death. */
    val query: StateFlow<String> = savedStateHandle.getStateFlow(KEY_QUERY, "")

    /** Saved books keyed by Google Books ID so search results can badge books already on the shelf. */
    val shelfStatuses: StateFlow<Map<String, BookStatus>> = fireRepository.savedBooks
        .map { books ->
            books.mapNotNull { book ->
                book.googleBookId?.let { id -> id to book.bookStatus }
            }.toMap()
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Fired by the keyboard's Search key to skip the typing delay. */
    private val searchNow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Bumped by Retry so the same query runs again. */
    private val retries = MutableStateFlow(0)

    /** The query to search for: once typing pauses, or straight away on the Search key. */
    @OptIn(FlowPreview::class)
    private val submittedQuery: Flow<String> = merge(
        query.debounce { if (it.isBlank()) 0L else SEARCH_DEBOUNCE_MS },
        searchNow.map { query.value }
    )
        .map { it.trim() }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val results: StateFlow<SearchResults> = combine(submittedQuery, retries) { query, _ -> query }
        // A newer query (or retry) cancels the request still in flight.
        .flatMapLatest { query ->
            if (query.length < MIN_QUERY_LENGTH) flowOf(SearchResults.Idle) else search(query)
        }
        .flowOn(dispatchers.getIo())
        // Lazily (not WhileSubscribed): keeps the last query and its results while the screen
        // is hidden, e.g. behind Details, so coming back doesn't search again.
        .stateIn(viewModelScope, SharingStarted.Lazily, SearchResults.Idle)

    private fun search(query: String): Flow<SearchResults> =
        bookRepository.getBooksByQuery(query)
            .map { result ->
                when (result) {
                    is RemoteResult.Loading -> SearchResults.Loading
                    is RemoteResult.Success -> SearchResults.Success(result.data)
                    is RemoteResult.Error -> SearchResults.Error(result.exception)
                }
            }
            .catch { emit(SearchResults.Error(it)) }

    fun onQueryChange(input: String) {
        savedStateHandle[KEY_QUERY] = input
    }

    fun onSearchClick() {
        searchNow.tryEmit(Unit)
    }

    fun onRetryClick() {
        retries.value++
    }

    fun onBookClick(bookId: String) = navigate(NavigateTo(Details(bookId)))

    /** Opens the add-by-hand form with what was searched for as the title, to save retyping it. */
    fun onAddManuallyClick() = navigate(NavigateTo(AddBook(title = query.value.trim())))

    /**
     * A barcode was scanned ([raw] is its value). A book barcode is looked up by ISBN: a match
     * opens its Details page, no match offers the add-by-hand form.
     */
    fun onBarcodeScanned(raw: String?) {
        val isbn = Isbn.parse(raw)
        if (isbn == null) {
            showMessage(getString(R.string.search_barcode_invalid))
            return
        }
        lookUpIsbn(isbn)
    }

    /** The scanner couldn't run, e.g. Play services is missing or out of date. (Cancelling isn't a failure.) */
    fun onBarcodeScanFailed() = showMessage(getString(R.string.search_barcode_unavailable))

    /**
     * A photo of a cover is ready ([photo] is deleted once read, if the app took it). The text on
     * it fills the add-book form, which the reader then checks; nothing is saved automatically.
     */
    fun onCoverPhoto(photo: Uri) {
        viewModelScope.launch {
            updateLoadingState(LoadingState.Loading())
            val lines = try {
                coverTextReader.read(photo)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't read the cover photo", e)
                updateLoadingState(LoadingState.Failed(null))
                showMessage(getString(R.string.search_cover_unavailable))
                return@launch
            }
            updateLoadingState(LoadingState.Success)
            val guess = guessTitleAndAuthor(lines)
            if (guess == null) {
                showToast(getString(R.string.search_cover_unreadable))
                navigate(NavigateTo(AddBook()))
            } else {
                navigate(
                    NavigateTo(
                        AddBook(
                            title = guess.title,
                            authors = guess.authors,
                            fromCover = true,
                            coverLines = readableCoverLines(lines)
                        )
                    )
                )
            }
        }
    }

    /** There is no camera app to take the cover photo. */
    fun onNoCameraApp() = showMessage(getString(R.string.search_cover_no_camera))

    private fun lookUpIsbn(isbn: String) {
        viewModelScope.launch {
            updateLoadingState(LoadingState.Loading())
            val result = bookRepository.getBooksByQuery("isbn:$isbn")
                .catch { emit(RemoteResult.Error(it)) }
                .first { it !is RemoteResult.Loading }
            when (result) {
                is RemoteResult.Success -> {
                    updateLoadingState(LoadingState.Success)
                    val bookId = result.data.firstOrNull()?.googleBookId
                    if (bookId == null) showIsbnNotFound() else onBookClick(bookId)
                }
                is RemoteResult.Error -> {
                    updateLoadingState(LoadingState.Failed(null))
                    showIsbnLookupFailed(isbn, result.exception)
                }
                RemoteResult.Loading -> Unit
            }
        }
    }

    private fun showMessage(message: String) = showDialog(
        DialogState(
            message = message,
            primaryButtonText = getString(R.string.error_ok),
            onPrimaryClick = { dismissDialog() },
            onDismissRequest = { dismissDialog() }
        )
    )

    private fun showIsbnNotFound() = showDialog(
        DialogState(
            title = getString(R.string.search_barcode_not_found_title),
            message = getString(R.string.search_barcode_not_found_message),
            primaryButtonText = getString(R.string.search_add_manually),
            onPrimaryClick = {
                dismissDialog()
                navigate(NavigateTo(AddBook()))
            },
            secondaryButtonText = getString(R.string.update_cancel),
            onSecondaryClick = { dismissDialog() },
            onDismissRequest = { dismissDialog() }
        )
    )

    /** Unlike [showErrorDialog], this stays on Search (Back there would leave the app) and can retry. */
    private fun showIsbnLookupFailed(isbn: String, exception: Throwable?) {
        val error = (exception as? ErrorType) ?: ErrorType.UnknownNetworkException(exception)
        showDialog(
            DialogState(
                title = getString(error.title),
                message = getString(error.body),
                primaryButtonText = getString(R.string.error_try_again),
                onPrimaryClick = {
                    dismissDialog()
                    lookUpIsbn(isbn)
                },
                secondaryButtonText = getString(R.string.update_cancel),
                onSecondaryClick = { dismissDialog() },
                onDismissRequest = { dismissDialog() }
            )
        )
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 400L
        const val MIN_QUERY_LENGTH = 2
        private const val KEY_QUERY = "query"
        private const val TAG = "SearchViewModel"
    }
}