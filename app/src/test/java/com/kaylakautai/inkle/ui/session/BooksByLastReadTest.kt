package com.kaylakautai.inkle.ui.session

import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.testing.FakeClock
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Month

/** The order the Session tab offers the books it's reading in: the one read most recently first. */
class BooksByLastReadTest {

    private fun book(id: String, title: String) = MBook(id = "doc-$id", googleBookId = id, title = title)

    private fun read(bookId: String, month: Month, day: Int, hour: Int = 12) = MSession(
        googleBookId = bookId,
        pages = 10,
        readAt = FakeClock.timestampAt(2026, month, day, hour)
    )

    private val apple = book("a", "Apple")
    private val berry = book("b", "Berry")
    private val cherry = book("c", "Cherry")

    private fun List<MBook>.ids() = map { it.googleBookId }

    @Test
    fun theBookReadMostRecentlyComesFirst() {
        val sessions = listOf(read("a", Month.MARCH, 1), read("b", Month.MARCH, 9), read("c", Month.MARCH, 5))

        assertEquals(listOf("b", "c", "a"), listOf(apple, berry, cherry).byLastRead(sessions).ids())
    }

    @Test
    fun aBooksLastReadIsItsNewestSession_notItsFirst() {
        val sessions = listOf(
            read("a", Month.MARCH, 1),
            read("a", Month.MARCH, 20),
            read("b", Month.MARCH, 10)
        )

        assertEquals(listOf("a", "b"), listOf(apple, berry).byLastRead(sessions).ids())
    }

    @Test
    fun sessionsAreReadWhateverOrderTheyAreListedIn() {
        val sessions = listOf(read("a", Month.MARCH, 1), read("b", Month.MARCH, 9))

        assertEquals(listOf("b", "a"), listOf(apple, berry).byLastRead(sessions).ids())
        assertEquals(listOf("b", "a"), listOf(apple, berry).byLastRead(sessions.reversed()).ids())
    }

    @Test
    fun twoSessionsOnTheSameDay_theLaterOneCounts() {
        val sessions = listOf(read("a", Month.MARCH, 5, hour = 21), read("b", Month.MARCH, 5, hour = 8))

        assertEquals(listOf("a", "b"), listOf(apple, berry).byLastRead(sessions).ids())
    }

    @Test
    fun booksNotReadYet_comeAfterTheOnesThatHave_byTitle() {
        val sessions = listOf(read("c", Month.MARCH, 5))

        assertEquals(listOf("c", "a", "b"), listOf(berry, cherry, apple).byLastRead(sessions).ids())
    }

    @Test
    fun withNothingReadAtAll_theOrderIsByTitle() {
        assertEquals(listOf("a", "b", "c"), listOf(cherry, apple, berry).byLastRead(emptyList()).ids())
    }

    @Test
    fun aSessionWithoutATime_doesNotCountAsReading() {
        // Saved before the time was kept: there's no telling when it was.
        val untimed = MSession(googleBookId = "b", pages = 10, readAt = null)
        val sessions = listOf(untimed, read("a", Month.MARCH, 1))

        assertEquals(listOf("a", "b"), listOf(berry, apple).byLastRead(sessions).ids())
    }

    @Test
    fun sessionsForOtherBooks_areIgnored() {
        val sessions = listOf(read("zzz", Month.MARCH, 9), read("a", Month.MARCH, 1))

        assertEquals(listOf("a", "b"), listOf(berry, apple).byLastRead(sessions).ids())
    }

    @Test
    fun aBookWithNoGoogleId_isMatchedByItsDocumentId() {
        // shelfId() falls back to the document id for a book without a Google id.
        val manual = MBook(id = "doc-m", googleBookId = null, title = "Zeta")
        val sessions = listOf(MSession(googleBookId = "doc-m", readAt = FakeClock.timestampAt(2026, Month.MARCH, 9)))

        assertEquals(listOf("Zeta", "Apple"), listOf(apple, manual).byLastRead(sessions).map { it.title })
    }
}
