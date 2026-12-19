package com.kaylakautai.inkle.ui.recap

import com.kaylakautai.inkle.testing.FakeSharedPreferences
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecapPromptTest {

    @Test
    fun window_opensOnDecember1_forThatYear() {
        assertNull(recapPromptYear(LocalDate.of(2026, 11, 30)))
        assertEquals(2026, recapPromptYear(LocalDate.of(2026, 12, 1)))
        assertEquals(2026, recapPromptYear(LocalDate.of(2026, 12, 31)))
    }

    @Test
    fun window_runsToJanuary7_forTheYearThatEnded() {
        assertEquals(2026, recapPromptYear(LocalDate.of(2027, 1, 1)))
        assertEquals(2026, recapPromptYear(LocalDate.of(2027, 1, 7)))
        assertNull(recapPromptYear(LocalDate.of(2027, 1, 8)))
    }

    @Test
    fun window_isClosedTheRestOfTheYear() {
        assertNull(recapPromptYear(LocalDate.of(2026, 6, 15)))
        assertNull(recapPromptYear(LocalDate.of(2026, 11, 30)))
    }

    @Test
    fun dismissals_areRememberedPerYear() {
        val prefs = FakeSharedPreferences()
        val dismissals = RecapPromptDismissals(prefs)
        assertFalse(dismissals.isDismissed(2026))

        dismissals.dismiss(2026)

        assertTrue(dismissals.isDismissed(2026))
        assertFalse(dismissals.isDismissed(2027))
        // A fresh instance over the same storage, as after the app restarts.
        assertTrue(RecapPromptDismissals(prefs).isDismissed(2026))
    }
}
