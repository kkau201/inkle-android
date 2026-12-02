package com.kaylakautai.inkle.ui.session

import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.model.newestFirst
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.ui.details.update.finishedOn
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Month

/** The order sessions are listed in, and how the journal groups them by day. */
class SessionOrderTest {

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

    @Test
    fun sessionsByDay_groupsNeighboursOfTheSameDay_keepingOrder() {
        val sessions = listOf(
            session("a", 5, 90), session("b", 5, 40), session("c", 4, 30), session("d", 2, 10), session("e", 2, 5)
        )

        val days = sessionsByDay(sessions)

        assertEquals(listOf("05/03/2024", "04/03/2024", "02/03/2024"), days.map { it.readOn })
        assertEquals(listOf(listOf("a", "b"), listOf("c"), listOf("d", "e")), days.map { it.sessions.ids() })
    }

    @Test
    fun sessionsByDay_sessionsWithNoDateShareOneGroup() {
        val days = sessionsByDay(listOf(MSession(id = "x"), MSession(id = "y", readOn = " ")))

        assertEquals(1, days.size)
        assertEquals(null, days.single().readOn)
    }

    @Test
    fun sessionsByDay_noSessions_noGroups() {
        assertEquals(emptyList<SessionDay>(), sessionsByDay(emptyList()))
    }

    @Test
    fun toSessionTimestamp_today_usesTheRealTime() {
        val clock = FakeClock().apply { set(2024, Month.MARCH, 5, hour = 9, minute = 30) }

        val stamp = finishedOn(2024, 3, 5).toSessionTimestamp(clock)

        assertEquals(clock.instant().epochSecond, stamp.seconds)
    }

    @Test
    fun toSessionTimestamp_anotherDay_isNoonOfThatDay() {
        val clock = FakeClock().apply { set(2024, Month.MARCH, 5, hour = 9) }

        val stamp = finishedOn(2024, 3, 2).toSessionTimestamp(clock)

        assertEquals(FakeClock.timestampAt(2024, Month.MARCH, 2, hour = 12).seconds, stamp.seconds)
    }
}
