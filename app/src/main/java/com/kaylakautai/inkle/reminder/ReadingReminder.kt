package com.kaylakautai.inkle.reminder

import com.kaylakautai.inkle.widget.WidgetSnapshot
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The reader's daily reading reminder choice: whether it's on and the local wall-clock time
 * ([hour] 0-23, [minute] 0-59) it should nudge them.
 */
data class ReminderSetting(
    val enabled: Boolean = false,
    val hour: Int = DEFAULT_HOUR,
    val minute: Int = DEFAULT_MINUTE
) {
    companion object {
        /** 8:00 PM — a sensible evening default when the reader first turns reminders on. */
        const val DEFAULT_HOUR = 20
        const val DEFAULT_MINUTE = 0

        /** Builds a valid setting from persisted values, falling back to defaults if out of range. */
        fun fromStored(enabled: Boolean, hour: Int, minute: Int): ReminderSetting = ReminderSetting(
            enabled = enabled,
            hour = hour.takeIf { it in 0..23 } ?: DEFAULT_HOUR,
            minute = minute.takeIf { it in 0..59 } ?: DEFAULT_MINUTE
        )
    }
}

/**
 * Schedules or cancels the daily reading reminder. Behind an interface so ViewModels can be
 * tested without WorkManager.
 */
interface ReadingReminderScheduler {
    /** Schedules the next reminder for [hour]:[minute], replacing any existing one. */
    fun schedule(hour: Int, minute: Int)

    /** Ensures a reminder is scheduled for [hour]:[minute], leaving an existing one untouched. */
    fun ensureScheduled(hour: Int, minute: Int)

    /** Cancels any scheduled reminder. */
    fun cancel()
}

/**
 * Whether a reminder notification should go out today: only when reminders are on, someone is
 * signed in, and they haven't already logged reading on [today].
 */
internal fun shouldSendReadingReminder(
    setting: ReminderSetting,
    snapshot: WidgetSnapshot,
    today: LocalDate
): Boolean = setting.enabled && snapshot.signedIn && today !in snapshot.readDays

/**
 * How long from [now] until the next reminder at [hour]:[minute] in [now]'s time zone.
 *
 * When [allowToday] is true (as when the reader turns reminders on or changes the time), today's
 * time is used if it is still ahead of [now]; otherwise it moves to tomorrow. When [allowToday]
 * is false (as when a finished run queues the next day's reminder), it always picks tomorrow so
 * minor timer slack can never send two reminders on the same day. Computing against [ZonedDateTime]
 * handles daylight-saving transitions automatically.
 */
internal fun delayUntilNextReminder(
    now: ZonedDateTime,
    hour: Int,
    minute: Int,
    allowToday: Boolean = true
): Duration {
    val targetTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    val todayTarget = now.toLocalDate().atTime(targetTime).atZone(now.zone)
    val next = if (allowToday && todayTarget.isAfter(now)) {
        todayTarget
    } else {
        now.toLocalDate().plusDays(1).atTime(targetTime).atZone(now.zone)
    }
    return Duration.between(now, next).coerceAtLeast(Duration.ZERO)
}

/** Formats [hour]:[minute] for display in Settings, honouring the phone's 12/24-hour clock. */
internal fun formatReminderTime(
    hour: Int,
    minute: Int,
    is24Hour: Boolean,
    locale: Locale = Locale.getDefault()
): String {
    val time = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    val pattern = if (is24Hour) "HH:mm" else "h:mm a"
    return time.format(DateTimeFormatter.ofPattern(pattern, locale))
}

/**
 * One scheduled check of the daily reading reminder. Sends nothing if disabled, signed out,
 * already read on [today], or lacking notification permission; while enabled, always queues
 * tomorrow's check so the schedule stays alive.
 */
internal fun runReadingReminder(
    setting: ReminderSetting,
    snapshot: WidgetSnapshot,
    today: LocalDate,
    canNotify: () -> Boolean,
    postNotification: () -> Unit,
    scheduleTomorrow: (hour: Int, minute: Int) -> Unit
) {
    if (!setting.enabled) return
    if (shouldSendReadingReminder(setting, snapshot, today) && canNotify()) {
        postNotification()
    }
    scheduleTomorrow(setting.hour, setting.minute)
}
