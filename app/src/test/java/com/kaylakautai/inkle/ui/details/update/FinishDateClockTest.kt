package com.kaylakautai.inkle.ui.details.update

import com.kaylakautai.inkle.testing.FakeClock
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Month

/** What "today" and "this year" mean at the turn of the year, which the real clock can't show. */
class FinishDateClockTest {

    private val clock = FakeClock()

    @Test
    fun lateOnNewYearsEve_todayIsStillTheOldYear() {
        clock.set(2026, Month.DECEMBER, 31, hour = 23, minute = 30)

        assertEquals(FinishedParts(year = 2026, month = 12, day = "31"), todaySessionParts(clock))
        assertEquals(2026, maxFinishedYear(clock))
    }

    @Test
    fun justAfterMidnight_todayIsTheNewYear() {
        clock.set(2027, Month.JANUARY, 1, hour = 0, minute = 10)

        assertEquals(FinishedParts(year = 2027, month = 1, day = "1"), todaySessionParts(clock))
        assertEquals(2027, maxFinishedYear(clock))
    }

    @Test
    fun currentFinishedParts_isTheClocksYearWithNoMonthOrDay() {
        clock.set(2031, Month.MARCH, 9)

        assertEquals(FinishedParts(year = 2031, month = null, day = ""), currentFinishedParts(clock))
    }

    @Test
    fun toSessionTimestamp_today_usesTheRealTime() {
        clock.set(2024, Month.MARCH, 5, hour = 9, minute = 30)

        val stamp = finishedOn(2024, 3, 5).toSessionTimestamp(clock)

        // So sessions logged the same day keep their order.
        assertEquals(clock.instant().epochSecond, stamp.seconds)
    }

    @Test
    fun toSessionTimestamp_anotherDay_isNoonOfThatDay() {
        clock.set(2024, Month.MARCH, 5, hour = 9)

        val stamp = finishedOn(2024, 3, 2).toSessionTimestamp(clock)

        assertEquals(FakeClock.timestampAt(2024, Month.MARCH, 2, hour = 12).seconds, stamp.seconds)
    }
}
