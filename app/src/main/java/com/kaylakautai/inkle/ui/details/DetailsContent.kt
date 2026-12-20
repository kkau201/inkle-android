package com.kaylakautai.inkle.ui.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.Timestamp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.ui.components.BookTags
import com.kaylakautai.inkle.ui.components.InkleButton
import com.kaylakautai.inkle.ui.components.OutlineStar
import com.kaylakautai.inkle.ui.components.shelfKey
import com.kaylakautai.inkle.ui.components.shelfSwatches
import com.kaylakautai.inkle.ui.components.tags
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Muted
import com.kaylakautai.inkle.utils.fromHtmlToSpanned
import com.kaylakautai.inkle.utils.toAnnotatedString

private val CoverShape = RoundedCornerShape(6.dp)
private val ShelfCardShape = RoundedCornerShape(20.dp)
private val CalloutShape = RoundedCornerShape(14.dp)

/** Offline: the shelf copy has no description, tags or cover, and says so. */
@PreviewLightDark
@Composable
private fun DetailsShelfCopyPreview() {
    val shelfCopy = MBook(
        id = "preview",
        googleBookId = "gb-preview",
        title = "A Room of One's Own",
        authors = listOf("Virginia Woolf"),
        pageCount = 160,
        currentPage = 64,
        notes = "Re-reading for book club.",
        startedReading = Timestamp.now()
    )
    AppTheme {
        DetailsScreenContent(
            book = shelfCopy,
            savedBook = shelfCopy,
            readingPlace = 64,
            onStatusClick = {},
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
            showingShelfCopy = true
        )
    }
}

@Composable
fun DetailsScreenContent(
    book: MBook,
    savedBook: MBook?,
    onStatusClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLogSessionClick: () -> Unit = {},
    onOpenJournalClick: () -> Unit = {},
    showingShelfCopy: Boolean = false,
    readingPlace: Int = 0,
    sessionCount: Int = 0,
    finishedDateLabel: String? = null
) {
    val cloth = shelfSwatches(listOf(book.shelfKey())).first().cloth
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppTheme.spacing.mdSpacing)
            .padding(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            BookHeading(book = book, cloth = cloth)
            BookTags(tags = book.tags())
            if (showingShelfCopy) ShelfCopyCallout()
        }
        savedBook?.let { shelf ->
            YourShelfCard(
                book = shelf,
                cloth = cloth,
                pageCount = shelf.pageCount?.takeIf { it > 0 } ?: book.pageCount?.takeIf { it > 0 },
                place = readingPlace,
                sessionCount = sessionCount,
                finishedDate = finishedDateLabel,
                onStatusClick = onStatusClick,
                onLogSessionClick = onLogSessionClick,
                onOpenJournalClick = onOpenJournalClick
            )
        }
        book.description?.takeIf { it.isNotBlank() }?.let { description ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.details_about),
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = description.fromHtmlToSpanned().toAnnotatedString(),
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}

/**
 * Says the screen is showing the user's saved copy (Google Books couldn't be reached). Styled
 * as a callout, so it isn't mistaken for the book's own text.
 */
@Composable
private fun ShelfCopyCallout(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CalloutShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(16.dp)
            // Read as one message.
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Outlined.CloudOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp)
        )
        Column(
            modifier = Modifier.padding(start = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = stringResource(R.string.details_shelf_copy_title),
                color = MaterialTheme.colorScheme.onSurface,
                // App UI's sans label style, not the book's italic serif, so it reads as a
                // message from the app rather than part of the book.
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = stringResource(R.string.details_shelf_copy_body),
                // Not Muted: too faint on this background.
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun BookHeading(
    book: MBook,
    cloth: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        BookCover(book = book, cloth = cloth)
        Column(
            modifier = Modifier.padding(start = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = book.title.orEmpty(),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.headlineSmall
            )
            val author = book.authors?.filter { it.isNotBlank() }?.joinToString(", ")
            if (!author.isNullOrBlank()) {
                Text(
                    text = author,
                    color = Muted,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            val meta = bookMeta(book)
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun YourShelfCard(
    book: MBook,
    cloth: Color,
    pageCount: Int?,
    place: Int,
    sessionCount: Int,
    finishedDate: String?,
    onStatusClick: () -> Unit,
    onLogSessionClick: () -> Unit,
    onOpenJournalClick: () -> Unit
) {
    val status = book.bookStatus
    val rating = book.shelfRating()
    val notes = book.notes?.takeIf { it.isNotBlank() }
    val dateLabel = finishedDate?.takeIf { status == BookStatus.FINISHED && it.isNotBlank() }
    val showProgress = status == BookStatus.READING || (status == BookStatus.DID_NOT_FINISH && place > 0)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShelfCardShape)
            .border(1.dp, Cover, ShelfCardShape)
            .background(CardBackground)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    status = status,
                    cloth = cloth,
                    onClick = onStatusClick
                )
                when {
                    rating != null -> ShelfStars(rating = rating)
                    dateLabel != null -> Text(
                        text = dateLabel,
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (rating != null && dateLabel != null) {
                Text(
                    text = dateLabel,
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
        if (showProgress) {
            ShelfProgress(place = place, total = pageCount)
        }
        if (notes != null) {
            ShelfNote(note = notes, cloth = cloth)
        }
        if (sessionCount > 0) {
            HorizontalDivider(color = Cover.copy(alpha = 0.6f))
            ShelfJournalRow(
                sessionCount = sessionCount,
                onClick = onOpenJournalClick
            )
        }
        if (status == BookStatus.READING) {
            InkleButton(
                text = stringResource(R.string.session_log),
                onClick = onLogSessionClick,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ShelfJournalRow(
    sessionCount: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.AutoStories,
            contentDescription = null,
            tint = Muted,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = stringResource(R.string.details_reading_journal),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = pluralStringResource(R.plurals.details_journal_sessions, sessionCount, sessionCount),
            color = Muted,
            style = MaterialTheme.typography.bodySmall
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Muted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun StatusPill(
    status: BookStatus,
    cloth: Color,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(CircleShape)
            .border(1.dp, Cover, CircleShape)
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                onClickLabel = stringResource(R.string.details_update_status),
                onClick = onClick
            )
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(cloth)
        )
        Text(
            text = status.shelfLabel(),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.labelLarge
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = Muted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ShelfStars(rating: Int) {
    val starColor = MaterialTheme.colorScheme.onBackground
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (star in 1..5) {
            val description = stringResource(R.string.cont_desc_star_number, star)
            OutlineStar(
                color = if (star <= rating) starColor else starColor.copy(alpha = 0.28f),
                filled = star <= rating,
                size = 24.dp,
                modifier = Modifier.semantics { contentDescription = description }
            )
        }
    }
}

@Composable
private fun ShelfProgress(place: Int, total: Int?) {
    if (total != null) {
        val fraction = (place.toFloat() / total).coerceIn(0f, 1f)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = stringResource(R.string.session_progress, fraction * 100f),
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, lineHeight = 24.sp)
                )
                Text(
                    text = stringResource(R.string.session_progress_of, place, total),
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Cover)
            ) {
                if (fraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(4.dp)
                            .background(MaterialTheme.colorScheme.onBackground)
                    )
                }
            }
        }
    } else {
        Text(
            text = if (place > 0) {
                stringResource(R.string.session_on_page, place)
            } else {
                stringResource(R.string.session_progress, 0f)
            },
            color = Muted,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun ShelfNote(note: String, cloth: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(cloth)
        )
        Text(
            text = note,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun YourShelfCardStatesPreview() {
    val started = Timestamp(1_735_689_600, 0)
    val finished = Timestamp(1_740_000_000, 0)
    AppTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            YourShelfCard(
                book = MBook(
                    id = "1",
                    title = "A Room of One's Own",
                    pageCount = 160,
                    currentPage = 64,
                    notes = "Re-reading for book club.",
                    startedReading = started
                ),
                cloth = Color(0xFFEF8E24),
                pageCount = 160,
                place = 64,
                sessionCount = 3,
                finishedDate = null,
                onStatusClick = {},
                onLogSessionClick = {},
                onOpenJournalClick = {}
            )
            YourShelfCard(
                book = MBook(
                    id = "2",
                    title = "Piranesi",
                    pageCount = 245,
                    rating = 5.0,
                    notes = "Unforgettable atmosphere from the very first hall.",
                    startedReading = started,
                    finishedReading = finished,
                    finishedOn = "14/03/2026"
                ),
                cloth = Color(0xFFCFA5D6),
                pageCount = 245,
                place = 245,
                sessionCount = 5,
                finishedDate = "14 March 2026",
                onStatusClick = {},
                onLogSessionClick = {},
                onOpenJournalClick = {}
            )
            YourShelfCard(
                book = MBook(
                    id = "3",
                    title = "Infinite Jest",
                    pageCount = 1079,
                    currentPage = 140,
                    startedReading = started,
                    didNotFinish = true
                ),
                cloth = Color(0xFF5D8146),
                pageCount = 1079,
                place = 140,
                sessionCount = 2,
                finishedDate = null,
                onStatusClick = {},
                onLogSessionClick = {},
                onOpenJournalClick = {}
            )
            YourShelfCard(
                book = MBook(id = "4", title = "Dune"),
                cloth = Color(0xFF5E96CE),
                pageCount = 688,
                place = 0,
                sessionCount = 0,
                finishedDate = null,
                onStatusClick = {},
                onLogSessionClick = {},
                onOpenJournalClick = {}
            )
        }
    }
}

@Composable
private fun bookMeta(book: MBook): String {
    return listOfNotNull(
        book.pubDate?.publishedYear(),
        book.pageCount?.takeIf { it > 0 }?.let { stringResource(R.string.home_pages, it) }
    ).joinToString(" · ")
}

@Composable
private fun BookCover(
    book: MBook,
    cloth: Color
) {
    Box(
        modifier = Modifier
            .width(112.dp)
            .height(168.dp)
            .shadow(
                elevation = 6.dp,
                shape = CoverShape,
                ambientColor = Color(0x221C1917),
                spotColor = Color(0x331C1917)
            )
            .clip(CoverShape)
            .background(cloth)
    ) {
        val imageUrl = book.imgUrl?.takeIf { it.isNotBlank() } ?: return
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(imageUrl).build(),
            contentDescription = stringResource(R.string.cont_desc_book_image),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

private fun MBook.shelfRating(): Int? {
    val value = rating ?: return null
    val stars = value.toInt()
    if (stars !in 1..5 || value != stars.toDouble()) return null
    return stars
}

private fun String.publishedYear(): String {
    val year = take(4)
    return if (year.length == 4 && year.all { it.isDigit() }) year else this
}

@Composable
private fun BookStatus.shelfLabel(): String = when (this) {
    BookStatus.LIBRARY -> stringResource(R.string.home_filter_want_to_read)
    BookStatus.READING -> stringResource(R.string.home_filter_reading)
    BookStatus.FINISHED -> stringResource(R.string.home_filter_finished)
    BookStatus.DID_NOT_FINISH -> stringResource(R.string.home_filter_dnf)
}
