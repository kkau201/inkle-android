package com.kaylakautai.inkle.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.google.firebase.Timestamp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.ui.components.LibraryPageTitle
import com.kaylakautai.inkle.ui.components.shelfKey
import com.kaylakautai.inkle.ui.components.shelfSwatches
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.Muted

/**
 * The Session screen: the books being read in a carousel, the selected one's progress and
 * actions centred below the title, and the log and finish forms. Tapping the centred book opens
 * its journal in a sheet. Each part lives in its own file in this package.
 */
@Composable
fun SessionContent(
    state: SessionUiState,
    onBookSelected: (String) -> Unit,
    onLogByChanged: (SessionLogBy) -> Unit,
    onPagesChanged: (String) -> Unit,
    onNoteChanged: (String) -> Unit,
    onYearChanged: (Int) -> Unit,
    onMonthChanged: (Int?) -> Unit,
    onDayChanged: (String) -> Unit,
    onStartLog: () -> Unit,
    onCancelLog: () -> Unit,
    onChangeDay: () -> Unit,
    onUseToday: () -> Unit,
    onSave: () -> Unit,
    onRemove: (MSession) -> Unit,
    onRetry: () -> Unit,
    onStartBook: (MBook) -> Unit = {},
    onFindBooks: () -> Unit = {},
    onMarkFinished: () -> Unit,
    catchUpEnabled: Boolean,
    onCatchUpClick: (MBook, Int) -> Unit,
    onFinishRatingChanged: (Int) -> Unit,
    onFinishNoteChanged: (String) -> Unit,
    onCancelFinish: () -> Unit,
    onConfirmFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selected =
        state.books.find { it.shelfId() == state.selectedBookId } ?: state.books.firstOrNull()
    var journalOpen by rememberSaveable { mutableStateOf(false) }
    var startBookOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxSize()) {
        SessionHeader(
            bookCount = state.books.size.takeIf { state.booksLoaded && it > 0 },
            modifier = Modifier
                .padding(top = 24.dp)
                .padding(horizontal = AppTheme.spacing.mdSpacing)
        )
        // Fills what is left under the title, with the book and its info centred in it. It still
        // scrolls if a large text size makes the content taller than the space.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically)
        ) {
            if (!state.booksLoaded) {
                // Still loading: show nothing rather than flashing the empty state.
                if (state.loadFailed) {
                    LoadErrorCard(
                        onRetry = onRetry,
                        modifier = Modifier.padding(horizontal = AppTheme.spacing.mdSpacing)
                    )
                }
            } else if (state.books.isEmpty()) {
                NoReadingBooks(
                    hasWantToRead = state.wantToReadBooks.isNotEmpty(),
                    onStartBook = { startBookOpen = true },
                    onFindBooks = onFindBooks,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppTheme.spacing.mdSpacing)
                )
            } else {
                ReadingCarousel(
                    books = state.books,
                    sessions = state.sessions,
                    selectedBookId = state.selectedBookId,
                    onBookSelected = onBookSelected,
                    onSelectedBookClick = { journalOpen = true }
                )
                selected?.let { book ->
                    SelectedBook(
                        book = book,
                        sessions = state.sessions.filter { it.googleBookId == book.shelfId() },
                        catchUpEnabled = catchUpEnabled,
                        onStartLog = onStartLog,
                        onMarkFinished = onMarkFinished,
                        onCatchUp = onCatchUpClick,
                        modifier = Modifier.padding(horizontal = AppTheme.spacing.mdSpacing)
                    )
                }
            }
        }
        if (journalOpen && selected != null) {
            val swatches = shelfSwatches(state.books.map { it.shelfKey() })
            val selectedIndex = state.books.indexOfFirst { it.shelfId() == selected.shelfId() }.coerceAtLeast(0)
            JournalSheet(
                book = selected,
                cloth = swatches[selectedIndex].cloth,
                sessions = state.sessions.filter { it.googleBookId == selected.shelfId() },
                onLogSession = {
                    journalOpen = false
                    onStartLog()
                },
                onRemove = onRemove,
                onDismiss = { journalOpen = false }
            )
        }
        if (state.logging && selected != null) {
            SessionLogDialog(
                state = state.copy(books = listOf(selected)),
                onBookSelected = onBookSelected,
                onLogByChanged = onLogByChanged,
                onPagesChanged = onPagesChanged,
                onNoteChanged = onNoteChanged,
                onYearChanged = onYearChanged,
                onMonthChanged = onMonthChanged,
                onDayChanged = onDayChanged,
                onChangeDay = onChangeDay,
                onUseToday = onUseToday,
                onCancel = onCancelLog,
                onSave = onSave
            )
        }
        if (startBookOpen && state.wantToReadBooks.isNotEmpty()) {
            StartBookSheet(
                books = state.wantToReadBooks,
                onPick = { book ->
                    startBookOpen = false
                    onStartBook(book)
                },
                onDismiss = { startBookOpen = false }
            )
        }
        state.finishing?.let { pending ->
            FinishBookDialog(
                form = pending.form,
                onRatingChanged = onFinishRatingChanged,
                onNoteChanged = onFinishNoteChanged,
                onCancel = onCancelFinish,
                onConfirm = onConfirmFinish
            )
        }
    }
}

@Composable
private fun SessionHeader(
    bookCount: Int?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = stringResource(R.string.session_eyebrow),
            color = Muted,
            style = MaterialTheme.typography.labelLarge
        )
        LibraryPageTitle(
            text = stringResource(R.string.session_title),
            modifier = Modifier.padding(top = 2.dp)
        )
        if (bookCount != null) {
            val count = pluralStringResource(R.plurals.home_book_count, bookCount, bookCount)
            Text(
                text = stringResource(R.string.session_header_subtitle, count),
                color = Muted,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF, heightDp = 760)
@Composable
private fun SessionContentPreview() {
    val started = Timestamp(1_735_689_600, 0)
    val books = listOf(
        MBook(
            id = "1",
            googleBookId = "gb-1",
            title = "Pride and Prejudice",
            authors = listOf("Jane Austen"),
            pageCount = 282,
            currentPage = 120,
            startedReading = started
        ),
        MBook(
            id = "2",
            googleBookId = "gb-2",
            title = "Piranesi",
            authors = listOf("Susanna Clarke"),
            pageCount = 245,
            currentPage = 64,
            startedReading = started
        ),
        MBook(
            id = "3",
            googleBookId = "gb-3",
            title = "Dune",
            authors = listOf("Frank Herbert"),
            pageCount = 688,
            currentPage = 210,
            startedReading = started
        )
    )
    AppTheme {
        SessionContent(
            state = SessionUiState(
                books = books,
                booksLoaded = true,
                selectedBookId = "gb-1"
            ),
            onBookSelected = {},
            onLogByChanged = {},
            onPagesChanged = {},
            onNoteChanged = {},
            onYearChanged = {},
            onMonthChanged = {},
            onDayChanged = {},
            onStartLog = {},
            onCancelLog = {},
            onChangeDay = {},
            onUseToday = {},
            onSave = {},
            onRemove = {},
            onRetry = {},
            onMarkFinished = {},
            catchUpEnabled = true,
            onCatchUpClick = { _, _ -> },
            onFinishRatingChanged = {},
            onFinishNoteChanged = {},
            onCancelFinish = {},
            onConfirmFinish = {}
        )
    }
}
