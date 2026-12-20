package com.kaylakautai.inkle.export

import com.google.firebase.Timestamp
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.ui.details.update.FinishedOn
import com.kaylakautai.inkle.ui.details.update.parseFinishedOn
import com.kaylakautai.inkle.ui.session.shelfId
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * The reader's books and reading sessions as two CSV files, ready to keep or open in a
 * spreadsheet. Built from data already on the device, so nothing is asked of Firestore here.
 */
data class ReadingExport(
    val booksFileName: String,
    val booksCsv: String,
    val sessionsFileName: String,
    val sessionsCsv: String
)

/**
 * Everything saved on [books] and [sessions], with dates in [zone]. The files are named for
 * [today], so exports made on different days don't overwrite each other when saved.
 */
fun buildReadingExport(
    books: List<MBook>,
    sessions: List<MSession>,
    zone: ZoneId,
    today: LocalDate
): ReadingExport = ReadingExport(
    booksFileName = "inkle-books-$today.csv",
    booksCsv = booksCsv(books, zone),
    sessionsFileName = "inkle-sessions-$today.csv",
    sessionsCsv = sessionsCsv(sessions, books, zone)
)

/**
 * A byte-order mark (U+FEFF) at the start of each file. Without it a spreadsheet on some systems
 * reads the file in a legacy encoding and mangles accents in titles and names. Built from its
 * code point so the source file holds no invisible character.
 */
internal val CSV_BOM: String = Char(0xFEFF).toString()

/** Rows end this way in CSV (RFC 4180). */
private const val CSV_LINE_END = "\r\n"

internal val BOOK_COLUMNS = listOf(
    "Title", "Authors", "Status", "Pages", "Current page", "Rating", "Started", "Finished", "Notes", "Google Books ID"
)

internal val SESSION_COLUMNS = listOf("Date", "Title", "Pages read", "Reached page", "Note", "Google Books ID")

/** One row per book, A to Z by title. */
internal fun booksCsv(books: List<MBook>, zone: ZoneId): String = csv(
    header = BOOK_COLUMNS,
    rows = books.sortedBy { it.title.orEmpty().lowercase(Locale.ROOT) }.map { book ->
        listOf(
            book.title,
            book.authors?.filter { it.isNotBlank() }?.joinToString("; "),
            book.bookStatus.exportLabel(),
            book.pageCount?.toString(),
            book.currentPage?.toString(),
            book.rating?.let(::ratingLabel),
            book.startedReading?.toLocalDate(zone)?.toString(),
            book.finishedDate(zone),
            book.notes,
            book.googleBookId
        )
    }
)

/**
 * One row per session, oldest first. A session saved without a title gets its book's, if the
 * book is still on the shelf.
 */
internal fun sessionsCsv(sessions: List<MSession>, books: List<MBook>, zone: ZoneId): String {
    val titles = books.mapNotNull { book -> book.shelfId()?.let { it to book.title } }.toMap()
    return csv(
        header = SESSION_COLUMNS,
        rows = sessions
            // Sessions without a time can't be placed, so they go last.
            .sortedWith(compareBy<MSession> { it.readAt == null }.thenBy { it.readAt })
            .map { session ->
                listOf(
                    session.readAt?.toLocalDate(zone)?.toString() ?: session.readOn?.let(::dayFromReadOn),
                    session.title?.takeIf { it.isNotBlank() } ?: session.googleBookId?.let(titles::get),
                    session.pages?.toString(),
                    session.endPage?.toString(),
                    session.note,
                    session.googleBookId
                )
            }
    )
}

/** A CSV document: a [header] row and the [rows], every field escaped. */
private fun csv(header: List<String>, rows: List<List<String?>>): String = buildString {
    append(CSV_BOM)
    (listOf(header) + rows).forEach { row ->
        append(row.joinToString(",") { csvField(it) })
        append(CSV_LINE_END)
    }
}

/** Characters that make a spreadsheet read a cell as a formula. */
private val FORMULA_STARTS = setOf('=', '+', '-', '@', '\t', '\r')

/**
 * [value] as one CSV field. Quoted when it holds a comma, a quote or a line break (with quotes
 * doubled). One that starts like a formula gets a leading apostrophe, which a spreadsheet takes
 * as "this is text": a book's title or the reader's note could otherwise run as a formula when
 * the file is opened.
 */
internal fun csvField(value: String?): String {
    if (value.isNullOrEmpty()) return ""
    val text = if (value.first() in FORMULA_STARTS) "'$value" else value
    val needsQuotes = text.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
    return if (needsQuotes) "\"${text.replace("\"", "\"\"")}\"" else text
}

/** The status in plain words, fixed (not translated) so the files read the same on any phone. */
private fun BookStatus.exportLabel(): String = when (this) {
    BookStatus.LIBRARY -> "Want to read"
    BookStatus.READING -> "Reading"
    BookStatus.FINISHED -> "Finished"
    BookStatus.DID_NOT_FINISH -> "Did not finish"
}

/** 4 for 4.0, 4.5 as it is. */
private fun ratingLabel(rating: Double): String =
    if (rating % 1.0 == 0.0) rating.toInt().toString() else rating.toString()

/**
 * When the book was finished, as precisely as the reader said: the picked date if there is one
 * (a year or a month alone stays that, not a made-up day), otherwise the date it was marked.
 */
private fun MBook.finishedDate(zone: ZoneId): String? {
    finishedOn?.takeIf { it.isNotBlank() }?.let(::parseFinishedOn)?.let { return it.isoLabel() }
    return finishedReading?.toLocalDate(zone)?.toString()
}

private fun dayFromReadOn(readOn: String): String? = parseFinishedOn(readOn)?.isoLabel()

/** 2026-03-05, 2026-03 or 2026, depending on how much is known. */
private fun FinishedOn.isoLabel(): String = buildString {
    append("%04d".format(Locale.ROOT, year))
    month?.let { append("-%02d".format(Locale.ROOT, it)) }
    if (month != null) day?.let { append("-%02d".format(Locale.ROOT, it)) }
}

private fun Timestamp.toLocalDate(zone: ZoneId): LocalDate =
    Instant.ofEpochSecond(seconds).atZone(zone).toLocalDate()
