package com.kaylakautai.inkle.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.ui.components.LibraryPageTitle
import com.kaylakautai.inkle.ui.theme.AppTheme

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
    Column(modifier = modifier.fillMaxSize()) {
        LibraryPageTitle(
            text = stringResource(R.string.session_title),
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppTheme.spacing.mdSpacing)
                )
            } else {
                ReadingCarousel(
                    books = state.books,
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
            JournalSheet(
                sessions = state.sessions.filter { it.googleBookId == selected.shelfId() },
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
