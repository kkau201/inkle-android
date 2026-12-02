package com.kaylakautai.inkle.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import java.time.Instant
import java.time.ZoneId

data class MSession(
    val id: String? = null,
    val userId: String? = null,
    val googleBookId: String? = null,
    val title: String? = null,
    /** Pages read in this sitting. */
    val pages: Int? = null,
    /**
     * The page the reader reached by the end of it. Null for sessions logged before pages
     * were tracked.
     */
    val endPage: Int? = null,
    val note: String? = null,
    val readOn: String? = null,
    val readAt: Timestamp? = null
)

internal object StoredSession {
    const val USER_ID = "user_id"
    const val GOOGLE_BOOK_ID = "google_book_id"
    const val TITLE = "title"
    const val PAGES = "pages"
    const val END_PAGE = "end_page"
    const val NOTE = "note"
    const val READ_ON = "read_on"
    const val READ_AT = "read_at"

    /** The most pages one session can hold. Must match firestore.rules. */
    const val MAX_PAGES = 99_999

    val fields = listOf(USER_ID, GOOGLE_BOOK_ID, TITLE, PAGES, END_PAGE, NOTE, READ_ON, READ_AT)
}

/**
 * Newest day first. Within a day, the session that ended furthest into the book comes first
 * (readers only move forward), then the later [MSession.readAt], so sessions logged on the same
 * day keep their order. Sessions without an end page (logged before it was tracked) come last
 * in their day.
 */
internal fun List<MSession>.newestFirst(zone: ZoneId = ZoneId.systemDefault()): List<MSession> =
    sortedWith(
        compareByDescending<MSession> { it.readAt?.toLocalDate(zone) }
            .thenByDescending { it.endPage ?: 0 }
            .thenByDescending { it.readAt?.seconds ?: 0L }
            .thenByDescending { it.readAt?.nanoseconds ?: 0 }
    )

private fun Timestamp.toLocalDate(zone: ZoneId) =
    Instant.ofEpochSecond(seconds).atZone(zone).toLocalDate()

internal fun MSession.toStoredDocument(): Map<String, Any> = buildMap {
    userId?.takeIf { it.isNotBlank() }?.let { put(StoredSession.USER_ID, it) }
    googleBookId?.takeIf { it.isNotBlank() }?.let { put(StoredSession.GOOGLE_BOOK_ID, it) }
    title?.takeIf { it.isNotBlank() }?.let { put(StoredSession.TITLE, it.limitTo(TextLimits.TITLE)) }
    pages?.takeIf { it > 0 }?.let { put(StoredSession.PAGES, it) }
    endPage?.takeIf { it > 0 }?.let { put(StoredSession.END_PAGE, it) }
    note?.takeIf { it.isNotBlank() }?.let { put(StoredSession.NOTE, it) }
    readOn?.takeIf { it.isNotBlank() }?.let { put(StoredSession.READ_ON, it) }
    readAt?.let { put(StoredSession.READ_AT, it) }
}

internal fun DocumentSnapshot.toSession(): MSession {
    return MSession(
        id = id,
        userId = getString(StoredSession.USER_ID),
        googleBookId = getString(StoredSession.GOOGLE_BOOK_ID),
        title = getString(StoredSession.TITLE),
        pages = getLong(StoredSession.PAGES)?.toInt(),
        endPage = getLong(StoredSession.END_PAGE)?.toInt(),
        note = getString(StoredSession.NOTE),
        readOn = getString(StoredSession.READ_ON),
        readAt = getTimestamp(StoredSession.READ_AT)
    )
}
