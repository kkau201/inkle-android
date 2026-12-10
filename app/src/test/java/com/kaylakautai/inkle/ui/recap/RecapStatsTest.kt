package com.kaylakautai.inkle.ui.recap

import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.testing.FakeClock
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What goes on the reading receipt: which books and days fall in a month or a year. */
class RecapStatsTest {

    private val zone = ZoneId.systemDefault()
    private val december = RecapPeriod(2026, 12)
    private val year2026 = RecapPeriod(2026)

    private fun finishedBook(
        title: String,
        year: Int,
        month: Month,
        day: Int,
        pages: Int? = null,
        rating: Double? = null,
        finishedOn: String? = null
    ) = MBook(
        id = title,
        title = title,
        pageCount = pages,
        rating = rating,
        finishedOn = finishedOn,
        startedReading = FakeClock.timestampAt(year, Month.JANUARY, 1),
        finishedReading = FakeClock.timestampAt(year, month, day)
    )

    private fun session(month: Month, day: Int, pages: Int?, year: Int = 2026) = MSession(
        pages = pages,
        readAt = FakeClock.timestampAt(year, month, day)
    )

    private fun recap(period: RecapPeriod, books: List<MBook> = emptyList(), sessions: List<MSession> = emptyList()) =
        buildRecap(period, books, sessions, zone)

    @Test
    fun month_countsOnlyBooksFinishedInIt_inFinishedOrder() {
        val books = listOf(
            finishedBook("Late", 2026, Month.DECEMBER, 20),
            finishedBook("Early", 2026, Month.DECEMBER, 2),
            finishedBook("November", 2026, Month.NOVEMBER, 30),
            finishedBook("Last year", 2025, Month.DECEMBER, 15)
        )

        val stats = recap(december, books)

        assertEquals(listOf("Early", "Late"), stats.items.map { it.title })
        assertEquals(2, stats.booksFinished)
    }

    @Test
    fun year_countsEveryMonthOfThatYear() {
        val books = listOf(
            finishedBook("Jan", 2026, Month.JANUARY, 5),
            finishedBook("Dec", 2026, Month.DECEMBER, 5),
            finishedBook("Old", 2025, Month.JUNE, 5)
        )

        assertEquals(2, recap(year2026, books).booksFinished)
    }

    @Test
    fun booksStillBeingReadAreNotCounted() {
        val reading = MBook(title = "Reading", startedReading = FakeClock.timestampAt(2026, Month.DECEMBER, 1))

        assertTrue(recap(december, listOf(reading)).isEmpty)
    }

    @Test
    fun yearOnlyFinishDate_countsForTheYearButNoMonth() {
        // Picked as just "2026": stored as 1 January, which mustn't land in January.
        val book = finishedBook("Somewhen", 2026, Month.JANUARY, 1, finishedOn = "2026")

        assertEquals(1, recap(year2026, listOf(book)).booksFinished)
        assertEquals(0, recap(RecapPeriod(2026, 1), listOf(book)).booksFinished)
    }

    @Test
    fun pickedFinishDate_winsOverTheTimestamp() {
        // Logged in December, but the reader said they finished it in March.
        val book = finishedBook("Backdated", 2026, Month.DECEMBER, 10, finishedOn = "05/03/2026")

        assertEquals(1, recap(RecapPeriod(2026, 3), listOf(book)).booksFinished)
        assertEquals(0, recap(december, listOf(book)).booksFinished)
    }

    @Test
    fun totalsPagesAndAveragesRatings() {
        val books = listOf(
            finishedBook("A", 2026, Month.DECEMBER, 1, pages = 300, rating = 5.0),
            finishedBook("B", 2026, Month.DECEMBER, 2, pages = 200, rating = 4.0),
            finishedBook("Unrated", 2026, Month.DECEMBER, 3, pages = null)
        )

        val stats = recap(december, books)

        assertEquals(500, stats.pagesFinished)
        assertEquals(4.5, stats.averageRating!!, 0.0001)
    }

    @Test
    fun noRatings_hasNoAverage() {
        assertNull(recap(december, listOf(finishedBook("A", 2026, Month.DECEMBER, 1))).averageRating)
    }

    @Test
    fun sessions_sumPagesAndCountDistinctDays() {
        val sessions = listOf(
            session(Month.DECEMBER, 1, 20),
            session(Month.DECEMBER, 1, 10),
            session(Month.DECEMBER, 3, null),
            session(Month.NOVEMBER, 30, 99)
        )

        val stats = recap(december, sessions = sessions)

        assertEquals(30, stats.pagesLogged)
        assertEquals(2, stats.daysRead)
    }

    @Test
    fun longestStreak_isTheLongestRunOfConsecutiveDays() {
        val days = listOf(1, 2, 3, 10, 11, 20)

        val stats = recap(december, sessions = days.map { session(Month.DECEMBER, it, 5) })

        assertEquals(3, stats.longestStreak)
    }

    @Test
    fun streak_runsAcrossMonthsInAYear_butIsCutAtTheMonthInAMonth() {
        val sessions = listOf(session(Month.NOVEMBER, 30, 5), session(Month.DECEMBER, 1, 5))

        assertEquals(2, recap(year2026, sessions = sessions).longestStreak)
        assertEquals(1, recap(december, sessions = sessions).longestStreak)
    }

    @Test
    fun emptyPeriod_isEmpty() {
        val stats = recap(december, sessions = listOf(session(Month.JANUARY, 1, 5)))

        assertTrue(stats.isEmpty)
        assertEquals(0, stats.longestStreak)
        assertTrue(stats.items.isEmpty())
    }

    @Test
    fun manyBooks_keepTheBestRatedAndCountTheRest() {
        val books = (1..MAX_RECEIPT_ITEMS + 2).map { n ->
            // The first two are the worst rated, so they're the ones left off.
            finishedBook("Book $n", 2026, Month.MARCH, n, rating = if (n <= 2) 1.0 else 5.0)
        }

        val stats = recap(year2026, books)

        assertEquals(MAX_RECEIPT_ITEMS, stats.items.size)
        assertEquals(2, stats.moreItems)
        assertEquals(MAX_RECEIPT_ITEMS + 2, stats.booksFinished)
        assertEquals("Book 3", stats.items.first().title)
        assertEquals("Book ${MAX_RECEIPT_ITEMS + 2}", stats.items.last().title)
    }

    @Test
    fun authors_areJoined() {
        val book = finishedBook("A", 2026, Month.DECEMBER, 1).copy(authors = listOf("X", "Y"))

        assertEquals("X, Y", recap(december, listOf(book)).items.single().authors)
    }

    @Test
    fun earliestActivity_isTheEarliestMonthOfAnything() {
        val books = listOf(finishedBook("A", 2026, Month.MARCH, 1))
        val sessions = listOf(session(Month.FEBRUARY, 3, 5, year = 2025))

        assertEquals(YearMonth.of(2025, 2), earliestActivity(books, sessions, zone))
        assertNull(earliestActivity(emptyList(), emptyList(), zone))
    }

    @Test
    fun period_stepsAcrossYearEnds() {
        assertEquals(RecapPeriod(2025, 12), RecapPeriod(2026, 1).previous())
        assertEquals(RecapPeriod(2027, 1), RecapPeriod(2026, 12).next())
        assertEquals(RecapPeriod(2025), RecapPeriod(2026).previous())
    }

    @Test
    fun period_length() {
        assertEquals(31, december.length)
        assertEquals(29, RecapPeriod(2028, 2).length)
        assertEquals(365, year2026.length)
        assertEquals(366, RecapPeriod(2028).length)
    }
}
