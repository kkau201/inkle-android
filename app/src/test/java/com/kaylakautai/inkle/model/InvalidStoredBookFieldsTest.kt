package com.kaylakautai.inkle.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Finding the fields an older app version stored that firestore.rules now reject, which would
 * otherwise block every update to the book (including saving its page after a session).
 */
class InvalidStoredBookFieldsTest {

    private val valid: Map<String, Any?> = mapOf(
        StoredBook.USER_ID to "uid",
        StoredBook.GOOGLE_BOOK_ID to "gb-1",
        StoredBook.TITLE to "Tikanga",
        StoredBook.AUTHORS to listOf("Keri Opai"),
        StoredBook.PAGE_COUNT to 288L,
        StoredBook.CURRENT_PAGE to 54L,
        StoredBook.NOTES to "Loved it",
        StoredBook.RATING to 4.0,
        StoredBook.FINISHED_ON to "2026"
    )

    @Test
    fun aValidBook_needsNoRepair() {
        assertTrue(invalidStoredBookFields(valid).isEmpty())
    }

    @Test
    fun placeholdersFromOlderVersions_areRemoved() {
        // As found on real books: empty notes, a null finish date and a 0 rating.
        val legacy = valid + mapOf(
            StoredBook.NOTES to "",
            StoredBook.FINISHED_READING to null,
            StoredBook.RATING to 0.0
        )

        assertEquals(
            setOf(StoredBook.NOTES, StoredBook.FINISHED_READING, StoredBook.RATING),
            invalidStoredBookFields(legacy).toSet()
        )
    }

    @Test
    fun nullOptionalText_isRemoved() {
        assertEquals(listOf(StoredBook.NOTES), invalidStoredBookFields(valid + (StoredBook.NOTES to null)))
    }

    @Test
    fun pagesOutsideTheAllowedRange_areRemoved() {
        val bad = valid + mapOf(
            StoredBook.PAGE_COUNT to 0L,
            StoredBook.CURRENT_PAGE to (StoredBook.MAX_PAGE + 1).toLong()
        )

        assertEquals(
            setOf(StoredBook.PAGE_COUNT, StoredBook.CURRENT_PAGE),
            invalidStoredBookFields(bad).toSet()
        )
    }

    @Test
    fun fieldsTheAppNoLongerUses_areRemoved() {
        assertEquals(listOf("description"), invalidStoredBookFields(valid + ("description" to "Old blurb")))
    }

    @Test
    fun requiredFields_areNeverRemoved() {
        val blankRequired = valid + mapOf(StoredBook.USER_ID to "", StoredBook.GOOGLE_BOOK_ID to null)

        assertTrue(invalidStoredBookFields(blankRequired).isEmpty())
    }

    @Test
    fun didNotFinish_trueIsValid_falseIsRemoved() {
        assertTrue(invalidStoredBookFields(valid + (StoredBook.DID_NOT_FINISH to true)).isEmpty())
        assertEquals(
            listOf(StoredBook.DID_NOT_FINISH),
            invalidStoredBookFields(valid + (StoredBook.DID_NOT_FINISH to false))
        )
    }
}
