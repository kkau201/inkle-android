package com.kaylakautai.inkle.ui.details.update

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.ui.components.AuthorsField
import com.kaylakautai.inkle.ui.components.InkleFieldLabel
import com.kaylakautai.inkle.ui.components.InkleTextField
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.ui.components.OutlineStar
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.OnInk


/** The title, authors and pages of a book added by hand, as typed. */
data class BookDetailsFields(
    val title: String,
    val titleError: String?,
    val authors: List<String>,
    val authorInput: String,
    val authorsError: String?,
    val pages: String,
    val pagesError: String?
)

/** What typing in [BookDetailsFields] does. */
data class BookDetailsActions(
    val onTitleChanged: (String) -> Unit,
    val onAuthorInputChanged: (String) -> Unit,
    val onAddAuthor: () -> Unit,
    val onRemoveAuthor: (String) -> Unit,
    val onPagesChanged: (String) -> Unit
)

@Composable
fun UpdateScreenContent(
    modifier: Modifier = Modifier,
    book: MBook,
    /** Only for a book added by hand: its title, authors and pages can be fixed here. */
    details: BookDetailsFields? = null,
    detailsActions: BookDetailsActions? = null,
    selectedStatus: BookStatus,
    finishedYear: Int,
    maxFinishedYear: Int,
    finishedMonth: Int?,
    finishedDay: String,
    finishedOnError: Boolean,
    currentPageInput: String,
    currentPageError: Boolean,
    selectedRating: Int,
    noteInput: String,
    onNoteInputChanged: (String) -> Unit,
    onStatusChanged: (BookStatus) -> Unit,
    onFinishedYearChanged: (Int) -> Unit,
    onFinishedMonthChanged: (Int?) -> Unit,
    onFinishedDayChanged: (String) -> Unit,
    onCurrentPageChanged: (String) -> Unit,
    onRatingChanged: (Int) -> Unit,
    onSaveClick: () -> Unit,
    onCancelClick: () -> Unit
) {
    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            if (details != null && detailsActions != null) {
                BookDetailsSection(details = details, actions = detailsActions)
            } else {
                Text(
                    text = book.title.orEmpty(),
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            StatusField(
                selected = selectedStatus,
                finishedYear = finishedYear,
                maxFinishedYear = maxFinishedYear,
                finishedMonth = finishedMonth,
                finishedDay = finishedDay,
                finishedOnError = finishedOnError,
                onStatusChanged = onStatusChanged,
                onFinishedYearChanged = onFinishedYearChanged,
                onFinishedMonthChanged = onFinishedMonthChanged,
                onFinishedDayChanged = onFinishedDayChanged,
                currentPageInput = currentPageInput,
                currentPageError = currentPageError,
                onCurrentPageChanged = onCurrentPageChanged
            )
            if (selectedStatus == BookStatus.FINISHED) {
                RatingField(
                    selectedRating = selectedRating,
                    onRatingChanged = onRatingChanged
                )
            }
            NotesField(
                noteInput = noteInput,
                onNoteInputChanged = onNoteInputChanged
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FormButton(
                text = stringResource(R.string.update_cancel),
                container = CardBackground,
                content = MaterialTheme.colorScheme.onBackground,
                border = Cover,
                onClick = onCancelClick,
                modifier = Modifier.weight(1f)
            )
            FormButton(
                text = stringResource(R.string.update_save),
                container = Ink,
                content = OnInk,
                onClick = onSaveClick,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** Fixing what was typed in when the book was added by hand. */
@Composable
private fun BookDetailsSection(details: BookDetailsFields, actions: BookDetailsActions) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text(
            text = stringResource(R.string.update_book_details_heading),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleLarge
        )
        InkleTextField(
            value = details.title,
            onValueChange = actions.onTitleChanged,
            label = stringResource(R.string.add_book_title_label),
            maxLength = TextLimits.TITLE,
            error = details.titleError,
            trailingIcon = if (details.title.isNotEmpty()) {
                {
                    IconButton(onClick = { actions.onTitleChanged("") }) {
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
            authors = details.authors,
            input = details.authorInput,
            error = details.authorsError,
            onInputChanged = actions.onAuthorInputChanged,
            onAdd = actions.onAddAuthor,
            onRemove = actions.onRemoveAuthor
        )
        InkleTextField(
            value = details.pages,
            onValueChange = actions.onPagesChanged,
            label = stringResource(R.string.add_book_pages_label),
            placeholder = stringResource(R.string.details_start_page_hint),
            error = details.pagesError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun StatusField(
    selected: BookStatus,
    finishedYear: Int,
    maxFinishedYear: Int,
    finishedMonth: Int?,
    finishedDay: String,
    finishedOnError: Boolean,
    onStatusChanged: (BookStatus) -> Unit,
    onFinishedYearChanged: (Int) -> Unit,
    onFinishedMonthChanged: (Int?) -> Unit,
    onFinishedDayChanged: (String) -> Unit,
    currentPageInput: String,
    currentPageError: Boolean,
    onCurrentPageChanged: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        InkleFieldLabel(text = stringResource(R.string.update_book_status))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BookStatus.entries.forEach { status ->
                val isSelected = status == selected
                Text(
                    text = status.shelfLabel(),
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
                        .clickable { onStatusChanged(status) }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
        if (selected == BookStatus.READING) {
            // The page they're on now (sessions move it on): editable to correct it.
            InkleTextField(
                value = currentPageInput,
                onValueChange = onCurrentPageChanged,
                label = stringResource(R.string.update_book_current_page),
                placeholder = stringResource(R.string.details_start_page_hint),
                error = if (currentPageError) stringResource(R.string.details_start_page_error) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (selected == BookStatus.FINISHED) {
            FinishedDateField(
                year = finishedYear,
                maxYear = maxFinishedYear,
                month = finishedMonth,
                day = finishedDay,
                dayError = finishedOnError,
                onYearChanged = onFinishedYearChanged,
                onMonthChanged = onFinishedMonthChanged,
                onDayChanged = onFinishedDayChanged
            )
        }
    }
}

/** Five stars to tap, with a label. Also used when finishing a book from the Session screen. */
@Composable
internal fun RatingField(
    selectedRating: Int,
    onRatingChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        InkleFieldLabel(text = stringResource(R.string.update_book_rating))
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (star in 1..5) {
                val description = stringResource(R.string.cont_desc_star_number, star)
                OutlineStar(
                    color = if (star <= selectedRating) Ink else Ink.copy(alpha = 0.28f),
                    filled = star <= selectedRating,
                    modifier = Modifier
                        .semantics { contentDescription = description }
                        .clickable { onRatingChanged(star) }
                )
            }
        }
    }
}

@Composable
private fun NotesField(
    noteInput: String,
    onNoteInputChanged: (String) -> Unit
) {
    InkleTextField(
        value = noteInput,
        onValueChange = onNoteInputChanged,
        label = stringResource(R.string.update_book_notes),
        maxLength = TextLimits.BOOK_NOTES,
        singleLine = false,
        minLines = 5
    )
}


@Composable
private fun FormButton(
    text: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    border: Color? = null
) {
    Text(
        text = text,
        color = content,
        style = MaterialTheme.typography.labelLarge,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .then(
                if (border != null) Modifier.border(1.dp, border, CircleShape) else Modifier
            )
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    )
}

@Composable
private fun BookStatus.shelfLabel(): String = when (this) {
    BookStatus.LIBRARY -> stringResource(R.string.home_filter_want_to_read)
    BookStatus.READING -> stringResource(R.string.home_filter_reading)
    BookStatus.FINISHED -> stringResource(R.string.home_filter_finished)
    BookStatus.DID_NOT_FINISH -> stringResource(R.string.home_filter_dnf)
}
