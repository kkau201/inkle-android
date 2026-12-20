package com.kaylakautai.inkle.export

import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.TestData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.util.Locale

/** The two CSV files an export is made of: what's in them, and that they open safely in a spreadsheet. */
class ReadingExportTest {

    private val zone = ZoneId.systemDefault()

    /** The rows of [csv] below the header, for files with no line breaks inside a field. */
    private fun rows(csv: String): List<String> =
        csv.removePrefix(CSV_BOM).split("\r\n").filter { it.isNotEmpty() }.drop(1)

    private fun header(csv: String): String = csv.removePrefix(CSV_BOM).substringBefore("\r\n")

    // region One field

    @Test
    fun field_plainText_isLeftAlone() {
        assertEquals("Persuasion", csvField("Persuasion"))
    }

    @Test
    fun field_nothing_isEmpty() {
        assertEquals("", csvField(null))
        assertEquals("", csvField(""))
    }

    @Test
    fun field_withACommaOrLineBreak_isQuoted() {
        assertEquals("\"Pride, and Prejudice\"", csvField("Pride, and Prejudice"))
        assertEquals("\"line one\nline two\"", csvField("line one\nline two"))
    }

    @Test
    fun field_quotesAreDoubled() {
        assertEquals("\"She said \"\"yes\"\"\"", csvField("She said \"yes\""))
    }

    @Test
    fun field_startingLikeAFormula_isMadeText() {
        // A spreadsheet would run these when the file is opened.
        listOf("=1+1", "+1", "-1", "@SUM(A1)", "\t=1").forEach { formula ->
            assertEquals("'$formula", csvField(formula))
        }
        assertEquals("\"'${'\r'}=1\"", csvField("\r=1"))
    }

    @Test
    fun field_aFormulaStartAndACommaTogether_isBothFixed() {
        assertEquals("\"'=A1,B1\"", csvField("=A1,B1"))
    }

    @Test
    fun field_aDashInTheMiddle_isLeftAlone() {
        assertEquals("Spider-Man", csvField("Spider-Man"))
    }

    // endregion

    // region Books

    private fun book(
        title: String = "Persuasion",
        authors: List<String>? = listOf("Jane Austen"),
        started: Boolean = false,
        finishedOn: String? = null,
        finished: Boolean = false
    ) = MBook(
        id = "doc-$title",
        googleBookId = "gb-$title",
        title = title,
        authors = authors,
        startedReading = FakeClock.timestampAt(2026, Month.MARCH, 1).takeIf { started || finished },
        finishedReading = FakeClock.timestampAt(2026, Month.MARCH, 20).takeIf { finished },
        finishedOn = finishedOn
    )

    @Test
    fun books_startWithTheBomAndHeader_andEndRowsWithCrLf() {
        val csv = booksCsv(listOf(book()), zone)

        assertTrue(csv.startsWith(CSV_BOM))
        assertEquals(0xFEFF, CSV_BOM.single().code)
        assertEquals(BOOK_COLUMNS.joinToString(","), header(csv))
        assertTrue(csv.endsWith("\r\n"))
    }

    @Test
    fun books_noBooks_isJustTheHeader() {
        assertTrue(rows(booksCsv(emptyList(), zone)).isEmpty())
    }

    @Test
    fun books_aBookIsOneRowOfItsDetails() {
        val saved = book(started = true).copy(pageCount = 250, currentPage = 120, rating = null, notes = "Lovely.")

        val row = rows(booksCsv(listOf(saved), zone)).single()

        assertEquals("Persuasion,Jane Austen,Reading,250,120,,2026-03-01,,Lovely.,gb-Persuasion", row)
    }

    @Test
    fun books_didNotFinishExportsStatusLabelAndKeepsProgress() {
        val dnf = book(started = true).copy(pageCount = 400, currentPage = 95, didNotFinish = true)

        val row = rows(booksCsv(listOf(dnf), zone)).single()

        assertEquals("Persuasion,Jane Austen,Did not finish,400,95,,2026-03-01,,,gb-Persuasion", row)
    }

    @Test
    fun books_statusIsInPlainWords() {
        val csv = booksCsv(
            listOf(book("A"), book("B", started = true), book("C", finished = true)),
            zone
        )

        val statuses = rows(csv).map { it.split(",")[2] }

        assertEquals(listOf("Want to read", "Reading", "Finished"), statuses)
    }

    @Test
    fun books_severalAuthors_areJoinedWithSemicolons() {
        val row = rows(booksCsv(listOf(book(authors = listOf("A One", "B Two"))), zone)).single()

        assertTrue(row.startsWith("Persuasion,A One; B Two,"))
    }

    @Test
    fun books_ratingLosesItsPointZero_onlyWhenWhole() {
        val whole = rows(booksCsv(listOf(book().copy(rating = 4.0)), zone)).single().split(",")[5]
        val half = rows(booksCsv(listOf(book().copy(rating = 4.5)), zone)).single().split(",")[5]

        assertEquals("4", whole)
        assertEquals("4.5", half)
    }

    @Test
    fun books_aPickedFinishDate_keepsHowMuchTheReaderSaid() {
        fun finishedColumn(finishedOn: String) =
            rows(booksCsv(listOf(book(finished = true, finishedOn = finishedOn)), zone)).single().split(",")[7]

        assertEquals("2024-03-05", finishedColumn("05/03/2024"))
        assertEquals("2024-03", finishedColumn("03/2024"))
        // A year alone isn't turned into a made-up day.
        assertEquals("2024", finishedColumn("2024"))
    }

    @Test
    fun books_aPickedFinishDate_usesAsciiDigitsInAnyLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            val finished = rows(booksCsv(listOf(book(finished = true, finishedOn = "05/03/2024")), zone))
                .single()
                .split(",")[7]
            assertEquals("2024-03-05", finished)
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun books_withNoPickedDate_theFinishedDateIsWhenItWasMarked() {
        val row = rows(booksCsv(listOf(book(finished = true)), zone)).single().split(",")

        assertEquals("2026-03-20", row[7])
    }

    @Test
    fun books_aNoteWithALineBreakOrComma_staysOneField() {
        val csv = booksCsv(listOf(book().copy(notes = "Loved it, truly.\nSecond line.")), zone)

        assertTrue(csv.contains("\"Loved it, truly.\nSecond line.\""))
    }

    @Test
    fun books_aTitleThatLooksLikeAFormula_isMadeText() {
        val row = rows(booksCsv(listOf(book(title = "=HYPERLINK(\"x\")")), zone)).single()

        assertTrue(row.startsWith("\"'=HYPERLINK(\"\"x\"\")\","))
    }

    @Test
    fun books_areAToZByTitle_whateverTheCase() {
        val csv = booksCsv(listOf(book("banana"), book("Apple"), book("cherry")), zone)

        assertEquals(listOf("Apple", "banana", "cherry"), rows(csv).map { it.substringBefore(",") })
    }

    @Test
    fun books_aBookAddedByHand_keepsItsManualId() {
        val manual = book("Mine").copy(googleBookId = "manual:abc-123")

        assertTrue(rows(booksCsv(listOf(manual), zone)).single().endsWith(",manual:abc-123"))
    }

    // endregion

    // region Sessions

    private fun session(day: Int, pages: Int? = 10, note: String? = null, title: String? = "Persuasion") = MSession(
        googleBookId = "gb-Persuasion",
        title = title,
        pages = pages,
        endPage = 100,
        note = note,
        readAt = FakeClock.timestampAt(2026, Month.MARCH, day)
    )

    @Test
    fun sessions_startWithTheBomAndHeader() {
        val csv = sessionsCsv(emptyList(), emptyList(), zone)

        assertTrue(csv.startsWith(CSV_BOM))
        assertEquals(SESSION_COLUMNS.joinToString(","), header(csv))
        assertTrue(rows(csv).isEmpty())
    }

    @Test
    fun sessions_aSessionIsOneRow() {
        val row = rows(sessionsCsv(listOf(session(5, pages = 12, note = "Chapter 3")), emptyList(), zone)).single()

        assertEquals("2026-03-05,Persuasion,12,100,Chapter 3,gb-Persuasion", row)
    }

    @Test
    fun sessions_areOldestFirst_whateverOrderTheyAreGivenIn() {
        val csv = sessionsCsv(listOf(session(9), session(2), session(5)), emptyList(), zone)

        assertEquals(listOf("2026-03-02", "2026-03-05", "2026-03-09"), rows(csv).map { it.substringBefore(",") })
    }

    @Test
    fun sessions_withoutATime_useTheDayTheReaderPicked_andComeLast() {
        val untimed = MSession(googleBookId = "gb-x", title = "Old", readOn = "03/01/2024", readAt = null)

        val csv = sessionsCsv(listOf(untimed, session(5)), emptyList(), zone)

        assertEquals(listOf("2026-03-05", "2024-01-03"), rows(csv).map { it.substringBefore(",") })
    }

    @Test
    fun sessions_withoutATitle_takeTheirBooks() {
        val untitled = session(5, title = null)
        val books = listOf(book("Persuasion"))

        val row = rows(sessionsCsv(listOf(untitled), books, zone)).single()

        assertEquals("2026-03-05,Persuasion,10,100,,gb-Persuasion", row)
    }

    @Test
    fun sessions_ofABookNoLongerOnTheShelf_stillExport() {
        val row = rows(sessionsCsv(listOf(session(5, title = null)), emptyList(), zone)).single()

        assertEquals("2026-03-05,,10,100,,gb-Persuasion", row)
    }

    @Test
    fun sessions_withoutABookId_doesNotMatchAnIdlessBook() {
        val idlessBook = MBook(id = null, googleBookId = null, title = "Wrong Book")
        val idlessSession = session(5, title = null).copy(googleBookId = null)

        val row = rows(sessionsCsv(listOf(idlessSession), listOf(idlessBook), zone)).single()

        assertEquals("2026-03-05,,10,100,,", row)
    }

    @Test
    fun sessions_aNoteWithALineBreak_staysOneField() {
        val csv = sessionsCsv(listOf(session(5, note = "line one\nline two")), emptyList(), zone)

        assertTrue(csv.contains("\"line one\nline two\""))
    }

    // endregion

    // region The whole export

    @Test
    fun export_filesAreNamedForTheDay() {
        val export = buildReadingExport(emptyList(), emptyList(), zone, LocalDate.of(2026, 12, 20))

        assertEquals("inkle-books-2026-12-20.csv", export.booksFileName)
        assertEquals("inkle-sessions-2026-12-20.csv", export.sessionsFileName)
    }

    @Test
    fun export_holdsEverythingSaved() {
        // Books with real dates, as saved ones have (the shared reading and finished fixtures use mocks).
        val saved = listOf(TestData.libraryBook, TestData.datedFinishedBook)

        val export = buildReadingExport(
            books = saved,
            sessions = listOf(TestData.session),
            zone = zone,
            today = LocalDate.of(2026, 12, 20)
        )

        assertEquals(saved.size, rows(export.booksCsv).size)
        assertEquals(1, rows(export.sessionsCsv).size)
        assertTrue(export.booksCsv.contains("2025-03-05"))
    }

    // endregion
}
