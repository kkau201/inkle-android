package com.kaylakautai.inkle.ui.addbook

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.ui.components.AuthorsField
import com.kaylakautai.inkle.ui.components.InkleButton
import com.kaylakautai.inkle.ui.components.InkleFieldError
import com.kaylakautai.inkle.ui.components.InkleFieldLabel
import com.kaylakautai.inkle.ui.components.InkleTextField
import com.kaylakautai.inkle.ui.details.update.FinishedDateField
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted
import com.kaylakautai.inkle.ui.theme.OnInk

@Composable
fun AddBookContent(
    state: AddBookUiState,
    onMatchClick: (String) -> Unit,
    onDismissPreview: () -> Unit,
    onOpenMatch: (String) -> Unit,
    onAddMatchToShelf: (String) -> Unit,
    onUseLineAsTitle: (String) -> Unit,
    onUseLineAsAuthor: (String) -> Unit,
    onTitleChanged: (String) -> Unit,
    onAuthorInputChanged: (String) -> Unit,
    onAddAuthor: () -> Unit,
    onRemoveAuthor: (String) -> Unit,
    onPagesChanged: (String) -> Unit,
    onStatusChanged: (BookStatus) -> Unit,
    onCurrentPageChanged: (String) -> Unit,
    onFinishedYearChanged: (Int) -> Unit,
    onFinishedMonthChanged: (Int?) -> Unit,
    onFinishedDayChanged: (String) -> Unit,
    onSaveClick: () -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewed = state.matches.firstOrNull { it.bookId == state.previewMatchId }
    if (previewed != null) {
        MatchPreview(
            match = previewed,
            saving = state.saving,
            onAdd = { onAddMatchToShelf(previewed.bookId) },
            onOpen = { onOpenMatch(previewed.bookId) },
            onDismiss = onDismissPreview
        )
    }
    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            if (!state.checkBeforeSaving) {
                Text(
                    text = stringResource(R.string.add_book_intro),
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else if (state.findingMatches || state.matches.isNotEmpty()) {
                // Two clear parts after a cover scan: books Google found, then the form.
                CoverMatchList(
                    matches = state.matches,
                    finding = state.findingMatches,
                    onMatchClick = onMatchClick
                )
                HorizontalDivider(color = Cover)
                ScannedFormHeading(title = stringResource(R.string.add_book_scanned_heading))
            } else {
                ScannedFormHeading(title = stringResource(R.string.add_book_scanned_heading_none))
            }
            InkleTextField(
                value = state.title,
                onValueChange = onTitleChanged,
                label = stringResource(R.string.add_book_title_label),
                maxLength = TextLimits.TITLE,
                error = state.titleError,
                trailingIcon = if (state.title.isNotEmpty()) {
                    {
                        IconButton(onClick = { onTitleChanged("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cont_desc_clear_text)
                            )
                        }
                    }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth()
            )
            AuthorsField(
                authors = state.authors,
                input = state.authorInput,
                error = state.authorsError,
                onInputChanged = onAuthorInputChanged,
                onAdd = onAddAuthor,
                onRemove = onRemoveAuthor
            )
            if (state.coverLines.isNotEmpty()) {
                CoverLines(
                    lines = state.coverLines,
                    onUseAsTitle = onUseLineAsTitle,
                    onUseAsAuthor = onUseLineAsAuthor
                )
            }
            InkleTextField(
                value = state.pages,
                onValueChange = onPagesChanged,
                label = stringResource(R.string.add_book_pages_label),
                placeholder = stringResource(R.string.details_start_page_hint),
                error = state.pagesError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            StatusField(
                state = state,
                onStatusChanged = onStatusChanged,
                onCurrentPageChanged = onCurrentPageChanged,
                onFinishedYearChanged = onFinishedYearChanged,
                onFinishedMonthChanged = onFinishedMonthChanged,
                onFinishedDayChanged = onFinishedDayChanged
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InkleButton(
                text = stringResource(R.string.update_cancel),
                backgroundColor = CardBackground,
                contentColor = Ink,
                onClick = onCancelClick,
                modifier = Modifier.weight(1f)
            )
            InkleButton(
                text = stringResource(R.string.add_book_save),
                enabled = !state.saving,
                onClick = onSaveClick,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StatusField(
    state: AddBookUiState,
    onStatusChanged: (BookStatus) -> Unit,
    onCurrentPageChanged: (String) -> Unit,
    onFinishedYearChanged: (Int) -> Unit,
    onFinishedMonthChanged: (Int?) -> Unit,
    onFinishedDayChanged: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        InkleFieldLabel(text = stringResource(R.string.update_book_status))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BookStatus.entries.forEach { status ->
                val isSelected = status == state.status
                Text(
                    text = status.label(),
                    color = if (isSelected) OnInk else Ink,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) Ink else CardBackground)
                        .border(
                            width = if (isSelected) 0.dp else 1.dp,
                            color = Cover,
                            shape = CircleShape
                        )
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onStatusChanged(status) }
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
        when (state.status) {
            BookStatus.LIBRARY, BookStatus.DID_NOT_FINISH -> Unit
            BookStatus.READING -> InkleTextField(
                value = state.currentPage,
                onValueChange = onCurrentPageChanged,
                label = stringResource(R.string.update_book_current_page),
                placeholder = stringResource(R.string.details_start_page_hint),
                error = state.currentPageError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            BookStatus.FINISHED -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FinishedDateField(
                    year = state.finishedYear,
                    maxYear = state.maxFinishedYear,
                    month = state.finishedMonth,
                    day = state.finishedDay,
                    dayError = state.finishedDayError,
                    onYearChanged = onFinishedYearChanged,
                    onMonthChanged = onFinishedMonthChanged,
                    onDayChanged = onFinishedDayChanged
                )
                state.finishedDateError?.let { InkleFieldError(text = it) }
            }
        }
    }
}

@Composable
private fun BookStatus.label(): String = when (this) {
    BookStatus.LIBRARY -> stringResource(R.string.home_filter_want_to_read)
    BookStatus.READING -> stringResource(R.string.home_filter_reading)
    BookStatus.FINISHED -> stringResource(R.string.home_filter_finished)
    BookStatus.DID_NOT_FINISH -> stringResource(R.string.home_filter_dnf)
}
