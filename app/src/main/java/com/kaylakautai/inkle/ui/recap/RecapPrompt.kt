package com.kaylakautai.inkle.ui.recap

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.Month
import javax.inject.Inject

/** Home offers the year's receipt from this day of December... */
internal const val RECAP_PROMPT_START_DAY = 1

/** ...until this day of the following January. */
internal const val RECAP_PROMPT_END_DAY = 7

/**
 * The year whose receipt Home offers on [today], or null outside the window. December offers
 * the year that's ending; the first days of January offer the year that just ended, for readers
 * who look back after the new year.
 */
internal fun recapPromptYear(today: LocalDate): Int? = when {
    today.month == Month.DECEMBER && today.dayOfMonth >= RECAP_PROMPT_START_DAY -> today.year
    today.month == Month.JANUARY && today.dayOfMonth <= RECAP_PROMPT_END_DAY -> today.year - 1
    else -> null
}

/**
 * Which years' receipt prompts have been closed (or opened) on this device, so each year's
 * prompt goes away for good once it has been dealt with.
 */
class RecapPromptDismissals(private val prefs: SharedPreferences) {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    fun isDismissed(year: Int): Boolean = prefs.getBoolean(key(year), false)

    fun dismiss(year: Int) {
        prefs.edit { putBoolean(key(year), true) }
    }

    private fun key(year: Int) = "dismissed_$year"

    internal companion object {
        const val PREFS_NAME = "recap_prompt"
    }
}
