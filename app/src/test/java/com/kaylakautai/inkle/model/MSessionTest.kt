package com.kaylakautai.inkle.model

import com.kaylakautai.inkle.testing.FakeClock
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Month

/** The order sessions are listed in: newest day first, then how far into the book. */
class MSessionTest {

    private fun session(id: String, day: Int, endPage: Int?, hour: Int = 12, month: Month = Month.MARCH) = MSession(
        id = id,
        readOn = "%02d/%02d/2024".format(day, month.value),
        endPage = endPage,
        readAt = FakeClock.timestampAt(2024, month, day, hour)
    )

    private fun List<MSession>.ids() = map { it.id }

    @Test
    fun newestFirst_newerDayComesFirst() {
        val sessions = listOf(session("old", 1, 50), session("new", 3, 80), session("mid", 2, 60))

        assertEquals(listOf("new", "mid", "old"), sessions.newestFirst().ids())
    }

    @Test
    fun newestFirst_sameDay_furthestEndPageComesFirst_whateverOrderTheyArriveIn() {
        val sessions = listOf(session("a", 5, 40), session("c", 5, 90), session("b", 5, 70))

        assertEquals(listOf("c", "b", "a"), sessions.newestFirst().ids())
        assertEquals(listOf("c", "b", "a"), sessions.reversed().newestFirst().ids())
    }

    @Test
    fun newestFirst_sameDayAndPage_laterTimeComesFirst() {
        val sessions = listOf(session("morning", 5, 40, hour = 9), session("evening", 5, 40, hour = 20))

        assertEquals(listOf("evening", "morning"), sessions.newestFirst().ids())
    }

    @Test
    fun newestFirst_sessionsWithoutEndPage_comeLastInTheirDay() {
        val sessions = listOf(session("legacy", 5, null), session("tracked", 5, 10), session("yesterday", 4, 99))

        assertEquals(listOf("tracked", "legacy", "yesterday"), sessions.newestFirst().ids())
    }

    @Test
    fun newestFirst_aLaterDayBeatsAHigherEndPageOnAnEarlierDay() {
        val sessions = listOf(session("reread", 6, 20), session("first", 5, 300))

        assertEquals(listOf("reread", "first"), sessions.newestFirst().ids())
    }

    @Test
    fun newestFirst_sessionsWithoutADate_comeLast() {
        val undated = MSession(id = "undated", endPage = 500)

        assertEquals(listOf("dated", "undated"), listOf(undated, session("dated", 1, 5)).newestFirst().ids())
    }
}
