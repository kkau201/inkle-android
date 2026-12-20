package com.kaylakautai.inkle.ui.search

import android.content.res.Configuration
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.ErrorType
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.ui.components.InkleButton
import com.kaylakautai.inkle.ui.components.InkleDropdownMenu
import com.kaylakautai.inkle.ui.components.InkleMenuItem
import com.kaylakautai.inkle.ui.components.InkleOutlinedButton
import com.kaylakautai.inkle.ui.components.InkleTextField
import com.kaylakautai.inkle.ui.components.ShelfSpineShape
import com.kaylakautai.inkle.ui.components.shelfKey
import com.kaylakautai.inkle.ui.components.shelfSwatches
import com.kaylakautai.inkle.ui.session.BorderedCard
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Muted
import com.kaylakautai.inkle.ui.theme.isAppInDarkTheme

@Composable
fun SearchInput(
    currentInput: String,
    keyboardController: SoftwareKeyboardController?,
    onInputChange: (String) -> Unit,
    onDoneClick: () -> Unit,
    onScanClick: () -> Unit,
    onTakeCoverPhotoClick: () -> Unit,
    onPickCoverPhotoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    InkleTextField(
        value = currentInput,
        onValueChange = onInputChange,
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = stringResource(id = R.string.cont_desc_search_icon)
            )
        },
        placeholder = stringResource(R.string.start_searching_here),
        trailingIcon = {
            if (currentInput.isNotEmpty()) {
                IconButton(onClick = { onInputChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.home_search_clear),
                        tint = Muted
                    )
                }
            } else {
                Row {
                    CoverScanButton(
                        onTakePhotoClick = onTakeCoverPhotoClick,
                        onPickPhotoClick = onPickCoverPhotoClick
                    )
                    IconButton(onClick = onScanClick) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = stringResource(R.string.search_scan_barcode)
                        )
                    }
                }
            }
        },
        // The search bar is the one pill-shaped field.
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                keyboardController?.hide()
                onDoneClick()
            }
        ),
        modifier = modifier.fillMaxWidth()
    )
}

/** The camera button: a menu to take a photo of a cover, or pick one already on the phone. */
@Composable
private fun CoverScanButton(onTakePhotoClick: () -> Unit, onPickPhotoClick: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menuOpen = true }) {
            Icon(
                imageVector = Icons.Rounded.CameraAlt,
                contentDescription = stringResource(R.string.search_scan_cover)
            )
        }
        InkleDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            InkleMenuItem(
                text = stringResource(R.string.search_cover_take),
                icon = Icons.Rounded.CameraAlt,
                onClick = {
                    menuOpen = false
                    onTakePhotoClick()
                }
            )
            InkleMenuItem(
                text = stringResource(R.string.search_cover_pick),
                icon = Icons.Rounded.PhotoLibrary,
                onClick = {
                    menuOpen = false
                    onPickPhotoClick()
                }
            )
        }
    }
}

@Composable
fun SearchResultsContent(
    results: SearchResults,
    onBookClick: (String) -> Unit,
    onRetryClick: () -> Unit,
    onAddManuallyClick: () -> Unit,
    modifier: Modifier = Modifier,
    shelfStatuses: Map<String, BookStatus> = emptyMap()
) {
    when (results) {
        SearchResults.Idle -> SearchIdleContent(onAddManuallyClick, modifier)
        SearchResults.Loading -> Box(
            contentAlignment = Alignment.TopCenter,
            modifier = modifier
                .fillMaxSize()
                .padding(top = 48.dp)
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.onBackground)
        }
        is SearchResults.Success -> SearchResults(
            books = results.books,
            onBookClick = onBookClick,
            onAddManuallyClick = onAddManuallyClick,
            modifier = modifier,
            shelfStatuses = shelfStatuses
        )
        is SearchResults.Error -> {
            val error = results.exception as? ErrorType
                ?: ErrorType.UnknownNetworkException(results.exception)
            SearchMessage(stringResource(error.body), modifier) {
                InkleButton(
                    text = stringResource(R.string.error_try_again),
                    onClick = onRetryClick,
                    modifier = Modifier.padding(top = 20.dp)
                )
                // Offline is when a search can't work and adding by hand is the way in.
                InkleOutlinedButton(
                    text = stringResource(R.string.search_add_manually),
                    onClick = onAddManuallyClick,
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .padding(top = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchIdleContent(onAddManuallyClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppTheme.spacing.mdSpacing)
                .padding(bottom = 56.dp)
        ) {
            Image(
                painter = painterResource(
                    if (isAppInDarkTheme()) R.drawable.illustration_browse_shelves_night
                    else R.drawable.illustration_browse_shelves
                ),
                // Decorative: the text below says what to do.
                contentDescription = null,
                modifier = Modifier.width(180.dp)
            )
            Text(
                text = stringResource(R.string.search_idle),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 20.dp)
            )
            Text(
                text = stringResource(R.string.search_idle_body),
                color = Muted,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .padding(top = 8.dp)
            )
            OrDivider(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .padding(top = 20.dp)
            )
            // For a book that isn't in Google Books, or when there's no signal: subtle text button.
            Text(
                text = stringResource(R.string.search_idle_add_manually),
                color = Muted,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onAddManuallyClick)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun OrDivider(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = Muted.copy(alpha = 0.4f))
        Text(
            text = stringResource(R.string.or_divider),
            color = Muted,
            style = MaterialTheme.typography.bodySmall
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = Muted.copy(alpha = 0.4f))
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchIdlePreview() {
    AppTheme {
        SearchIdleContent(
            onAddManuallyClick = {},
            modifier = Modifier.background(MaterialTheme.colorScheme.background)
        )
    }
}

@Composable
private fun SearchMessage(
    text: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {}
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppTheme.spacing.mdSpacing)
                .padding(bottom = 56.dp)
        ) {
            Text(
                text = text,
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            action()
        }
    }
}

@Composable
fun SearchResults(
    books: List<MBook>,
    onBookClick: (String) -> Unit,
    onAddManuallyClick: () -> Unit,
    modifier: Modifier = Modifier,
    shelfStatuses: Map<String, BookStatus> = emptyMap()
) {
    if (books.isEmpty()) {
        NoResultsContent(onAddManuallyClick = onAddManuallyClick, modifier = modifier)
        return
    }

    val cloths = shelfSwatches(books.map { it.shelfKey() }).map { it.cloth }
    LazyColumn(
        contentPadding = PaddingValues(top = 8.dp, bottom = AppTheme.spacing.mdSpacing),
        modifier = modifier.fillMaxSize()
    ) {
        itemsIndexed(books) { index, book ->
            SearchResultRow(
                book = book,
                cloth = cloths[index],
                shelfStatus = book.googleBookId?.let(shelfStatuses::get),
                onClick = { book.googleBookId?.let(onBookClick) }
            )
        }
        item {
            AddManuallyCard(
                onClick = onAddManuallyClick,
                modifier = Modifier.padding(
                    horizontal = AppTheme.spacing.mdSpacing,
                    vertical = 16.dp
                )
            )
        }
    }
}

/** Shown when a search returns no books: a layout optically centered on the screen. */
@Composable
private fun NoResultsContent(
    onAddManuallyClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppTheme.spacing.mdSpacing)
                .padding(bottom = 56.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.blot_searching),
                contentDescription = null,
                modifier = Modifier.width(140.dp)
            )
            Text(
                text = stringResource(R.string.no_results),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp)
            )
            Text(
                text = stringResource(R.string.no_results_body),
                color = Muted,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .padding(top = 8.dp)
            )
            InkleOutlinedButton(
                text = stringResource(R.string.search_add_manually),
                onClick = onAddManuallyClick,
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .padding(top = 20.dp)
            )
        }
    }
}

/** For a book the search didn't find: a card that opens the form to add it by hand. */
@Composable
private fun AddManuallyCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BorderedCard(modifier = modifier, spacing = 4.dp) {
        Text(
            text = stringResource(R.string.search_add_manually_title),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = stringResource(R.string.search_add_manually_body),
            color = Muted,
            style = MaterialTheme.typography.bodyLarge
        )
        InkleOutlinedButton(
            text = stringResource(R.string.search_add_manually),
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
        )
    }
}

@Composable
private fun SearchResultRow(
    book: MBook,
    cloth: Color,
    shelfStatus: BookStatus?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = AppTheme.spacing.mdSpacing, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(14.dp)
                .height(56.dp)
                .clip(ShelfSpineShape)
                .background(cloth)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = book.title.orEmpty(),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val author = book.authors?.filter { it.isNotBlank() }?.joinToString(", ")
            if (!author.isNullOrBlank()) {
                Text(
                    text = author,
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val meta = listOfNotNull(
                book.pubDate?.publishedYear(),
                book.genres?.firstOrNull { it.isNotBlank() }
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (shelfStatus != null) {
                ShelfStatusBadge(
                    status = shelfStatus,
                    cloth = cloth,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ShelfStatusBadge(
    status: BookStatus,
    cloth: Color,
    modifier: Modifier = Modifier
) {
    val label = stringResource(
        when (status) {
            BookStatus.LIBRARY -> R.string.home_filter_want_to_read
            BookStatus.READING -> R.string.home_filter_reading
            BookStatus.FINISHED -> R.string.home_filter_finished
            BookStatus.DID_NOT_FINISH -> R.string.home_filter_dnf
        }
    )
    Row(
        modifier = modifier
            .clip(CircleShape)
            .border(1.dp, Cover, CircleShape)
            .background(CardBackground)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(cloth)
        )
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

private fun String.publishedYear(): String {
    val year = take(4)
    return if (year.length == 4 && year.all { it.isDigit() }) year else this
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun SearchResultsPreview() {
    val books = listOf(
        MBook(
            googleBookId = "gb-1",
            title = "Pride and Prejudice",
            authors = listOf("Jane Austen"),
            pubDate = "1813",
            genres = listOf("Fiction")
        ),
        MBook(
            googleBookId = "gb-2",
            title = "Sense and Sensibility",
            authors = listOf("Jane Austen"),
            pubDate = "1811",
            genres = listOf("Fiction")
        ),
        MBook(
            googleBookId = "gb-3",
            title = "Emma",
            authors = listOf("Jane Austen"),
            pubDate = "1815",
            genres = listOf("Classics")
        )
    )
    AppTheme {
        Column(modifier = Modifier.padding(top = 16.dp)) {
            SearchInput(
                currentInput = "Austen",
                keyboardController = null,
                onInputChange = {},
                onDoneClick = {},
                onScanClick = {},
                onTakeCoverPhotoClick = {},
                onPickCoverPhotoClick = {},
                modifier = Modifier.padding(horizontal = AppTheme.spacing.mdSpacing)
            )
            SearchResults(
                books = books,
                shelfStatuses = mapOf(
                    "gb-1" to BookStatus.READING,
                    "gb-3" to BookStatus.FINISHED
                ),
                onBookClick = {},
                onAddManuallyClick = {},
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
