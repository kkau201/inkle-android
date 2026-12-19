package com.kaylakautai.inkle.ui.session

import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.testing.TestData
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Month

/** The log form: opening and closing it, what can be typed into it, the date, and how progress is recorded. */
class SessionViewModelLogFormTest : SessionViewModelTestBase() {

    // region Opening and closing

    @Test
    fun onStartLog_opensEmptyFormDatedToday() = runTest {
        viewModel.onLoad()
        viewModel.onPagesChanged("0")
        viewModel.onNoteChanged("left over")
        viewModel.onSaveSession() // rejected: leaves a pages error behind
        assertEquals(PagesError.MISSING, state.pagesError)
        viewModel.onYearChanged(2001)

        viewModel.onStartLog()

        assertTrue(state.logging)
        assertFalse(state.changingDate)
        assertEquals("", state.pagesInput)
        assertEquals("", state.noteInput)
        assertEquals(todayYear, state.year)
        assertFalse(state.bookError || state.dateError)
        assertNull(state.pagesError)
    }

    @Test
    fun onCancelLog_closesAndClearsForm() = runTest {
        fillValidLog(note = "Chapter 3")
        viewModel.onChangeDay()

        viewModel.onCancelLog()

        assertFalse(state.logging)
        assertFalse(state.changingDate)
        assertEquals("", state.pagesInput)
        assertEquals("", state.noteInput)
        assertNothingSaved()
    }

    // endregion

    // region Typing

    @Test
    fun onPagesChanged_pagesRead_keepsOnlyDigitsUpToFive() {
        viewModel.onPagesChanged("1a2-3 45678")

        assertEquals("12345", state.pagesInput)
    }

    @Test
    fun onPagesChanged_pageReached_allowsSixDigits() {
        viewModel.onLogByChanged(SessionLogBy.REACHED)

        viewModel.onPagesChanged("1234567")

        assertEquals("123456", state.pagesInput)
    }

    @Test
    fun onNoteChanged_isLimitedToSessionNoteLength() {
        viewModel.onNoteChanged("x".repeat(TextLimits.SESSION_NOTE + 20))

        assertEquals(TextLimits.SESSION_NOTE, state.noteInput.length)
    }

    @Test
    fun editingAField_clearsItsError() = runTest {
        givenSavedBooks(emptyList())
        viewModel.onLoad()
        viewModel.onDayChanged("")
        viewModel.onSaveSession()

        viewModel.onBookSelected(TestData.readingBook.googleBookId!!)
        viewModel.onPagesChanged("5")
        viewModel.onDayChanged("1")

        assertFalse(state.bookError || state.dateError)
        assertNull(state.pagesError)
    }

    // endregion

    // region The date

    @Test
    fun onStartLog_atTheTurnOfTheYear_knowsTodayAndTheLatestYear() = runTest {
        clock.set(2026, Month.DECEMBER, 31, hour = 23, minute = 30)
        viewModel.onLoad()

        viewModel.onStartLog()

        assertEquals(2026, state.todayYear)
        assertEquals(12, state.todayMonth)
        assertEquals("31", state.todayDay)
        assertTrue(state.isToday)
        assertEquals(2026, state.maxYear)

        // Picking another year makes it a different day from today.
        viewModel.onChangeDay()
        viewModel.onYearChanged(2025)
        assertFalse(state.isToday)
    }

    @Test
    fun onDayChanged_keepsOnlyTwoDigits() {
        viewModel.onDayChanged("3x15")

        assertEquals("31", state.day)
    }

    @Test
    fun onYearChanged_isClampedToAllowedRange() {
        viewModel.onYearChanged(1850)
        assertEquals(1900, state.year)

        viewModel.onYearChanged(todayYear + 5)
        assertEquals(todayYear, state.year)
    }

    @Test
    fun onMonthChanged_clearingMonthAlsoClearsDay() {
        viewModel.onMonthChanged(null)

        assertNull(state.month)
        assertEquals("", state.day)
    }

    @Test
    fun onUseToday_resetsDateAndClosesDatePicker() {
        viewModel.onChangeDay()
        viewModel.onYearChanged(2001)
        viewModel.onMonthChanged(3)
        viewModel.onDayChanged("9")

        viewModel.onUseToday()

        assertFalse(state.changingDate)
        assertEquals(todayYear, state.year)
        assertEquals(todayMonth, state.month)
        assertEquals(todayDay.toString(), state.day)
    }

    // endregion

    // region How progress is recorded

    @Test
    fun percent_bookWithUnknownLength_fallsBackToPagesRead() = runTest {
        viewModel.onLoad()
        viewModel.onStartLog()
        viewModel.onBookSelected(TestData.readingBook.googleBookId!!)

        viewModel.onLogByChanged(SessionLogBy.PERCENT)

        assertEquals(SessionLogBy.PAGES, state.logBy)
    }

    @Test
    fun logBy_isRememberedForTheNextLog() = runTest {
        fillValidLog()
        viewModel.onLogByChanged(SessionLogBy.REACHED)
        viewModel.onCancelLog()

        viewModel.onStartLog()

        assertEquals(SessionLogBy.REACHED, state.logBy)
        assertEquals("", state.pagesInput)
    }

    @Test
    fun onLogByChanged_clearsTheEntryAndItsError() = runTest {
        fillValidLog(pages = "0")
        viewModel.onSaveSession()

        viewModel.onLogByChanged(SessionLogBy.REACHED)

        assertEquals("", state.pagesInput)
        assertNull(state.pagesError)
    }

    // endregion
}
