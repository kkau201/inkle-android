package com.kaylakautai.inkle.ui.session

import com.google.firebase.Timestamp
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.model.StoredSession
import com.kaylakautai.inkle.repo.PageUpdate
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.ui.details.update.finishedOn
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Turning progress entries into sittings, and working out where a reader is. */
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

    // endregion
}
