package com.kaylakautai.inkle.ui.details

import androidx.annotation.StringRes
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.ui.components.DialogChoice
import com.kaylakautai.inkle.ui.components.DialogFinishedDate
import com.kaylakautai.inkle.ui.components.DialogStartPage
import com.kaylakautai.inkle.ui.components.DialogState
import com.kaylakautai.inkle.ui.details.update.FinishedOn
import com.kaylakautai.inkle.ui.details.update.FinishedParts
import com.kaylakautai.inkle.ui.details.update.MIN_FINISHED_YEAR
import com.kaylakautai.inkle.ui.details.update.currentFinishedParts
import com.kaylakautai.inkle.ui.details.update.maxFinishedYear
import com.kaylakautai.inkle.ui.details.update.toFinishedOn
import java.time.Clock

/** What was picked in the status dialog. [finishedOn] only for Finished, [startPage] only for Reading. */
internal data class StatusPick(
    val status: BookStatus,
    val finishedOn: FinishedOn? = null,
    val startPage: Int? = null
)

/**
 * The dialog that asks for a book's status (Want to read, Reading, Finished): Reading also asks
 * for the page the reader is on, Finished for the finish date. Shared by the screens that put a
 * book on the shelf or change its status, so it asks the same way everywhere.
 *
 * It holds what is being picked, shows itself through [showDialog], and calls [onPick] once with
 * the result (after closing the dialog through [dismissDialog]). Cancelling just closes it.
 */
internal class StatusPicker(
    private val clock: Clock,
    private val getString: (Int) -> String,
    private val showDialog: (DialogState) -> Unit,
    private val dismissDialog: () -> Unit,
    private val onPick: (StatusPick) -> Unit
) {
    private var title: Int = R.string.details_add_shelf
    private var current: BookStatus? = null

    private var year: Int = 0
    private var month: Int? = null
    private var day: String = ""
    private var dayError: Boolean = false
    private var pickingFinished: Boolean = false
    private var startPage: String = ""
    private var startPageError: Boolean = false
    private var pickingReading: Boolean = false

    /**
     * Shows the dialog. [current] is the status to mark as selected (null for a book not yet on
     * the shelf). [finished] is the date to start from when the book is already Finished.
     */
    fun open(@StringRes title: Int, current: BookStatus?, finished: FinishedParts? = null) {
        this.title = title
        this.current = current
        val alreadyFinished = finished != null
        val parts = finished ?: currentFinishedParts(clock)
        year = parts.year
        month = if (alreadyFinished) parts.month else null
        day = if (alreadyFinished) parts.day else ""
        dayError = false
        pickingFinished = alreadyFinished
        startPage = ""
        startPageError = false
        pickingReading = false
        publish()
    }

    private fun publish() {
        val selected = when {
            pickingFinished -> BookStatus.FINISHED
            pickingReading -> BookStatus.READING
            else -> current
        }
        val confirming = pickingFinished || pickingReading
        showDialog(
            DialogState(
                title = getString(title),
                choices = listOf(
                    choice(BookStatus.LIBRARY, R.string.home_filter_want_to_read, selected),
                    choice(BookStatus.READING, R.string.home_filter_reading, selected),
                    choice(BookStatus.FINISHED, R.string.home_filter_finished, selected),
                    choice(BookStatus.DID_NOT_FINISH, R.string.home_filter_dnf, selected)
                ),
                finishedDate = if (pickingFinished) finishedDateField() else null,
                startPage = if (pickingReading) startPageField() else null,
                primaryButtonText = if (confirming) getString(R.string.update_save) else null,
                onPrimaryClick = { if (pickingReading) confirmReading() else confirmFinished() },
                secondaryButtonText = getString(R.string.update_cancel),
                onSecondaryClick = { dismissDialog() },
                onDismissRequest = { dismissDialog() }
            )
        )
    }

    private fun finishedDateField() = DialogFinishedDate(
        year = year,
        maxYear = maxFinishedYear(clock),
        month = month,
        day = day,
        dayError = dayError,
        onYearChanged = ::onYearChanged,
        onMonthChanged = ::onMonthChanged,
        onDayChanged = ::onDayChanged
    )

    private fun startPageField() = DialogStartPage(
        value = startPage,
        error = if (startPageError) getString(R.string.details_start_page_error) else null,
        onValueChange = ::onStartPageChanged
    )

    private fun choice(status: BookStatus, label: Int, selected: BookStatus?) = DialogChoice(
        text = getString(label),
        selected = status == selected,
        onClick = {
            when (status) {
                BookStatus.FINISHED -> selectFinished()
                BookStatus.READING -> selectReading()
                // Nothing more to ask: picked as soon as it's chosen.
                BookStatus.LIBRARY, BookStatus.DID_NOT_FINISH -> pick(StatusPick(status))
            }
        }
    )

    private fun pick(pick: StatusPick) {
        dismissDialog()
        onPick(pick)
    }

    private fun selectReading() {
        pickingReading = true
        pickingFinished = false
        startPageError = false
        publish()
    }

    private fun selectFinished() {
        if (year == 0) year = maxFinishedYear(clock)
        pickingFinished = true
        pickingReading = false
        dayError = false
        publish()
    }

    private fun onStartPageChanged(input: String) {
        startPage = input.filter(Char::isDigit).take(6)
        startPageError = false
        publish()
    }

    private fun confirmReading() {
        // A blank field is "at the beginning". A typed page must be inside the stored range.
        val page = startPage.toIntOrNull()?.takeIf { it in 1..StoredBook.MAX_PAGE }
        if (startPage.isNotEmpty() && page == null) {
            startPageError = true
            publish()
            return
        }
        pick(StatusPick(BookStatus.READING, startPage = page))
    }

    private fun onYearChanged(newYear: Int) {
        year = newYear.coerceIn(MIN_FINISHED_YEAR, maxFinishedYear(clock))
        dayError = false
        publish()
    }

    private fun onMonthChanged(newMonth: Int?) {
        month = newMonth
        if (newMonth == null) day = ""
        dayError = false
        publish()
    }

    private fun onDayChanged(input: String) {
        day = input.filter(Char::isDigit).take(2)
        dayError = false
        publish()
    }

    private fun confirmFinished() {
        val finished = FinishedParts(year = year, month = month, day = day).toFinishedOn()
        if (finished == null) {
            dayError = true
            publish()
            return
        }
        pick(StatusPick(BookStatus.FINISHED, finishedOn = finished))
    }
}
