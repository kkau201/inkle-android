package com.kaylakautai.inkle.ui.details

import com.google.firebase.Timestamp
import com.kaylakautai.inkle.ui.details.update.FinishedOn
import com.kaylakautai.inkle.ui.model.BookStatus

/**
 * When a book was started and finished, for saving it as [status].
 *
 * [savedStarted] and [savedFinished] are what the book already has (null when it isn't saved
 * yet). [finishedOn] is the date the reader chose, if any; [now] is the time of the change.
 * Returns (started, finished); a book that isn't being read has no start, and only a finished
 * book has a finish time.
 */
internal fun readingTimes(
    status: BookStatus,
    savedStarted: Timestamp?,
    savedFinished: Timestamp?,
    finishedOn: FinishedOn?,
    now: Timestamp
): Pair<Timestamp?, Timestamp?> {
    val finishedTime = finishedOn?.toTimestamp()
    val started = when {
        status == BookStatus.LIBRARY -> null
        savedStarted != null -> savedStarted
        else -> finishedTime ?: now
    }
    val finished = if (status == BookStatus.FINISHED) {
        finishedTime ?: savedFinished ?: now
    } else {
        null
    }
    return started to finished
}
