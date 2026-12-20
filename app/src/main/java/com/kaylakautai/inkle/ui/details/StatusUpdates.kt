package com.kaylakautai.inkle.ui.details

import com.google.firebase.Timestamp
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.ui.details.update.FinishedOn
import com.kaylakautai.inkle.model.BookStatus

/**
 * The fields to write when a saved book changes to [status]: its reading times (see
 * [readingTimes]), its finish date, and its progress.
 *
 * Going back to Want to read clears the page and the rating too. Otherwise a [startPage] is
 * saved only when one was given.
 */
internal fun statusUpdates(
    status: BookStatus,
    started: Timestamp?,
    finished: Timestamp?,
    finishedOn: FinishedOn?,
    startPage: Int?
): Map<String, Any?> {
    val updates = mutableMapOf<String, Any?>(
        StoredBook.STARTED_READING to started,
        StoredBook.FINISHED_READING to finished,
        StoredBook.FINISHED_ON to finishedOn?.display,
        StoredBook.DID_NOT_FINISH to true.takeIf { status == BookStatus.DID_NOT_FINISH }
    )
    if (status == BookStatus.LIBRARY) {
        // Back to Want to read: no progress, and no rating.
        updates[StoredBook.CURRENT_PAGE] = null
        updates[StoredBook.RATING] = null
    } else if (status == BookStatus.DID_NOT_FINISH) {
        // Keep the page reached, but ratings are for finished books only.
        updates[StoredBook.RATING] = null
    } else if (startPage != null) {
        updates[StoredBook.CURRENT_PAGE] = startPage
    }
    return updates
}
