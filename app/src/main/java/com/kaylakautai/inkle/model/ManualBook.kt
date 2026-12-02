package com.kaylakautai.inkle.model

import java.util.UUID

/**
 * A book added by hand has no Google Books id, so it gets one of its own. It is stored in the
 * same `google_book_id` field as a Google id, which is why it is prefixed: anything that would
 * ask Google Books about a saved book must check [isManualBookId] first.
 */
internal const val MANUAL_ID_PREFIX = "manual:"

/** A new id for a manually added book: the prefix and a random UUID (43 characters). */
internal fun newManualBookId(): String = MANUAL_ID_PREFIX + UUID.randomUUID()

/** Whether this saved book id was made by [newManualBookId] rather than come from Google Books. */
internal fun String.isManualBookId(): Boolean = startsWith(MANUAL_ID_PREFIX)
