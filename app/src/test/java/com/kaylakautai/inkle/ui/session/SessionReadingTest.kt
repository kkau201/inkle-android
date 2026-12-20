package com.kaylakautai.inkle.ui.session

import com.google.firebase.Timestamp
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.model.StoredSession
import com.kaylakautai.inkle.repo.PageUpdate
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.ui.details.update.finishedOn
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The reading rules in SessionReading.kt: turning progress entries into sittings, where a reader
 * is, when a book is finished, the week's days read, and how sessions and books are grouped and
 * ordered for the Session tab.
 */
class SessionReadingTest {

    private fun valid(pages: Int, reached: Int) = ReadingEntry.Valid(pages = pages, pageReached = reached)
    private fun invalid(error: PagesError) = ReadingEntry.Invalid(error)

    // region readingEntry: pages read

    @Test
    fun pagesRead_addsToWhereTheyWere() {
        assertEquals(valid(12, 32), readingEntry(SessionLogBy.PAGES, "12", place = 20, pageCount = null))
    }

    @Test
    fun pagesRead_blankOrZero_isMissing() {
        assertEquals(invalid(PagesError.MISSING), readingEntry(SessionLogBy.PAGES, "", 20, null))
        assertEquals(invalid(PagesError.MISSING), readingEntry(SessionLogBy.PAGES, "0", 20, null))
    }

    @Test
    fun pagesRead_overTheSessionLimit_isTooMany() {
        val tooMany = (StoredSession.MAX_PAGES + 1).toString()

        assertEquals(invalid(PagesError.TOO_MANY), readingEntry(SessionLogBy.PAGES, tooMany, 0, null))
    }

    // endregion

    // region readingEntry: page reached

    @Test
    fun pageReached_countsThePagesSinceWhereTheyWere() {
        assertEquals(valid(15, 35), readingEntry(SessionLogBy.REACHED, "35", place = 20, pageCount = null))
    }

    @Test
    fun pageReached_fromTheStart_countsEveryPage() {
        assertEquals(valid(30, 30), readingEntry(SessionLogBy.REACHED, "30", place = 0, pageCount = null))
    }

    @Test
    fun pageReached_notPastWhereTheyAre_isNotAfter() {
        assertEquals(invalid(PagesError.NOT_AFTER), readingEntry(SessionLogBy.REACHED, "20", 20, null))
        assertEquals(invalid(PagesError.NOT_AFTER), readingEntry(SessionLogBy.REACHED, "5", 20, null))
    }

    @Test
    fun pageReached_pastTheHighestPage_isTooMany() {
        val tooFar = (StoredBook.MAX_PAGE + 1).toString()

        assertEquals(invalid(PagesError.TOO_MANY), readingEntry(SessionLogBy.REACHED, tooFar, 0, null))
    }

    @Test
    fun pageReached_pastTheBooksLength_isAllowed() {
        // Google Books page counts often don't match the reader's edition.
        assertEquals(valid(30, 330), readingEntry(SessionLogBy.REACHED, "330", place = 300, pageCount = 320))
    }

    // endregion

    // region readingEntry: percent

    @Test
    fun percent_isTurnedIntoAPage() {
        assertEquals(valid(80, 100), readingEntry(SessionLogBy.PERCENT, "50", place = 20, pageCount = 200))
    }

    @Test
    fun percent_rounds_andAHundredIsTheLastPage() {
        assertEquals(valid(111, 111), readingEntry(SessionLogBy.PERCENT, "33", place = 0, pageCount = 337))
        assertEquals(valid(37, 337), readingEntry(SessionLogBy.PERCENT, "100", place = 300, pageCount = 337))
    }

    @Test
    fun percent_overAHundred_isTooMany() {
        assertEquals(invalid(PagesError.TOO_MANY), readingEntry(SessionLogBy.PERCENT, "101", 0, 200))
    }

    @Test
    fun percent_notPastWhereTheyAre_isNotAfter() {
        assertEquals(invalid(PagesError.NOT_AFTER), readingEntry(SessionLogBy.PERCENT, "10", 50, 200))
    }

    @Test
    fun percent_withoutTheBooksLength_isMissing() {
        assertEquals(invalid(PagesError.MISSING), readingEntry(SessionLogBy.PERCENT, "50", 0, null))
    }

    // endregion

    // region readingPlace

    private val reading = TestData.readingBook
    private val sessions = listOf(
        TestData.session, // 20 pages of this book
        TestData.session.copy(id = "s2", pages = 5),
        TestData.session.copy(id = "other", googleBookId = "gb-other", pages = 500)
    )

    @Test
    fun readingPlace_savedPage_winsOverTheSessions() {
        assertEquals(120, reading.copy(currentPage = 120).readingPlace(sessions))
    }

    @Test
    fun readingPlace_noSavedPage_addsUpThisBooksSessions() {
        assertEquals(25, reading.readingPlace(sessions))
    }

    @Test
    fun readingPlace_bookNotStarted_isZero() {
        assertEquals(0, TestData.libraryBook.copy(currentPage = 40).readingPlace(sessions))
    }

    // endregion

    // region pageAfterRemoving

    private val onPage32 = reading.copy(currentPage = 32)

    @Test
    fun removingTheLatestSitting_goesBackToWhereItBegan() {
        val latest = TestData.session.copy(pages = 12, endPage = 32)

        assertEquals(PageUpdate(reading.id!!, 20), onPage32.pageAfterRemoving(latest))
    }

    @Test
    fun removingTheOnlySitting_clearsTheSavedPage() {
        val only = TestData.session.copy(pages = 32, endPage = 32)

        assertEquals(PageUpdate(reading.id!!, null), onPage32.pageAfterRemoving(only))
    }

    @Test
    fun removingAnOlderSitting_changesNothing() {
        assertNull(onPage32.pageAfterRemoving(TestData.session.copy(pages = 20, endPage = 20)))
    }

    @Test
    fun removingASittingWithNoEndPage_changesNothing() {
        assertNull(onPage32.pageAfterRemoving(TestData.session))
    }

    // endregion

    // region reachedTheEnd

    @Test
    fun reachedTheEnd_readingAndAtTheLastPage_isTrue() {
        assertTrue(TestData.readingBook.copy(pageCount = 200).reachedTheEnd(200))
    }

    @Test
    fun reachedTheEnd_pastTheLastPage_isTrue() {
        assertTrue(TestData.readingBook.copy(pageCount = 200).reachedTheEnd(230))
    }

    @Test
    fun reachedTheEnd_beforeTheLastPage_isFalse() {
        assertFalse(TestData.readingBook.copy(pageCount = 200).reachedTheEnd(199))
    }

    @Test
    fun reachedTheEnd_notBeingRead_isFalse() {
        assertFalse(TestData.libraryBook.copy(pageCount = 200).reachedTheEnd(200))
        assertFalse(TestData.finishedBook.copy(pageCount = 200).reachedTheEnd(200))
    }

    @Test
    fun reachedTheEnd_unknownLength_isFalse() {
        assertFalse(TestData.readingBook.copy(pageCount = null).reachedTheEnd(500))
        assertFalse(TestData.readingBook.copy(pageCount = 0).reachedTheEnd(500))
    }

    // endregion

    // region finish rules

    @Test
    fun initialFinishRating_usesTheBooksStars() {
        assertEquals(3, initialFinishRating(3.0))
        assertEquals(4, initialFinishRating(4.9))
    }

    @Test
    fun initialFinishRating_noOrOutOfRangeStars_isNone() {
        assertEquals(0, initialFinishRating(null))
        assertEquals(0, initialFinishRating(0.0))
        assertEquals(0, initialFinishRating(7.0))
    }

    @Test
    fun ratingAfterTap_choosesAnotherStar() {
        assertEquals(4, ratingAfterTap(current = 2, tapped = 4))
        assertEquals(3, ratingAfterTap(current = 0, tapped = 3))
    }

    @Test
    fun ratingAfterTap_tappingTheChosenStarAgain_clearsIt() {
        assertEquals(0, ratingAfterTap(current = 4, tapped = 4))
    }

    @Test
    fun finishUpdates_savesTheDateRatingAndChangedNote() {
        val date = finishedOn(2025, 3, 5)

        val updates = finishUpdates(date, rating = 4, noteInput = "  Wonderful.  ", storedNotes = null)

        assertEquals(date.toTimestamp(), updates[StoredBook.FINISHED_READING])
        assertEquals("05/03/2025", updates[StoredBook.FINISHED_ON])
        assertEquals(4.0, updates[StoredBook.RATING])
        assertEquals("Wonderful.", updates[StoredBook.NOTES])
    }

    @Test
    fun finishUpdates_noRating_clearsAnyOldOne() {
        val updates = finishUpdates(finishedOn(2025, 3, 5), rating = 0, noteInput = "", storedNotes = null)

        assertTrue(StoredBook.RATING in updates)
        assertNull(updates[StoredBook.RATING])
    }

    @Test
    fun finishUpdates_unchangedNote_isNotWrittenAgain() {
        val updates = finishUpdates(
            finishedOn(2025, 3, 5),
            rating = 0,
            noteInput = "Loved Anne.",
            storedNotes = "  Loved Anne.  "
        )

        assertFalse(StoredBook.NOTES in updates)
    }

    @Test
    fun finishUpdates_clearedNote_removesTheOldOne() {
        val updates = finishUpdates(finishedOn(2025, 3, 5), rating = 0, noteInput = "", storedNotes = "Old")

        assertEquals("", updates[StoredBook.NOTES])
    }

    // endregion

    // region habit tracker / read today

    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 3) // Thursday

    private fun sessionAt(date: LocalDate): MSession {
        val instant = date.atStartOfDay(zone).toInstant()
        val timestamp = Timestamp(instant.epochSecond, instant.nano)
        return TestData.session.copy(readAt = timestamp)
    }

    @Test
    fun hasReadToday_sessionLoggedToday_returnsTrue() {
        val sessions = listOf(sessionAt(today))
        assertTrue(sessions.hasReadToday(today = today, zone = zone))
    }

    @Test
    fun hasReadToday_sessionLoggedYesterday_returnsFalse() {
        val sessions = listOf(sessionAt(today.minusDays(1)))
        assertFalse(sessions.hasReadToday(today = today, zone = zone))
    }

    @Test
    fun hasReadToday_noSessions_returnsFalse() {
        assertFalse(emptyList<MSession>().hasReadToday(today = today, zone = zone))
    }

    @Test
    fun weeklyReadingStatus_returnsSevenDaysMonThroughSun() {
        val wednesday = today.minusDays(1) // 2026-12-02
        val sessions = listOf(sessionAt(wednesday), sessionAt(today))

        val status = sessions.weeklyReadingStatus(today = today, zone = zone)

        assertEquals(7, status.size)
        assertEquals(DayOfWeek.MONDAY, status[0].dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, status[6].dayOfWeek)

        // Wednesday
        assertTrue(status[2].hasRead)
        assertFalse(status[2].isToday)

        // Thursday (Today)
        assertTrue(status[3].hasRead)
        assertTrue(status[3].isToday)
        assertFalse(status[3].isFuture)

        // Friday (Future)
        assertFalse(status[4].hasRead)
        assertTrue(status[4].isFuture)
    }

    @Test
    fun weeklyReadingStatus_sundayStart_returnsSevenDaysSunThroughSat() {
        // today is Thursday 2026-12-03; Sunday before it is 2026-11-29.
        val sunday = LocalDate.of(2026, 11, 29)
        val sessions = listOf(sessionAt(sunday), sessionAt(today))

        val status = sessions.weeklyReadingStatus(today = today, zone = zone, firstDayOfWeek = DayOfWeek.SUNDAY)

        assertEquals(7, status.size)
        assertEquals(DayOfWeek.SUNDAY, status[0].dayOfWeek)
        assertEquals(sunday, status[0].date)
        assertTrue(status[0].hasRead)
        assertEquals(DayOfWeek.SATURDAY, status[6].dayOfWeek)
        assertTrue(status[4].isToday)
        assertTrue(status[4].hasRead)
        assertTrue(status[6].isFuture)
    }

    @Test
    fun weeklyReadingStatus_sundayStart_whenTodayIsSunday_startsOnToday() {
        val sunday = LocalDate.of(2026, 12, 6)

        val status = listOf(sessionAt(sunday)).weeklyReadingStatus(
            today = sunday,
            zone = zone,
            firstDayOfWeek = DayOfWeek.SUNDAY
        )

        assertEquals(sunday, status.first().date)
        assertTrue(status.first().isToday)
        assertTrue(status.first().hasRead)
        assertEquals(DayOfWeek.SATURDAY, status.last().dayOfWeek)
    }

    // endregion

    // region sessionsByDay

    private fun daySession(id: String, day: Int) = MSession(
        id = id,
        readOn = "%02d/03/2024".format(day),
        readAt = FakeClock.timestampAt(2024, Month.MARCH, day)
    )

    private fun SessionDay.ids() = sessions.map { it.id }

    @Test
    fun sessionsByDay_groupsNeighboursOfTheSameDay_keepingOrder() {
        val logged = listOf(
            daySession("a", 5), daySession("b", 5), daySession("c", 4), daySession("d", 2), daySession("e", 2)
        )

        val days = sessionsByDay(logged)

        assertEquals(listOf("05/03/2024", "04/03/2024", "02/03/2024"), days.map { it.readOn })
        assertEquals(listOf(listOf("a", "b"), listOf("c"), listOf("d", "e")), days.map { it.ids() })
    }

    @Test
    fun sessionsByDay_sessionsWithNoDateShareOneGroup() {
        val days = sessionsByDay(listOf(MSession(id = "x"), MSession(id = "y", readOn = " ")))

        assertEquals(1, days.size)
        assertNull(days.single().readOn)
    }

    @Test
    fun sessionsByDay_noSessions_noGroups() {
        assertEquals(emptyList<SessionDay>(), sessionsByDay(emptyList()))
    }

    // endregion

    // region byLastRead: the order the Session tab offers books in

    private fun shelfBook(id: String, title: String) = MBook(id = "doc-$id", googleBookId = id, title = title)

    private fun readBook(bookId: String, month: Month, day: Int, hour: Int = 12) = MSession(
        googleBookId = bookId,
        pages = 10,
        readAt = FakeClock.timestampAt(2026, month, day, hour)
    )

    private val apple = shelfBook("a", "Apple")
    private val berry = shelfBook("b", "Berry")
    private val cherry = shelfBook("c", "Cherry")

    private fun List<MBook>.googleIds() = map { it.googleBookId }

    @Test
    fun byLastRead_theBookReadMostRecentlyComesFirst() {
        val logged = listOf(readBook("a", Month.MARCH, 1), readBook("b", Month.MARCH, 9), readBook("c", Month.MARCH, 5))

        assertEquals(listOf("b", "c", "a"), listOf(apple, berry, cherry).byLastRead(logged).googleIds())
    }

    @Test
    fun byLastRead_aBooksLastReadIsItsNewestSession_notItsFirst() {
        val logged = listOf(
            readBook("a", Month.MARCH, 1),
            readBook("a", Month.MARCH, 20),
            readBook("b", Month.MARCH, 10)
        )

        assertEquals(listOf("a", "b"), listOf(apple, berry).byLastRead(logged).googleIds())
    }

    @Test
    fun byLastRead_sessionsAreReadWhateverOrderTheyAreListedIn() {
        val logged = listOf(readBook("a", Month.MARCH, 1), readBook("b", Month.MARCH, 9))

        assertEquals(listOf("b", "a"), listOf(apple, berry).byLastRead(logged).googleIds())
        assertEquals(listOf("b", "a"), listOf(apple, berry).byLastRead(logged.reversed()).googleIds())
    }

    @Test
    fun byLastRead_twoSessionsOnTheSameDay_theLaterOneCounts() {
        val logged = listOf(readBook("a", Month.MARCH, 5, hour = 21), readBook("b", Month.MARCH, 5, hour = 8))

        assertEquals(listOf("a", "b"), listOf(apple, berry).byLastRead(logged).googleIds())
    }

    @Test
    fun byLastRead_booksNotReadYet_comeAfterTheOnesThatHave_byTitle() {
        val logged = listOf(readBook("c", Month.MARCH, 5))

        assertEquals(listOf("c", "a", "b"), listOf(berry, cherry, apple).byLastRead(logged).googleIds())
    }

    @Test
    fun byLastRead_withNothingReadAtAll_theOrderIsByTitle() {
        assertEquals(listOf("a", "b", "c"), listOf(cherry, apple, berry).byLastRead(emptyList()).googleIds())
    }

    @Test
    fun byLastRead_aSessionWithoutATime_doesNotCountAsReading() {
        // Saved before the time was kept: there's no telling when it was.
        val untimed = MSession(googleBookId = "b", pages = 10, readAt = null)
        val logged = listOf(untimed, readBook("a", Month.MARCH, 1))

        assertEquals(listOf("a", "b"), listOf(berry, apple).byLastRead(logged).googleIds())
    }

    @Test
    fun byLastRead_sessionsForOtherBooks_areIgnored() {
        val logged = listOf(readBook("zzz", Month.MARCH, 9), readBook("a", Month.MARCH, 1))

        assertEquals(listOf("a", "b"), listOf(berry, apple).byLastRead(logged).googleIds())
    }

    @Test
    fun byLastRead_aBookWithNoGoogleId_isMatchedByItsDocumentId() {
        // shelfId() falls back to the document id for a book without a Google id.
        val manual = MBook(id = "doc-m", googleBookId = null, title = "Zeta")
        val logged = listOf(MSession(googleBookId = "doc-m", readAt = FakeClock.timestampAt(2026, Month.MARCH, 9)))

        assertEquals(listOf("Zeta", "Apple"), listOf(apple, manual).byLastRead(logged).map { it.title })
    }

    // endregion
}
