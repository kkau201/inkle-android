package com.kaylakautai.inkle.model

import com.google.firebase.Timestamp
import com.kaylakautai.inkle.testing.TestData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What gets written to Firestore. These maps must satisfy firestore.rules, so blank and
 * out-of-range values are left out rather than stored.
 */
class StoredDocumentsTest {

    private val started = Timestamp(1_700_000_000L, 0)
    private val finished = Timestamp(1_710_000_000L, 0)

    @Test
    fun book_fullyFilled_storesEachFieldUnderItsStoredName() {
        val book = MBook(
            googleBookId = "gb-emma",
            userId = TestData.UID,
            title = "Emma",
            authors = listOf("Jane Austen"),
            pageCount = 474,
            currentPage = 120,
            notes = "Lovely",
            rating = 4.5,
            startedReading = started,
            finishedReading = finished,
            finishedOn = "2020"
        )

        assertEquals(
            mapOf(
                StoredBook.GOOGLE_BOOK_ID to "gb-emma",
                StoredBook.USER_ID to TestData.UID,
                StoredBook.TITLE to "Emma",
                StoredBook.AUTHORS to listOf("Jane Austen"),
                StoredBook.PAGE_COUNT to 474,
                StoredBook.CURRENT_PAGE to 120,
                StoredBook.NOTES to "Lovely",
                StoredBook.RATING to 4.5,
                StoredBook.STARTED_READING to started,
                StoredBook.FINISHED_READING to finished,
                StoredBook.FINISHED_ON to "2020"
            ),
            book.toStoredDocument()
        )
    }

    @Test
    fun book_blankAndZeroValues_areLeftOut() {
        val book = MBook(
            userId = TestData.UID,
            title = "   ",
            authors = listOf(" ", ""),
            pageCount = 0,
            currentPage = 0,
            notes = "",
            rating = 0.0,
            finishedOn = " "
        )

        assertEquals(mapOf(StoredBook.USER_ID to TestData.UID), book.toStoredDocument())
    }

    @Test
    fun book_authors_areTrimmed_blankOnesDropped_andCappedAtTheRulesLimit() {
        val authors = listOf("  Ann  ", "   ", "Ben") + (1..10).map { "Author $it" }
        val book = MBook(userId = TestData.UID, authors = authors)

        val stored = book.toStoredDocument()[StoredBook.AUTHORS]

        assertEquals(listOf("Ann", "Ben") + (1..8).map { "Author $it" }, stored)
    }

    @Test
    fun book_title_isCutToTheRulesLimit() {
        val stored = MBook(userId = TestData.UID, title = "t".repeat(TextLimits.TITLE + 50))
            .toStoredDocument()[StoredBook.TITLE] as String

        assertEquals(TextLimits.TITLE, stored.length)
    }

    @Test
    fun book_title_atTheLimit_isKeptWhole() {
        val title = "t".repeat(TextLimits.TITLE)

        assertEquals(title, MBook(userId = TestData.UID, title = title).toStoredDocument()[StoredBook.TITLE])
    }

    @Test
    fun book_title_cutNeverEndsOnHalfAnEmoji() {
        val title = "t".repeat(TextLimits.TITLE - 1) + "😀"

        val stored = MBook(userId = TestData.UID, title = title).toStoredDocument()[StoredBook.TITLE] as String

        assertEquals(TextLimits.TITLE - 1, stored.length)
    }

    @Test
    fun book_authorNames_areCutToTheRulesLimit() {
        val long = "a".repeat(TextLimits.AUTHOR_NAME + 30)
        val atLimit = "b".repeat(TextLimits.AUTHOR_NAME)

        val stored = MBook(userId = TestData.UID, authors = listOf(long, atLimit, "Ann"))
            .toStoredDocument()[StoredBook.AUTHORS]

        assertEquals(listOf("a".repeat(TextLimits.AUTHOR_NAME), atLimit, "Ann"), stored)
    }

    @Test
    fun manualBook_hasTheSameShapeAndLimitsAsAGoogleBook() {
        val id = newManualBookId()
        val book = MBook(
            googleBookId = id,
            userId = TestData.UID,
            title = "t".repeat(TextLimits.TITLE + 5),
            authors = listOf("a".repeat(TextLimits.AUTHOR_NAME + 1)) + (1..10).map { "Author $it" },
            pageCount = 412,
            currentPage = 40,
            startedReading = started
        )

        val doc = book.toStoredDocument()

        assertEquals(
            setOf(
                StoredBook.GOOGLE_BOOK_ID,
                StoredBook.USER_ID,
                StoredBook.TITLE,
                StoredBook.AUTHORS,
                StoredBook.PAGE_COUNT,
                StoredBook.CURRENT_PAGE,
                StoredBook.STARTED_READING
            ),
            doc.keys
        )
        assertTrue(doc.keys.all { it in StoredBook.fields })
        assertEquals(id, doc[StoredBook.GOOGLE_BOOK_ID])
        assertTrue(id.length <= 100)
        assertEquals(TextLimits.TITLE, (doc[StoredBook.TITLE] as String).length)
        val authors = doc[StoredBook.AUTHORS] as List<*>
        assertEquals(StoredBook.MAX_AUTHORS, authors.size)
        assertEquals(TextLimits.AUTHOR_NAME, (authors.first() as String).length)
    }

    @Test
    fun session_title_isCutToTheRulesLimit() {
        val stored = MSession(userId = TestData.UID, title = "t".repeat(TextLimits.TITLE + 50))
            .toStoredDocument()[StoredSession.TITLE] as String

        assertEquals(TextLimits.TITLE, stored.length)
    }

    @Test
    fun book_ratingOutsideOneToFive_isNotStored() {
        assertFalse(MBook(userId = TestData.UID, rating = 0.5).toStoredDocument().containsKey(StoredBook.RATING))
        assertFalse(MBook(userId = TestData.UID, rating = 5.5).toStoredDocument().containsKey(StoredBook.RATING))
    }

    @Test
    fun book_ratingAtTheEdgesOfTheScale_isStored() {
        assertEquals(1.0, MBook(userId = TestData.UID, rating = 1.0).toStoredDocument()[StoredBook.RATING])
        assertEquals(5.0, MBook(userId = TestData.UID, rating = 5.0).toStoredDocument()[StoredBook.RATING])
    }

    @Test
    fun session_fullyFilled_storesEachFieldUnderItsStoredName_andNotTheDocumentId() {
        val session = MSession(
            id = "session-1",
            userId = TestData.UID,
            googleBookId = "gb-emma",
            title = "Emma",
            pages = 12,
            endPage = 130,
            note = "Nice",
            readOn = "2024-03-01",
            readAt = started
        )

        assertEquals(
            mapOf(
                StoredSession.USER_ID to TestData.UID,
                StoredSession.GOOGLE_BOOK_ID to "gb-emma",
                StoredSession.TITLE to "Emma",
                StoredSession.PAGES to 12,
                StoredSession.END_PAGE to 130,
                StoredSession.NOTE to "Nice",
                StoredSession.READ_ON to "2024-03-01",
                StoredSession.READ_AT to started
            ),
            session.toStoredDocument()
        )
    }

    @Test
    fun session_blankAndZeroValues_areLeftOut() {
        val session = MSession(
            userId = TestData.UID,
            googleBookId = " ",
            title = "",
            pages = 0,
            endPage = 0,
            note = " ",
            readOn = ""
        )

        assertEquals(mapOf(StoredSession.USER_ID to TestData.UID), session.toStoredDocument())
    }
}
