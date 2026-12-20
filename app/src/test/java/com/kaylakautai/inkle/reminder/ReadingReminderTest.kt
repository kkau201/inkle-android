package com.kaylakautai.inkle.reminder

import com.kaylakautai.inkle.widget.WidgetSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class ReadingReminderTest {

    private val today = LocalDate.of(2026, Month.DECEMBER, 20)
    private val auckland = ZoneId.of("Pacific/Auckland")

    // region ReminderSetting

    @Test
    fun fromStored_keepsValidTime() {
        assertEquals(
            ReminderSetting(enabled = true, hour = 7, minute = 45),
            ReminderSetting.fromStored(enabled = true, hour = 7, minute = 45)
        )
    }

    @Test
    fun fromStored_outOfRangeValues_fallBackToDefaults() {
        assertEquals(
            ReminderSetting(enabled = true, hour = ReminderSetting.DEFAULT_HOUR, minute = ReminderSetting.DEFAULT_MINUTE),
            ReminderSetting.fromStored(enabled = true, hour = 25, minute = -1)
        )
    }

    // endregion

    // region Rules: shouldSendReadingReminder

    @Test
    fun shouldSend_whenEnabledSignedInAndNotReadToday_isTrue() {
        val snapshot = WidgetSnapshot(signedIn = true, readDays = setOf(today.minusDays(1)))

        assertTrue(shouldSendReadingReminder(ReminderSetting(enabled = true), snapshot, today))
    }

    @Test
    fun shouldSend_whenAlreadyReadToday_isFalse() {
        val snapshot = WidgetSnapshot(signedIn = true, readDays = setOf(today))

        assertFalse(shouldSendReadingReminder(ReminderSetting(enabled = true), snapshot, today))
    }

    @Test
    fun shouldSend_whenSignedOut_isFalse() {
        assertFalse(shouldSendReadingReminder(ReminderSetting(enabled = true), WidgetSnapshot.SignedOut, today))
    }

    @Test
    fun shouldSend_whenDisabled_isFalse() {
        val snapshot = WidgetSnapshot(signedIn = true, readDays = emptySet())

        assertFalse(shouldSendReadingReminder(ReminderSetting(enabled = false), snapshot, today))
    }

    // endregion

    // region Delay calculation

    @Test
    fun delay_beforeTodaysTime_schedulesToday() {
        val now = ZonedDateTime.of(2026, 12, 20, 14, 30, 0, 0, auckland)

        val delay = delayUntilNextReminder(now, hour = 20, minute = 0, allowToday = true)

        assertEquals(Duration.ofHours(5).plusMinutes(30), delay)
    }

    @Test
    fun delay_atOrAfterTodaysTime_schedulesTomorrow() {
        val exact = ZonedDateTime.of(2026, 12, 20, 20, 0, 0, 0, auckland)
        val after = ZonedDateTime.of(2026, 12, 20, 21, 15, 0, 0, auckland)

        assertEquals(Duration.ofHours(24), delayUntilNextReminder(exact, hour = 20, minute = 0, allowToday = true))
        assertEquals(
            Duration.ofHours(22).plusMinutes(45),
            delayUntilNextReminder(after, hour = 20, minute = 0, allowToday = true)
        )
    }

    @Test
    fun delay_afterRunning_alwaysSchedulesTomorrowEvenWithEarlyTimerSlack() {
        // If WorkManager wakes up 30 seconds early, rescheduling must still pick tomorrow.
        val slightlyEarly = ZonedDateTime.of(2026, 12, 20, 19, 59, 30, 0, auckland)

        val delay = delayUntilNextReminder(slightlyEarly, hour = 20, minute = 0, allowToday = false)

        assertEquals(Duration.ofHours(24).plusSeconds(30), delay)
    }

    @Test
    fun delay_acrossDstSpringForward_keepsTheSameWallClockTime() {
        // New Zealand springs forward on 27 Sep 2026 (23-hour day).
        val before = ZonedDateTime.of(2026, 9, 26, 20, 0, 0, 0, auckland)

        val delay = delayUntilNextReminder(before, hour = 20, minute = 0, allowToday = false)

        assertEquals(Duration.ofHours(23), delay)
    }

    @Test
    fun delay_acrossDstFallBack_keepsTheSameWallClockTime() {
        // New Zealand falls back on 5 Apr 2026 (25-hour day).
        val before = ZonedDateTime.of(2026, 4, 4, 20, 0, 0, 0, auckland)

        val delay = delayUntilNextReminder(before, hour = 20, minute = 0, allowToday = false)

        assertEquals(Duration.ofHours(25), delay)
    }

    // endregion

    // region Time formatting

    @Test
    fun formatTime_honours12And24HourClock() {
        assertEquals("20:00", formatReminderTime(20, 0, is24Hour = true, locale = Locale.US))
        assertEquals("08:05", formatReminderTime(8, 5, is24Hour = true, locale = Locale.US))
        assertEquals("8:00 PM", formatReminderTime(20, 0, is24Hour = false, locale = Locale.US))
        assertEquals("8:05 AM", formatReminderTime(8, 5, is24Hour = false, locale = Locale.US))
    }

    // endregion

    // region Worker orchestration

    @Test
    fun run_whenEnabledSignedInAndNotReadToday_notifiesAndSchedulesTomorrow() {
        var notified = 0
        var scheduled: Pair<Int, Int>? = null

        runReadingReminder(
            setting = ReminderSetting(enabled = true, hour = 20, minute = 30),
            snapshot = WidgetSnapshot(signedIn = true, readDays = emptySet()),
            today = today,
            canNotify = { true },
            postNotification = { notified++ },
            scheduleTomorrow = { h, m -> scheduled = h to m }
        )

        assertEquals(1, notified)
        assertEquals(20 to 30, scheduled)
    }

    @Test
    fun run_whenDisabled_neitherNotifiesNorReschedules() {
        var notified = 0
        var scheduled = false

        runReadingReminder(
            setting = ReminderSetting(enabled = false, hour = 20, minute = 0),
            snapshot = WidgetSnapshot(signedIn = true, readDays = emptySet()),
            today = today,
            canNotify = { true },
            postNotification = { notified++ },
            scheduleTomorrow = { _, _ -> scheduled = true }
        )

        assertEquals(0, notified)
        assertFalse(scheduled)
    }

    @Test
    fun run_whenAlreadyReadToday_skipsNotificationButSchedulesTomorrow() {
        var notified = 0
        var scheduled: Pair<Int, Int>? = null

        runReadingReminder(
            setting = ReminderSetting(enabled = true, hour = 19, minute = 15),
            snapshot = WidgetSnapshot(signedIn = true, readDays = setOf(today)),
            today = today,
            canNotify = { true },
            postNotification = { notified++ },
            scheduleTomorrow = { h, m -> scheduled = h to m }
        )

        assertEquals(0, notified)
        assertEquals(19 to 15, scheduled)
    }

    @Test
    fun run_whenSignedOut_skipsNotificationButKeepsScheduleForWhenTheyReturn() {
        var notified = 0
        var scheduled: Pair<Int, Int>? = null

        runReadingReminder(
            setting = ReminderSetting(enabled = true, hour = 20, minute = 0),
            snapshot = WidgetSnapshot.SignedOut,
            today = today,
            canNotify = { true },
            postNotification = { notified++ },
            scheduleTomorrow = { h, m -> scheduled = h to m }
        )

        assertEquals(0, notified)
        assertEquals(20 to 0, scheduled)
    }

    @Test
    fun run_withoutNotificationPermission_skipsNotificationButSchedulesTomorrow() {
        var notified = 0
        var scheduled: Pair<Int, Int>? = null

        runReadingReminder(
            setting = ReminderSetting(enabled = true, hour = 20, minute = 0),
            snapshot = WidgetSnapshot(signedIn = true, readDays = emptySet()),
            today = today,
            canNotify = { false },
            postNotification = { notified++ },
            scheduleTomorrow = { h, m -> scheduled = h to m }
        )

        assertEquals(0, notified)
        assertEquals(20 to 0, scheduled)
    }

    // endregion
}
