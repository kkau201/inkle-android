package com.kaylakautai.inkle.ui.stamps

import com.google.firebase.Timestamp
import com.kaylakautai.inkle.common.timestamp
import com.kaylakautai.inkle.testing.FakeClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Month
import java.util.Calendar

class StampCelebrationsTest {

    private val clock = FakeClock()
    private val celebrations = StampCelebrations(clock)

    @Test
    fun finishedThisYear_isCelebrated() {
        celebrations.bookFinished("gb-persuasion", now())

        assertEquals("gb-persuasion", celebrations.pending.value)
    }

    @Test
    fun finishedInAnEarlierYear_isNot() {
        celebrations.bookFinished("gb-persuasion", lastYear())

        assertNull(celebrations.pending.value)
    }

    @Test
    fun noFinishDateOrBook_isNot() {
        celebrations.bookFinished("gb-persuasion", null)
        celebrations.bookFinished(null, now())
        celebrations.bookFinished(" ", now())

        assertNull(celebrations.pending.value)
    }

    @Test
    fun done_clearsIt() {
        celebrations.bookFinished("gb-persuasion", now())

        celebrations.done()

        assertNull(celebrations.pending.value)
    }

    @Test
    fun justAfterNewYear_aBookFinishedOnNewYearsEveIsNotCelebrated() {
        clock.set(2027, Month.JANUARY, 1, hour = 0, minute = 5)

        celebrations.bookFinished("gb-persuasion", FakeClock.timestampAt(2026, Month.DECEMBER, 31, 23, 50))

        assertNull(celebrations.pending.value)
    }

    @Test
    fun justAfterNewYear_aBookFinishedNowIsCelebrated() {
        clock.set(2027, Month.JANUARY, 1, hour = 0, minute = 5)

        celebrations.bookFinished("gb-persuasion", clock.timestamp())

        assertEquals("gb-persuasion", celebrations.pending.value)
    }

    companion object {
        fun now() = Timestamp.now()

        fun lastYear(): Timestamp =
            Timestamp(Calendar.getInstance().apply { add(Calendar.YEAR, -1) }.time)
    }
}
