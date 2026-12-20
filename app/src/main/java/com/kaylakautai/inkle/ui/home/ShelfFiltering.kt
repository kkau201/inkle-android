package com.kaylakautai.inkle.ui.home

import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.ui.details.update.parseFinishedOn
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

internal enum class ShelfFilter {
    All, WantToRead, Reading, Finished, DidNotFinish
}

internal enum class ShelfSort {
    RecentlyRead, Title, Author, HighestRated, Shortest, Longest
}

internal const val TOP_RATED_MIN_RATING = 4.0

/** The year a finished book was completed, preferring the reader's chosen [MBook.finishedOn]. */
internal fun MBook.finishedYear(zone: ZoneId = ZoneId.systemDefault()): Int? {
    finishedOn?.takeIf { it.isNotBlank() }?.let(::parseFinishedOn)?.let { return it.year }
    val timestamp = finishedReading ?: return null
    return Instant.ofEpochSecond(timestamp.seconds).atZone(zone).year
}

/** Distinct years in which the reader has finished books, newest first. */
internal fun finishedYears(
    books: List<MBook>,
    zone: ZoneId = ZoneId.systemDefault()
): List<Int> = books
    .asSequence()
    .filter { it.bookStatus == BookStatus.FINISHED }
    .mapNotNull { it.finishedYear(zone) }
    .distinct()
    .sortedDescending()
    .toList()

/** True when at least one finished book qualifies for the Top rated sub-filter. */
internal fun hasTopRatedFinished(books: List<MBook>): Boolean =
    books.any { it.bookStatus == BookStatus.FINISHED && (it.rating ?: 0.0) >= TOP_RATED_MIN_RATING }

/** True when the shelf has at least one book marked Did not finish. */
internal fun hasDidNotFinish(books: List<MBook>): Boolean =
    books.any { it.bookStatus == BookStatus.DID_NOT_FINISH }

/** Applies status, optional Finished sub-filters, live title/author search, and sort order. */
internal fun filterAndSortShelf(
    books: List<MBook>,
    filter: ShelfFilter,
    sort: ShelfSort = ShelfSort.RecentlyRead,
    query: String = "",
    finishedYear: Int? = null,
    topRatedOnly: Boolean = false,
    zone: ZoneId = ZoneId.systemDefault()
): List<MBook> {
    val byStatus = when (filter) {
        ShelfFilter.All -> books
        ShelfFilter.WantToRead -> books.filter { it.bookStatus == BookStatus.LIBRARY }
        ShelfFilter.Reading -> books.filter { it.bookStatus == BookStatus.READING }
        ShelfFilter.Finished -> books.filter { book ->
            book.bookStatus == BookStatus.FINISHED &&
                (finishedYear == null || book.finishedYear(zone) == finishedYear) &&
                (!topRatedOnly || (book.rating ?: 0.0) >= TOP_RATED_MIN_RATING)
        }
        ShelfFilter.DidNotFinish -> books.filter { it.bookStatus == BookStatus.DID_NOT_FINISH }
    }

    val needle = query.trim()
    val matched = if (needle.isEmpty()) {
        byStatus
    } else {
        byStatus.filter { book ->
            book.title?.contains(needle, ignoreCase = true) == true ||
                book.authors.orEmpty().any { it.contains(needle, ignoreCase = true) }
        }
    }

    return sortShelf(matched, sort)
}

private fun sortShelf(books: List<MBook>, sort: ShelfSort): List<MBook> = when (sort) {
    ShelfSort.RecentlyRead -> books.withIndex()
        .sortedWith(
            compareByDescending<IndexedValue<MBook>> { it.value.bookStatus == BookStatus.READING }
                .thenByDescending { it.value.lastActivitySeconds() != null }
                .thenByDescending { it.value.lastActivitySeconds() ?: Long.MIN_VALUE }
                .thenBy { it.index }
        )
        .map { it.value }

    ShelfSort.Title -> books.withIndex()
        .sortedWith(
            compareBy<IndexedValue<MBook>> { it.value.sortTitle() == null }
                .thenBy { it.value.sortTitle().orEmpty() }
                .thenBy { it.index }
        )
        .map { it.value }

    ShelfSort.Author -> books.withIndex()
        .sortedWith(
            compareBy<IndexedValue<MBook>> { it.value.sortAuthor() == null }
                .thenBy { it.value.sortAuthor().orEmpty() }
                .thenBy { it.value.sortTitle().orEmpty() }
                .thenBy { it.index }
        )
        .map { it.value }

    ShelfSort.HighestRated -> books.withIndex()
        .sortedWith(
            compareByDescending<IndexedValue<MBook>> { it.value.rating != null }
                .thenByDescending { it.value.rating ?: -1.0 }
                .thenBy { it.value.sortTitle().orEmpty() }
                .thenBy { it.index }
        )
        .map { it.value }

    ShelfSort.Shortest -> books.withIndex()
        .sortedWith(
            compareBy<IndexedValue<MBook>> { it.value.validPageCount() == null }
                .thenBy { it.value.validPageCount() ?: Int.MAX_VALUE }
                .thenBy { it.value.sortTitle().orEmpty() }
                .thenBy { it.index }
        )
        .map { it.value }

    ShelfSort.Longest -> books.withIndex()
        .sortedWith(
            compareBy<IndexedValue<MBook>> { it.value.validPageCount() == null }
                .thenByDescending { it.value.validPageCount() ?: Int.MIN_VALUE }
                .thenBy { it.value.sortTitle().orEmpty() }
                .thenBy { it.index }
        )
        .map { it.value }
}

private fun MBook.lastActivitySeconds(): Long? {
    val finished = finishedReading?.seconds
    val started = startedReading?.seconds
    return when {
        finished != null && started != null -> maxOf(finished, started)
        else -> finished ?: started
    }
}

private fun MBook.sortTitle(): String? =
    title?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)

private fun MBook.sortAuthor(): String? =
    authors?.firstOrNull { it.isNotBlank() }?.trim()?.lowercase(Locale.ROOT)

private fun MBook.validPageCount(): Int? = pageCount?.takeIf { it > 0 }
