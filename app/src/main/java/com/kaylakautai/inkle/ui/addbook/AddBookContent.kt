package com.kaylakautai.inkle.ui.addbook

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.ui.components.InkleButton
import com.kaylakautai.inkle.ui.components.InkleDropdownMenu
import com.kaylakautai.inkle.ui.components.InkleMenuItem
import com.kaylakautai.inkle.ui.components.InkleOutlinedButton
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
    state.matches.firstOrNull { it.bookId == state.previewMatchId }?.let { match ->
        MatchPreview(
            match = match,
            saving = state.saving,
            onAdd = { onAddMatchToShelf(match.bookId) },
            onOpen = { onOpenMatch(match.bookId) },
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
            if (state.isEditing) {
                Text(
                    text = stringResource(R.string.edit_book_intro),
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else if (!state.checkBeforeSaving) {
                Text(
                    text = stringResource(R.string.add_book_intro),
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else if (state.findingMatches || state.matches.isNotEmpty()) {
                // Two clear parts after a cover scan: books Google found, then the form.
                CoverMatches(state = state, onMatchClick = onMatchClick)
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
                state = state,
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
            // Editing only fixes the details: the status is changed from the book's own page.
            if (!state.isEditing) {
                StatusField(
                    state = state,
                    onStatusChanged = onStatusChanged,
                    onCurrentPageChanged = onCurrentPageChanged,
                    onFinishedYearChanged = onFinishedYearChanged,
                    onFinishedMonthChanged = onFinishedMonthChanged,
                    onFinishedDayChanged = onFinishedDayChanged
                )
            }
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
                text = stringResource(if (state.isEditing) R.string.edit_book_save else R.string.add_book_save),
                enabled = !state.saving,
                onClick = onSaveClick,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** The heading over the form after a cover scan, with the reminder to check what was read. */
@Composable
private fun ScannedFormHeading(title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            color = Ink,
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = stringResource(R.string.add_book_check_hint),
            color = Muted,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/** Books Google Books found for the cover: tapping one is quicker, and has the real details. */
@Composable
private fun CoverMatches(state: AddBookUiState, onMatchClick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.add_book_matches_title),
            color = Ink,
            style = MaterialTheme.typography.titleMedium
        )
        if (state.findingMatches) {
            Text(
                text = stringResource(R.string.add_book_matches_loading),
                color = Muted,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        state.matches.forEach { match ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(CardBackground)
                    .border(1.dp, Cover, MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button) { onMatchClick(match.bookId) }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = match.title,
                    color = Ink,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (match.onShelf) {
                    Text(
                        text = stringResource(R.string.add_book_match_on_shelf),
                        color = Ink,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (match.authors.isNotEmpty()) {
                    Text(
                        text = match.authors,
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (state.matches.isNotEmpty()) {
            Text(
                text = stringResource(R.string.add_book_matches_none),
                color = Muted,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/**
 * A look at a match without leaving the form: its cover, details and description. "Open book"
 * goes to its Details page (where it can be saved); "Not this one" just closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchPreview(
    match: CoverMatch,
    saving: Boolean,
    onAdd: () -> Unit,
    onOpen: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // No half-open state: it opens as tall as its (capped) content, so the buttons at the
        // bottom are on screen instead of below the fold.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                // Keep the buttons clear of the system navigation bar.
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            // The details scroll within a capped height, so the sheet stays compact however long
            // the description is, and the buttons below are always in view.
            MatchPreviewDetails(
                match = match,
                // For starting it as Reading or Finished, which need a page or a date.
                onOpenDetails = onOpen.takeUnless { match.onShelf || saving },
                modifier = Modifier
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState())
            )
            // A clear either/or at the bottom: not this one, or add it.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkleOutlinedButton(
                    text = stringResource(R.string.add_book_preview_dismiss),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                if (match.onShelf) {
                    InkleButton(
                        text = stringResource(R.string.add_book_preview_view),
                        onClick = onOpen,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    InkleButton(
                        text = stringResource(R.string.add_book_preview_add),
                        enabled = !saving,
                        onClick = onAdd,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MatchPreviewDetails(
    match: CoverMatch,
    onOpenDetails: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                modifier = Modifier
                    .width(84.dp)
                    .height(126.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(Cover)
            ) {
                match.imageUrl?.let { url ->
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current).data(url).build(),
                        contentDescription = stringResource(R.string.cont_desc_book_image),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = match.title,
                    color = Ink,
                    style = MaterialTheme.typography.titleLarge
                )
                if (match.authors.isNotEmpty()) {
                    Text(
                        text = match.authors,
                        color = Muted,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                match.pageCount?.let {
                    Text(
                        text = pluralStringResource(R.plurals.add_book_preview_pages, it, it),
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (match.onShelf) {
                    Text(
                        text = stringResource(R.string.add_book_match_on_shelf),
                        color = Ink,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                onOpenDetails?.let { open ->
                    Text(
                        text = stringResource(R.string.add_book_preview_details),
                        color = Ink,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier
                            .clickable(role = Role.Button, onClick = open)
                            .padding(top = 8.dp, bottom = 4.dp)
                    )
                }
            }
        }
        match.description?.let {
            Text(
                text = it,
                color = Ink,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/** What was read off the cover: tap a line to use it as the title or add it as an author. */
@Composable
private fun CoverLines(
    lines: List<String>,
    onUseAsTitle: (String) -> Unit,
    onUseAsAuthor: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        InkleFieldLabel(stringResource(R.string.add_book_cover_lines_title))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            lines.forEach { line ->
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    Text(
                        text = line,
                        color = Ink,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 280.dp)
                            .clip(CircleShape)
                            .background(CardBackground)
                            .border(1.dp, Cover, CircleShape)
                            .clickable(role = Role.Button) { menuOpen = true }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                    InkleDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        InkleMenuItem(
                            text = stringResource(R.string.add_book_use_as_title),
                            onClick = {
                                menuOpen = false
                                onUseAsTitle(line)
                            }
                        )
                        InkleMenuItem(
                            text = stringResource(R.string.add_book_use_as_author),
                            onClick = {
                                menuOpen = false
                                onUseAsAuthor(line)
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Type a name and press Enter: it becomes a pill that can be removed, and the next one can be typed. */
@Composable
private fun AuthorsField(
    state: AddBookUiState,
    onInputChanged: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        InkleTextField(
            value = state.authorInput,
            onValueChange = onInputChanged,
            label = stringResource(R.string.add_book_authors_label),
            placeholder = stringResource(R.string.add_book_authors_hint),
            error = state.authorsError,
            maxLength = TextLimits.AUTHOR_NAME,
            // Next, not Done: Enter adds the name and keeps the keyboard up for the next one.
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(onNext = { onAdd() }),
            trailingIcon = if (state.authorInput.isNotBlank()) {
                {
                    IconButton(onClick = onAdd) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.add_book_add_author)
                        )
                    }
                }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth()
        )
        if (state.authors.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.authors.forEach { name ->
                    AuthorPill(name = name, onRemove = { onRemove(name) })
                }
            }
        }
    }
}

@Composable
private fun AuthorPill(name: String, onRemove: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(CircleShape)
            .background(CardBackground)
            .border(1.dp, Cover, CircleShape)
            .padding(start = 14.dp, end = 4.dp)
    ) {
        Text(
            text = name,
            color = Ink,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 220.dp)
                .padding(vertical = 8.dp)
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.add_book_remove_author, name),
                    onClick = onRemove
                )
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.add_book_remove_author, name),
                tint = Muted,
                modifier = Modifier.size(16.dp)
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
            BookStatus.LIBRARY -> Unit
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
}
