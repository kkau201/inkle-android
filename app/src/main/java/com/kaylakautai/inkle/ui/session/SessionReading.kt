package com.kaylakautai.inkle.ui.session

import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.model.StoredSession
import com.kaylakautai.inkle.repo.PageUpdate
import com.kaylakautai.inkle.ui.details.update.FinishedOn
import com.kaylakautai.inkle.model.BookStatus
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/**
 * These books with the one read most recently first, going by when each book's newest session
 * was read. Books with nothing read yet (just started, or sessions saved before their time was
 * kept) come after those, by title, as do books read at exactly the same moment.
 */
internal fun List<MBook>.byLastRead(sessions: List<MSession>): List<MBook> {
    val lastRead = sessions
        .mapNotNull { session -> session.readAt?.let { session.googleBookId to it } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, times) -> times.max() }
    return sortedWith(
        compareBy<MBook> { lastRead[it.shelfId()] == null }
            .thenByDescending { lastRead[it.shelfId()] }
            .thenBy { it.title.orEmpty() }
    )
}

/** The sessions logged for one day: [readOn] is the day as stored, null for none recorded. */
internal data class SessionDay(val readOn: String?, val sessions: List<MSession>)

/**
 * Splits [sessions], already ordered by day, into one group per day so the journal can show
 * each date once. Only neighbours are joined, so the order is never changed.
 */
internal fun sessionsByDay(sessions: List<MSession>): List<SessionDay> {
    val days = mutableListOf<SessionDay>()
    for (session in sessions) {
        val readOn = session.readOn?.takeIf { it.isNotBlank() }
        val last = days.lastOrNull()
        if (last != null && last.readOn == readOn) {
            days[days.lastIndex] = last.copy(sessions = last.sessions + session)
        } else {
            days += SessionDay(readOn, listOf(session))
        }
    }
    return days
}

/**
 * How the reader records progress, as in most reading apps: pages read this sitting, the page
 * they're on now, or how far through they are (for books with a known length).
 */
enum class SessionLogBy { PAGES, REACHED, PERCENT }

/** Why a progress entry can't be saved. */
enum class PagesError {
    /** Nothing (or 0) entered. */
    MISSING,

    /** A page or percentage that isn't past where the reader already is. */
    NOT_AFTER,

    /** More than can be stored, or more than 100%. */
    TOO_MANY
}

/** A progress entry, worked out against where the reader was. */
internal sealed interface ReadingEntry {
    /** [pages] read this sitting, taking the reader to [pageReached]. */
    data class Valid(val pages: Int, val pageReached: Int) : ReadingEntry

    data class Invalid(val error: PagesError) : ReadingEntry
}

/** The most digits each way of recording can need. */
internal fun SessionLogBy.maxDigits(): Int = when (this) {
    SessionLogBy.PAGES -> StoredSession.MAX_PAGES.toString().length
    SessionLogBy.REACHED -> StoredBook.MAX_PAGE.toString().length
    SessionLogBy.PERCENT -> 3
}

/**
 * Turns what was typed into a sitting. [place] is the page the reader was on; [pageCount] is
 * needed for [SessionLogBy.PERCENT]. A book started partway through has its starting page
 * saved on the book (see [readingPlace]), so every entry here is reading done.
 */
internal fun readingEntry(
    by: SessionLogBy,
    input: String,
    place: Int,
    pageCount: Int?
): ReadingEntry {
    val amount = input.toIntOrNull()?.takeIf { it > 0 } ?: return ReadingEntry.Invalid(PagesError.MISSING)
    val reached = when (by) {
        SessionLogBy.PAGES -> {
            if (amount > StoredSession.MAX_PAGES) return ReadingEntry.Invalid(PagesError.TOO_MANY)
            place + amount
        }
        SessionLogBy.REACHED -> amount
        SessionLogBy.PERCENT -> {
            val total = pageCount?.takeIf { it > 0 } ?: return ReadingEntry.Invalid(PagesError.MISSING)
            if (amount > 100) return ReadingEntry.Invalid(PagesError.TOO_MANY)
            (amount * total / 100.0).roundToInt().coerceIn(1, total)
        }
    }
    if (reached > StoredBook.MAX_PAGE) return ReadingEntry.Invalid(PagesError.TOO_MANY)
    val pages = reached - place
    return when {
        pages <= 0 -> ReadingEntry.Invalid(PagesError.NOT_AFTER)
        pages > StoredSession.MAX_PAGES -> ReadingEntry.Invalid(PagesError.TOO_MANY)
        else -> ReadingEntry.Valid(pages = pages, pageReached = reached)
    }
}

/**
 * Where the reader is in the book: the saved page, or for books tracked before pages were
 * saved, the pages logged so far. Nothing for a book they haven't started.
 */
internal fun MBook.readingPlace(sessions: List<MSession>): Int {
    if (bookStatus == BookStatus.LIBRARY) return 0
    currentPage?.takeIf { it > 0 }?.let { return it }
    val bookId = googleBookId ?: id ?: return 0
    return sessions.filter { it.googleBookId == bookId }.sumOf { it.pages ?: 0 }
}

/**
 * How removing [session] moves its book back. Only the session that brought the reader to
 * their current page undoes it (back to where that session began); removing an older one
 * leaves them where they are, as that page is still true. Null when nothing changes.
 */
internal fun MBook.pageAfterRemoving(session: MSession): PageUpdate? {
    val bookId = id ?: return null
    val end = session.endPage ?: return null
    if (end != currentPage) return null
    val start = end - (session.pages ?: 0)
    return PageUpdate(bookId = bookId, page = start.takeIf { it > 0 })
}

/** A percentage through the book for [page], if its length is known. */
internal fun MBook.percentAt(page: Int): Int? {
    val total = pageCount?.takeIf { it > 0 } ?: return null
    return (page * 100 / total).coerceIn(0, 100)
}

/** Still being read, and [place] has reached a known page count. */
internal fun MBook.reachedTheEnd(place: Int): Boolean {
    val total = pageCount?.takeIf { it > 0 } ?: return false
    return bookStatus == BookStatus.READING && place >= total
}

/** The rating the finish form starts from: the book's own if it's 1 to 5 stars, else 0 (none). */
internal fun initialFinishRating(storedRating: Double?): Int {
    return storedRating?.toInt()?.takeIf { it in 1..5 } ?: 0
}

/** Tapping the chosen star again clears the rating, as it's optional. */
internal fun ratingAfterTap(current: Int, tapped: Int): Int = if (tapped == current) 0 else tapped

/**
 * The fields to write when a book is marked finished on [finishedOn]: its finish time and date,
 * its rating (none unless 1 to 5 stars), and its note. The note is only written when it changed
 * from [storedNotes], so an unchanged note isn't rewritten.
 */
internal fun finishUpdates(
    finishedOn: FinishedOn,
    rating: Int,
    noteInput: String,
    storedNotes: String?
): Map<String, Any?> = buildMap {
    put(StoredBook.FINISHED_READING, finishedOn.toTimestamp())
    put(StoredBook.FINISHED_ON, finishedOn.display)
    // No rating chosen clears any old one, as when finishing from the book's Edit screen.
    put(StoredBook.RATING, rating.takeIf { it in 1..5 }?.toDouble())
    val note = noteInput.trim()
    if (note != storedNotes.orEmpty().trim()) put(StoredBook.NOTES, note)
}

/** Returns true if any session in the list was logged on [today]. */
internal fun List<MSession>.hasReadToday(
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault()
): Boolean = any { session ->
    session.readAt?.let {
        Instant.ofEpochSecond(it.seconds).atZone(zone).toLocalDate() == today
    } ?: false
}

/** Status for a single day in the weekly reading row. */
internal data class WeeklyDayStatus(
    val dayOfWeek: DayOfWeek,
    val date: LocalDate,
    val hasRead: Boolean,
    val isToday: Boolean,
    val isFuture: Boolean
)

/** Returns status for each day of the current week containing [today], starting on [firstDayOfWeek]. */
internal fun List<MSession>.weeklyReadingStatus(
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY
): List<WeeklyDayStatus> {
    val readDates = mapNotNull { session ->
        session.readAt?.let { Instant.ofEpochSecond(it.seconds).atZone(zone).toLocalDate() }
    }.toSet()
    return weeklyStatusFor(readDates, today, firstDayOfWeek)
}

/**
 * The same week from just the days something was read, for callers that don't have the sessions
 * (the home screen widget keeps only the days).
 */
internal fun weeklyStatusFor(
    readDates: Set<LocalDate>,
    today: LocalDate,
    firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY
): List<WeeklyDayStatus> {
    val start = today.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
    return (0..6).map { offset ->
        val date = start.plusDays(offset.toLong())
        WeeklyDayStatus(
            dayOfWeek = date.dayOfWeek,
            date = date,
            hasRead = date in readDates,
            isToday = date == today,
            isFuture = date.isAfter(today)
        )
    }
}
