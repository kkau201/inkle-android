package com.kaylakautai.inkle.ui.home

import com.google.firebase.Timestamp
import com.kaylakautai.inkle.model.MBook
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfFilteringTest {

    private val utc = ZoneOffset.UTC

    private fun ts(iso: String): Timestamp {
        val instant = Instant.parse(iso)
        return Timestamp(instant.epochSecond, instant.nano)
    }

    private val wantToRead = MBook(
        id = "1",
        title = "Dune",
        authors = listOf("Frank Herbert"),
        pageCount = 688
    )

    private val reading = MBook(
        id = "2",
        title = "Piranesi",
        authors = listOf("Susanna Clarke"),
        pageCount = 245,
        startedReading = ts("2026-04-10T12:00:00Z")
    )

    private val finished2026FiveStar = MBook(
        id = "3",
        title = "Circe",
        authors = listOf("Madeline Miller"),
        pageCount = 393,
        rating = 5.0,
        startedReading = ts("2026-01-01T12:00:00Z"),
        finishedReading = ts("2026-02-01T12:00:00Z"),
        finishedOn = "01/02/2026"
    )

    private val finished2025FourStar = MBook(
        id = "4",
        title = "A Wizard of Earthsea",
        authors = listOf("Ursula K. Le Guin"),
        pageCount = 183,
        rating = 4.0,
        startedReading = ts("2025-11-01T12:00:00Z"),
        finishedReading = ts("2025-11-15T12:00:00Z"),
        finishedOn = "2025"
    )

    private val finished2025LowRating = MBook(
        id = "5",
        title = "Blindness",
        authors = listOf("José Saramago"),
        pageCount = null,
        rating = 3.0,
        startedReading = ts("2025-05-01T12:00:00Z"),
        finishedReading = ts("2025-05-20T12:00:00Z")
    )

    private val allBooks = listOf(
        wantToRead,
        reading,
        finished2026FiveStar,
        finished2025FourStar,
        finished2025LowRating
    )

    @Test
    fun finishedYear_prefersFinishedOnOverTimestamp() {
        val book = MBook(
            id = "x",
            startedReading = ts("2026-01-01T00:00:00Z"),
            finishedReading = ts("2026-01-02T00:00:00Z"),
            finishedOn = "2023"
        )
        assertEquals(2023, book.finishedYear(utc))
    }

    @Test
    fun finishedYear_fallsBackToFinishedReadingTimestamp() {
        assertEquals(2025, finished2025LowRating.finishedYear(utc))
        assertNull(wantToRead.finishedYear(utc))
    }

    @Test
    fun finishedYears_returnsDistinctYearsNewestFirst() {
        assertEquals(listOf(2026, 2025), finishedYears(allBooks, utc))
    }

    @Test
    fun hasTopRatedFinished_checksOnlyFinishedFourPlus() {
        assertTrue(hasTopRatedFinished(allBooks))
        assertFalse(hasTopRatedFinished(listOf(wantToRead, reading, finished2025LowRating)))
    }

    @Test
    fun filterAndSortShelf_filtersByStatus() {
        assertEquals(listOf(wantToRead), filterAndSortShelf(allBooks, ShelfFilter.WantToRead))
        assertEquals(listOf(reading), filterAndSortShelf(allBooks, ShelfFilter.Reading))
        assertEquals(
            listOf(finished2026FiveStar, finished2025FourStar, finished2025LowRating),
            filterAndSortShelf(allBooks, ShelfFilter.Finished)
        )
    }

    @Test
    fun filterAndSortShelf_appliesFinishedYearAndTopRatedOnlyUnderFinished() {
        val finished2025Top = filterAndSortShelf(
            books = allBooks,
            filter = ShelfFilter.Finished,
            finishedYear = 2025,
            topRatedOnly = true,
            zone = utc
        )
        assertEquals(listOf(finished2025FourStar), finished2025Top)

        // Ignored outside Finished.
        val all = filterAndSortShelf(
            books = allBooks,
            filter = ShelfFilter.All,
            finishedYear = 2025,
            topRatedOnly = true,
            zone = utc
        )
        assertEquals(allBooks.toSet(), all.toSet())
    }

    @Test
    fun filterAndSortShelf_searchesTitleAndAuthorCaseInsensitively() {
        assertEquals(
            listOf(reading),
            filterAndSortShelf(allBooks, ShelfFilter.All, query = "  pira ")
        )
        assertEquals(
            listOf(finished2025FourStar),
            filterAndSortShelf(allBooks, ShelfFilter.All, query = "le guin")
        )
        assertEquals(
            emptyList<MBook>(),
            filterAndSortShelf(allBooks, ShelfFilter.Reading, query = "herbert")
        )
    }

    @Test
    fun filterAndSortShelf_defaultsToReadingFirstThenRecentlyReadWithUnstartedLast() {
        val olderReading = MBook(
            id = "older-reading",
            title = "Middlemarch",
            authors = listOf("George Eliot"),
            startedReading = ts("2025-01-01T12:00:00Z")
        )
        val sorted = filterAndSortShelf(allBooks + olderReading, ShelfFilter.All)
        assertEquals(
            listOf(reading, olderReading, finished2026FiveStar, finished2025FourStar, finished2025LowRating, wantToRead),
            sorted
        )
    }

    @Test
    fun filterAndSortShelf_sortsByTitleAndAuthorAlphabetically() {
        val byTitle = filterAndSortShelf(allBooks, ShelfFilter.All, sort = ShelfSort.Title)
        assertEquals(
            listOf("A Wizard of Earthsea", "Blindness", "Circe", "Dune", "Piranesi"),
            byTitle.map { it.title }
        )

        val byAuthor = filterAndSortShelf(allBooks, ShelfFilter.All, sort = ShelfSort.Author)
        assertEquals(
            listOf("Frank Herbert", "José Saramago", "Madeline Miller", "Susanna Clarke", "Ursula K. Le Guin"),
            byAuthor.map { it.authors?.first() }
        )
    }

    @Test
    fun filterAndSortShelf_sortsByHighestRatedWithUnratedLast() {
        val sorted = filterAndSortShelf(allBooks, ShelfFilter.All, sort = ShelfSort.HighestRated)
        assertEquals(
            listOf(finished2026FiveStar, finished2025FourStar, finished2025LowRating, wantToRead, reading),
            sorted
        )
    }

    @Test
    fun filterAndSortShelf_sortsByShortestAndLongestWithUnknownPagesLast() {
        val shortest = filterAndSortShelf(allBooks, ShelfFilter.All, sort = ShelfSort.Shortest)
        assertEquals(
            listOf(finished2025FourStar, reading, finished2026FiveStar, wantToRead, finished2025LowRating),
            shortest
        )

        val longest = filterAndSortShelf(allBooks, ShelfFilter.All, sort = ShelfSort.Longest)
        assertEquals(
            listOf(wantToRead, finished2026FiveStar, reading, finished2025FourStar, finished2025LowRating),
            longest
        )
    }

    @Test
    fun didNotFinish_isDetectedAndFilteredSeparatelyFromReadingAndFinished() {
        val dnf = MBook(
            id = "6",
            title = "Infinite Jest",
            authors = listOf("David Foster Wallace"),
            startedReading = ts("2026-03-01T12:00:00Z"),
            currentPage = 140,
            didNotFinish = true
        )
        val booksWithDnf = allBooks + dnf

        assertFalse(hasDidNotFinish(allBooks))
        assertTrue(hasDidNotFinish(booksWithDnf))
        assertEquals(listOf(dnf), filterAndSortShelf(booksWithDnf, ShelfFilter.DidNotFinish))
        assertEquals(listOf(reading), filterAndSortShelf(booksWithDnf, ShelfFilter.Reading))
        assertFalse(dnf in filterAndSortShelf(booksWithDnf, ShelfFilter.Finished))
    }
}
