package com.kaylakautai.inkle.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.ui.components.PulledBook
import com.kaylakautai.inkle.ui.components.shelfKey
import com.kaylakautai.inkle.ui.components.shelfSwatches
import kotlinx.coroutines.launch

/**
 * The books in the carousel are larger than on the Library shelf: the book is the centerpiece of
 * the Sessions screen and holds its title, author, and reading progress right on the cover.
 */
private val CarouselBookWidth = 268.dp
private val CarouselBookHeight = 404.dp
private val CoverPadding = PaddingValues(horizontal = 24.dp, vertical = 26.dp)
private val CoverProgressBarHeight = 4.dp

/**
 * The books being read, one centred at a time. Swiping, or tapping a book at the side, selects
 * it; tapping the centred book calls [onSelectedBookClick] (the Session screen opens its journal).
 * A selection made elsewhere scrolls it into view.
 */
@Composable
internal fun ReadingCarousel(
    books: List<MBook>,
    sessions: List<MSession>,
    selectedBookId: String?,
    onBookSelected: (String) -> Unit,
    onSelectedBookClick: () -> Unit
) {
    val start = books.indexOfFirst { it.shelfId() == selectedBookId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = start, pageCount = { books.size })
    val scope = rememberCoroutineScope()
    val swatches = shelfSwatches(books.map { it.shelfKey() })
    val openDetailsLabel = stringResource(R.string.session_open_details)
    LaunchedEffect(pagerState, books) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            books.getOrNull(page)?.shelfId()?.let(onBookSelected)
        }
    }
    LaunchedEffect(selectedBookId, books) {
        val index = books.indexOfFirst { it.shelfId() == selectedBookId }
        if (index >= 0 && index != pagerState.currentPage && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(index)
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val side = ((maxWidth - CarouselBookWidth) / 2).coerceAtLeast(0.dp)
        HorizontalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(CarouselBookWidth),
            contentPadding = PaddingValues(horizontal = side),
            pageSpacing = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(CarouselBookHeight + 16.dp)
        ) { page ->
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                val book = books[page]
                val bookSessions = sessions.filter { it.googleBookId == book.shelfId() }
                val place = book.readingPlace(bookSessions)
                val total = book.pageCount?.takeIf { it > 0 }
                PulledBook(
                    book = book,
                    cloth = swatches[page].cloth,
                    width = CarouselBookWidth,
                    height = CarouselBookHeight,
                    contentPadding = CoverPadding,
                    titleStyle = MaterialTheme.typography.headlineLarge,
                    authorStyle = MaterialTheme.typography.bodyLarge,
                    onClickLabel = if (page == pagerState.currentPage) openDetailsLabel else null,
                    footer = { ink -> CoverProgress(place = place, total = total, ink = ink) },
                    onClick = {
                        if (page == pagerState.currentPage) {
                            onSelectedBookClick()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(page) }
                        }
                    }
                )
            }
        }
    }
}

/** Reading progress rendered directly at the bottom of the cover in its ink colour. */
@Composable
private fun CoverProgress(
    place: Int,
    total: Int?,
    ink: Color
) {
    if (total != null) {
        val fraction = (place.toFloat() / total).coerceIn(0f, 1f)
        val percent = fraction * 100f
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.session_progress, percent),
                color = ink,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 24.sp, lineHeight = 28.sp)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CoverProgressBarHeight)
                    .clip(CircleShape)
                    .background(ink.copy(alpha = 0.22f))
            ) {
                if (fraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(CoverProgressBarHeight)
                            .background(ink)
                    )
                }
            }
            Text(
                text = stringResource(R.string.session_progress_of, place, total),
                color = ink.copy(alpha = 0.78f),
                style = MaterialTheme.typography.bodySmall
            )
        }
    } else if (place > 0) {
        Text(
            text = stringResource(R.string.session_on_page, place),
            color = ink.copy(alpha = 0.85f),
            style = MaterialTheme.typography.labelLarge
        )
    }
}
