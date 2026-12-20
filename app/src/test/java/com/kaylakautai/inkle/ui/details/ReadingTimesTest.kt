package com.kaylakautai.inkle.ui.details

import com.google.firebase.Timestamp
import com.kaylakautai.inkle.ui.details.update.finishedOn
import com.kaylakautai.inkle.model.BookStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** When a book was started and finished, for each status it can be saved as. */
class ReadingTimesTest {

    private val now = Timestamp(2_000_000L, 0)
    private val savedStart = Timestamp(1_000_000L, 0)
    private val savedFinish = Timestamp(1_500_000L, 0)
    private val chosen = finishedOn(2025, 3, 5)

    // region Want to read

    @Test
    fun wantToRead_hasNoStartOrFinish_evenIfTheBookHadThem() {
        val (started, finished) = readingTimes(BookStatus.LIBRARY, savedStart, savedFinish, chosen, now)

        assertNull(started)
        assertNull(finished)
    }

    // endregion

    // region Reading

    @Test
    fun reading_newBook_startsNow() {
        val (started, finished) = readingTimes(BookStatus.READING, null, null, null, now)

        assertEquals(now, started)
        assertNull(finished)
    }

    @Test
    fun reading_keepsAnExistingStartTime() {
        val (started, finished) = readingTimes(BookStatus.READING, savedStart, null, null, now)

        assertSame(savedStart, started)
        assertNull(finished)
    }

    @Test
    fun reading_keepsTheStartEvenWithAChosenDate() {
        val (started, _) = readingTimes(BookStatus.READING, savedStart, null, chosen, now)

        assertSame(savedStart, started)
    }

    @Test
    fun reading_withNoStartYet_startsOnTheChosenDate() {
        val (started, _) = readingTimes(BookStatus.READING, null, null, chosen, now)

        assertEquals(chosen.toTimestamp(), started)
    }

    @Test
    fun reading_neverHasAFinishTime_evenIfTheBookHadOne() {
        val (_, finished) = readingTimes(BookStatus.READING, savedStart, savedFinish, null, now)

        assertNull(finished)
    }

    // endregion

    // region Finished

    @Test
    fun finished_withAChosenDate_finishesOnThatDate() {
        val (_, finished) = readingTimes(BookStatus.FINISHED, savedStart, savedFinish, chosen, now)

        assertEquals(chosen.toTimestamp(), finished)
    }

    @Test
    fun finished_withoutAChosenDate_keepsTheSavedFinishTime() {
        val (_, finished) = readingTimes(BookStatus.FINISHED, savedStart, savedFinish, null, now)

        assertSame(savedFinish, finished)
    }

    @Test
    fun finished_withoutAChosenDateOrSavedFinish_finishesNow() {
        val (_, finished) = readingTimes(BookStatus.FINISHED, savedStart, null, null, now)

        assertEquals(now, finished)
    }

    @Test
    fun finished_keepsTheSavedStart() {
        val (started, _) = readingTimes(BookStatus.FINISHED, savedStart, savedFinish, chosen, now)

        assertSame(savedStart, started)
    }

    @Test
    fun finished_newBookWithNoDate_startsAndFinishesNow() {
        val (started, finished) = readingTimes(BookStatus.FINISHED, null, null, null, now)

        assertEquals(now, started)
        assertEquals(now, finished)
    }

    @Test
    fun finished_newBookWithAChosenDate_startsAndFinishesOnThatDate() {
        val (started, finished) = readingTimes(BookStatus.FINISHED, null, null, chosen, now)

        assertEquals(chosen.toTimestamp(), started)
        assertEquals(chosen.toTimestamp(), finished)
    }

    // endregion

    // region Did not finish

    @Test
    fun didNotFinish_keepsSavedStartAndClearsFinish() {
        val (started, finished) = readingTimes(BookStatus.DID_NOT_FINISH, savedStart, savedFinish, chosen, now)

        assertSame(savedStart, started)
        assertNull(finished)
    }

    @Test
    fun didNotFinish_withoutSavedStart_startsNowWithNoFinish() {
        val (started, finished) = readingTimes(BookStatus.DID_NOT_FINISH, null, null, null, now)

        assertEquals(now, started)
        assertNull(finished)
    }

    // endregion
}
