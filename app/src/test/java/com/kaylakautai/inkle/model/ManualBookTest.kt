package com.kaylakautai.inkle.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualBookTest {

    @Test
    fun newId_hasThePrefix_andIsAManualId() {
        val id = newManualBookId()

        assertTrue(id.startsWith(MANUAL_ID_PREFIX))
        assertTrue(id.isManualBookId())
    }

    @Test
    fun newIds_areUnique() {
        val ids = List(200) { newManualBookId() }.toSet()

        assertEquals(200, ids.size)
    }

    @Test
    fun newId_fitsTheRulesLimitOfOneHundredCharacters() {
        // firestore.rules: google_book_id is 1 to 100 characters.
        assertEquals(43, newManualBookId().length)
    }

    @Test
    fun googleVolumeIds_areNotManualIds() {
        assertFalse("gb-emma".isManualBookId())
        assertFalse("Xy12AbCd".isManualBookId())
        assertFalse("".isManualBookId())
    }

    @Test
    fun prefixMatchIsCaseSensitive() {
        assertFalse("MANUAL:123".isManualBookId())
    }
}
