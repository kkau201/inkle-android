package com.kaylakautai.inkle.ui.recap

import com.google.firebase.Timestamp
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.ui.details.update.parseFinishedOn
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** The most books printed on one receipt; the rest are summed up in a "+ N more" line. */
internal const val MAX_RECEIPT_ITEMS = 15

/** A month ([month] 1 to 12), or a whole year when [month] is null. */
data class RecapPeriod(val year: Int, val month: Int? = null) {
    val isYear: Boolean get() = month == null

    fun previous(): RecapPeriod = when {
        month == null -> RecapPeriod(year - 1)
        month == 1 -> RecapPeriod(year - 1, 12)
        else -> RecapPeriod(year, month - 1)
    }

    fun next(): RecapPeriod = when {
        month == null -> RecapPeriod(year + 1)
        month == 12 -> RecapPeriod(year + 1, 1)
        else -> RecapPeriod(year, month + 1)
    }

    /** Days the period has: the month's, or the year's. */
    val length: Int
        get() = if (month == null) java.time.Year.of(year).length() else YearMonth.of(year, month).lengthOfMonth()
}

/** One finished book, as a line on the receipt. */
data class RecapItem(
    /** Null for a book saved without a title. */
    val title: String?,
    val authors: String?,
    val pages: Int?,
    val rating: Double?
)

data class RecapStats(
    val period: RecapPeriod,
    /** At most [MAX_RECEIPT_ITEMS], in the order they were finished. */
    val items: List<RecapItem>,
    /** Finished books that didn't fit on the receipt. */
    val moreItems: Int,
    val booksFinished: Int,
    /** Pages of the books finished. */
    val pagesFinished: Int,
    /** Pages logged in reading sessions. */
    val pagesLogged: Int,
    val daysRead: Int,
    val longestStreak: Int,
    val averageRating: Double?
) {
    val isEmpty: Boolean get() = booksFinished == 0 && daysRead == 0
}

/**
 * What the reader did in [period]. A book counts by when it was finished: the date they picked
 * if there is one (a year-only date counts for that year but for none of its months), otherwise
 * the finish timestamp. Sessions count by the day they were read, in [zone].
 */
internal fun buildRecap(
    period: RecapPeriod,
    books: List<MBook>,
    sessions: List<MSession>,
    zone: ZoneId
): RecapStats {
    val finished = books
        .filter { it.bookStatus == BookStatus.FINISHED }
        .mapNotNull { book -> book.finishedKey(zone)?.takeIf { period.contains(it) }?.let { it to book } }
        .sortedWith(
            compareBy<Pair<FinishKey, MBook>>({ it.first.year }, { it.first.month ?: 0 }, { it.first.day ?: 0 })
                .thenBy { it.second.title.orEmpty().lowercase() }
        )
        .map { it.second }

    val shown = if (finished.size <= MAX_RECEIPT_ITEMS) finished else finished.topRated(MAX_RECEIPT_ITEMS)

    val days = sessions
        .mapNotNull { session -> session.readAt?.toLocalDate(zone)?.takeIf { period.contains(it) } }
    val readDays = days.toSortedSet()
    val ratings = finished.mapNotNull { it.rating }

    return RecapStats(
        period = period,
        items = shown.map { it.toItem() },
        moreItems = finished.size - shown.size,
        booksFinished = finished.size,
        pagesFinished = finished.sumOf { it.pageCount ?: 0 },
        pagesLogged = sessions.filter { s -> s.readAt?.toLocalDate(zone)?.let(period::contains) == true }
            .sumOf { it.pages ?: 0 },
        daysRead = readDays.size,
        longestStreak = readDays.longestStreak(),
        averageRating = ratings.takeIf { it.isNotEmpty() }?.average()
    )
}

/** The earliest month the reader has anything in, or null when there's nothing at all. */
internal fun earliestActivity(books: List<MBook>, sessions: List<MSession>, zone: ZoneId): YearMonth? {
    val fromBooks = books
        .filter { it.bookStatus == BookStatus.FINISHED }
        .mapNotNull { it.finishedKey(zone) }
        .map { YearMonth.of(it.year, it.month ?: 1) }
    val fromSessions = sessions.mapNotNull { it.readAt?.toLocalDate(zone) }.map { YearMonth.from(it) }
    return (fromBooks + fromSessions).minOrNull()
}

private data class FinishKey(val year: Int, val month: Int?, val day: Int?)

private fun MBook.finishedKey(zone: ZoneId): FinishKey? {
    finishedOn?.takeIf { it.isNotBlank() }?.let(::parseFinishedOn)?.let {
        return FinishKey(it.year, it.month, it.day)
    }
    val date = finishedReading?.toLocalDate(zone) ?: return null
    return FinishKey(date.year, date.monthValue, date.dayOfMonth)
}

private fun RecapPeriod.contains(key: FinishKey): Boolean =
    key.year == year && (month == null || key.month == month)

private fun RecapPeriod.contains(date: LocalDate): Boolean =
    date.year == year && (month == null || date.monthValue == month)

private fun Timestamp.toLocalDate(zone: ZoneId): LocalDate =
    java.time.Instant.ofEpochSecond(seconds).atZone(zone).toLocalDate()

/** The best rated [count] books, keeping their finished order. Unrated books come last. */
private fun List<MBook>.topRated(count: Int): List<MBook> {
    val keep = withIndex()
        .sortedWith(compareByDescending<IndexedValue<MBook>> { it.value.rating ?: -1.0 }.thenBy { it.index })
        .take(count)
        .map { it.index }
        .toSet()
    return filterIndexed { index, _ -> index in keep }
}

private fun MBook.toItem() = RecapItem(
    title = title?.takeIf { it.isNotBlank() },
    authors = authors?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }?.joinToString(", "),
    pages = pageCount,
    rating = rating
)

/** The most days in a row in this sorted set of days. */
private fun Set<LocalDate>.longestStreak(): Int {
    var longest = 0
    var run = 0
    var previous: LocalDate? = null
    for (day in this) {
        run = if (previous != null && previous.plusDays(1) == day) run + 1 else 1
        longest = maxOf(longest, run)
        previous = day
    }
    return longest
}
