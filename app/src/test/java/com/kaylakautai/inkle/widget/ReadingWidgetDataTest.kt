package com.kaylakautai.inkle.widget

import com.kaylakautai.inkle.testing.FakeSharedPreferences
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingWidgetDataTest {

    // A Wednesday.
    private val today = LocalDate.of(2026, 12, 16)

    private fun snapshot(vararg days: LocalDate) = WidgetSnapshot(signedIn = true, readDays = days.toSet())

    // region Streak

    @Test
    fun streak_isZeroWithNothingRead() {
        assertEquals(0, snapshot().streak(today))
    }

    @Test
    fun streak_countsDaysInARowEndingToday() {
        val s = snapshot(today, today.minusDays(1), today.minusDays(2), today.minusDays(4))

        assertEquals(3, s.streak(today))
    }

    @Test
    fun streak_isStillAliveThroughYesterday_whenTodayIsNotReadYet() {
        val s = snapshot(today.minusDays(1), today.minusDays(2))

        assertEquals(2, s.streak(today))
    }

    @Test
    fun streak_isBrokenAfterAMissedDay() {
        val s = snapshot(today.minusDays(2), today.minusDays(3))

        assertEquals(0, s.streak(today))
    }

    @Test
    fun streak_runsBackAcrossWeeksAndYears() {
        val newYear = LocalDate.of(2027, 1, 2)
        val s = snapshot(newYear, newYear.minusDays(1), newYear.minusDays(2))

        assertEquals(3, s.streak(newYear))
    }

    // endregion

    // region Week

    @Test
    fun week_isMondayToSunday_withReadDaysMarked() {
        val monday = LocalDate.of(2026, 12, 14)

        val week = snapshot(monday, today).week(today)

        assertEquals(DayOfWeek.MONDAY, week.first().dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, week.last().dayOfWeek)
        assertEquals(listOf(true, false, true, false, false, false, false), week.map { it.hasRead })
        assertEquals(listOf(false, false, true, false, false, false, false), week.map { it.isToday })
        assertTrue(week.last().isFuture)
        assertFalse(week.first().isFuture)
    }

    @Test
    fun week_ignoresDaysFromOtherWeeks() {
        val week = snapshot(today.minusDays(7), today.plusDays(7)).week(today)

        assertTrue(week.none { it.hasRead })
    }

    @Test
    fun week_whenStartingOnSunday_isSundayToSaturday() {
        val sunday = LocalDate.of(2026, 12, 13)

        val week = snapshot(sunday, today).week(today, firstDayOfWeek = DayOfWeek.SUNDAY)

        assertEquals(DayOfWeek.SUNDAY, week.first().dayOfWeek)
        assertEquals(DayOfWeek.SATURDAY, week.last().dayOfWeek)
        assertEquals(listOf(true, false, false, true, false, false, false), week.map { it.hasRead })
        assertEquals(listOf(false, false, false, true, false, false, false), week.map { it.isToday })
    }

    @Test
    fun daysReadThisWeek_countsOnlyDaysInCurrentWeekRespectingStartOfWeek() {
        val sunday = LocalDate.of(2026, 12, 13)
        val monday = LocalDate.of(2026, 12, 14)
        val s = snapshot(sunday, monday, today, today.minusDays(10))

        assertEquals(2, s.daysReadThisWeek(today, firstDayOfWeek = DayOfWeek.MONDAY))
        assertEquals(3, s.daysReadThisWeek(today, firstDayOfWeek = DayOfWeek.SUNDAY))
    }

    // endregion

    // region Store

    @Test
    fun store_startsSignedOut() {
        assertEquals(WidgetSnapshot.SignedOut, ReadingWidgetStore(FakeSharedPreferences()).load())
    }

    @Test
    fun store_roundTripsTheDaysRead_asAfterAnAppRestart() {
        val prefs = FakeSharedPreferences()
        ReadingWidgetStore(prefs).save(snapshot(today, today.minusDays(1)), today)

        assertEquals(snapshot(today, today.minusDays(1)), ReadingWidgetStore(prefs).load())
    }

    @Test
    fun store_keepsOnlyTheRecentHistory() {
        val old = today.minusDays(WIDGET_HISTORY_DAYS + 1)
        val store = ReadingWidgetStore(FakeSharedPreferences())

        store.save(snapshot(today, old), today)

        assertEquals(snapshot(today), store.load())
    }

    @Test
    fun store_savingASignedOutSnapshot_forgetsTheDays() {
        val store = ReadingWidgetStore(FakeSharedPreferences())
        store.save(snapshot(today), today)

        store.save(WidgetSnapshot.SignedOut, today)

        assertEquals(WidgetSnapshot.SignedOut, store.load())
    }

    @Test
    fun store_clear_forgetsTheDays() {
        val store = ReadingWidgetStore(FakeSharedPreferences())
        store.save(snapshot(today), today)

        store.clear()

        assertEquals(WidgetSnapshot.SignedOut, store.load())
    }

    // endregion
}
