package com.kaylakautai.inkle.widget

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.kaylakautai.inkle.ui.session.WeeklyDayStatus
import com.kaylakautai.inkle.ui.session.weeklyStatusFor
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject

/** How many days back the widget keeps; enough for any streak it's likely to show. */
internal const val WIDGET_HISTORY_DAYS = 120L

/**
 * What the home screen widget knows: whether someone is signed in, and the days they read. The
 * widget runs apart from the app and has no Firestore, so the app writes this down whenever the
 * reader's sessions change (see [ReadingWidgetUpdater]) and the widget draws from it.
 */
data class WidgetSnapshot(
    val signedIn: Boolean,
    val readDays: Set<LocalDate>
) {
    /** The week containing [today], starting on [firstDayOfWeek], each day marked read or not. */
    internal fun week(
        today: LocalDate,
        firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY
    ): List<WeeklyDayStatus> = weeklyStatusFor(readDays, today, firstDayOfWeek)

    /** How many days in the week containing [today] have at least one reading session. */
    internal fun daysReadThisWeek(
        today: LocalDate,
        firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY
    ): Int = week(today, firstDayOfWeek).count { it.hasRead }

    /**
     * Days read in a row. Today counts when it's been read; if it hasn't yet, the streak is still
     * alive through yesterday, so it isn't shown as broken before the day is over.
     */
    fun streak(today: LocalDate): Int {
        var day = if (today in readDays) today else today.minusDays(1)
        var count = 0
        while (day in readDays) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    companion object {
        /** Nobody is signed in: the widget asks the reader to open the app. */
        val SignedOut = WidgetSnapshot(signedIn = false, readDays = emptySet())
    }
}

/** Keeps the [WidgetSnapshot] on the device, in its own preferences, for the widget to read. */
class ReadingWidgetStore(private val prefs: SharedPreferences) {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    fun load(): WidgetSnapshot {
        if (!prefs.getBoolean(KEY_SIGNED_IN, false)) return WidgetSnapshot.SignedOut
        val days = prefs.getStringSet(KEY_READ_DAYS, emptySet()).orEmpty()
            .mapNotNull { it.toLongOrNull()?.let(LocalDate::ofEpochDay) }
            .toSet()
        return WidgetSnapshot(signedIn = true, readDays = days)
    }

    /** Saves [snapshot], keeping only the last [WIDGET_HISTORY_DAYS] days up to [today]. */
    fun save(snapshot: WidgetSnapshot, today: LocalDate) {
        if (!snapshot.signedIn) {
            clear()
            return
        }
        val oldest = today.minusDays(WIDGET_HISTORY_DAYS)
        prefs.edit {
            putBoolean(KEY_SIGNED_IN, true)
            putStringSet(
                KEY_READ_DAYS,
                snapshot.readDays.filter { it >= oldest }.map { it.toEpochDay().toString() }.toSet()
            )
        }
    }

    /** Forgets everything, as when the reader signs out: nobody's reading shows on the home screen. */
    fun clear() {
        prefs.edit { clear() }
    }

    internal companion object {
        const val PREFS_NAME = "reading_widget"
        private const val KEY_SIGNED_IN = "signed_in"
        private const val KEY_READ_DAYS = "read_days"
    }
}
