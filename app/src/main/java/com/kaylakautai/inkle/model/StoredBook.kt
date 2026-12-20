package com.kaylakautai.inkle.model

/*
 * google_book_id holds a Google Books volume id, or for a book added by hand a [newManualBookId]
 * ("manual:" + UUID). The field name is kept as it is; see [isManualBookId].
 */
internal object StoredBook {
    const val TITLE = "title"
    const val AUTHORS = "authors"
    const val PAGE_COUNT = "page_count"
    const val CURRENT_PAGE = "current_page"
    const val NOTES = "notes"
    const val RATING = "rating"
    const val STARTED_READING = "started_reading"
    const val FINISHED_READING = "finished_reading"
    const val FINISHED_ON = "finished_on"
    const val DID_NOT_FINISH = "did_not_finish"
    const val USER_ID = "user_id"
    const val GOOGLE_BOOK_ID = "google_book_id"

    /** Must match the authors list limit in firestore.rules. */
    const val MAX_AUTHORS = 10

    /** The highest page a book can have, or be on. Must match firestore.rules. */
    const val MAX_PAGE = 100_000

    val fields = listOf(
        TITLE,
        AUTHORS,
        PAGE_COUNT,
        CURRENT_PAGE,
        NOTES,
        RATING,
        STARTED_READING,
        FINISHED_READING,
        FINISHED_ON,
        DID_NOT_FINISH,
        USER_ID,
        GOOGLE_BOOK_ID
    )
}

internal fun MBook.toStoredDocument(): Map<String, Any> = buildMap {
    putText(StoredBook.TITLE, title, TextLimits.TITLE)
    authors
        ?.map { it.trim().limitTo(TextLimits.AUTHOR_NAME) }
        ?.filter { it.isNotEmpty() }
        ?.take(StoredBook.MAX_AUTHORS)
        ?.takeIf { it.isNotEmpty() }
        ?.let { put(StoredBook.AUTHORS, it) }
    pageCount?.takeIf { it > 0 }?.let { put(StoredBook.PAGE_COUNT, it) }
    currentPage?.takeIf { it > 0 }?.let { put(StoredBook.CURRENT_PAGE, it) }
    putText(StoredBook.GOOGLE_BOOK_ID, googleBookId)
    putText(StoredBook.USER_ID, userId)
    startedReading?.let { put(StoredBook.STARTED_READING, it) }
    finishedReading?.let { put(StoredBook.FINISHED_READING, it) }
    putText(StoredBook.FINISHED_ON, finishedOn)
    if (didNotFinish) put(StoredBook.DID_NOT_FINISH, true)
    putText(StoredBook.NOTES, notes)
    rating?.takeIf { it in 1.0..5.0 }?.let { put(StoredBook.RATING, it) }
}

private fun MutableMap<String, Any>.putText(key: String, value: String?, max: Int = Int.MAX_VALUE) {
    value?.takeIf { it.isNotBlank() }?.let { put(key, it.limitTo(max)) }
}

/**
 * The fields of a stored book ([data]) to remove so firestore.rules accept it again: ones the
 * app no longer uses, and optional ones an older version stored as placeholders (null, empty
 * text, a 0 rating or page). The rules check the whole document on every update, so while any
 * of these remain, no change to the book can be saved, not even its page after a session.
 * Required fields are never listed: removing them wouldn't make the book valid.
 */
internal fun invalidStoredBookFields(data: Map<String, Any?>): List<String> =
    data.mapNotNull { (key, value) ->
        key.takeIf { isUnusedOrPlaceholder(it, value) }
    }

private val requiredBookFields = setOf(StoredBook.USER_ID, StoredBook.GOOGLE_BOOK_ID)

private fun isUnusedOrPlaceholder(key: String, value: Any?): Boolean = when {
    key in requiredBookFields -> false
    key !in StoredBook.fields -> true
    value == null -> true
    value is String -> value.isBlank()
    key == StoredBook.RATING -> (value as? Number)?.toDouble()?.let { it !in 1.0..5.0 } ?: true
    key == StoredBook.PAGE_COUNT || key == StoredBook.CURRENT_PAGE ->
        (value as? Number)?.toLong()?.let { it !in 1..StoredBook.MAX_PAGE.toLong() } ?: true
    key == StoredBook.DID_NOT_FINISH -> value != true
    else -> false
}
