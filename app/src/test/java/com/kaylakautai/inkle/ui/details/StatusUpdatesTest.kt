package com.kaylakautai.inkle.ui.details

import com.google.firebase.Timestamp
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.ui.details.update.finishedOn
import com.kaylakautai.inkle.model.BookStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fields written when a saved book changes status. */
class StatusUpdatesTest {

    private val started = Timestamp(1_000_000L, 0)
    private val finished = Timestamp(2_000_000L, 0)
    private val chosen = finishedOn(2025, 3, 5)

    @Test
    fun wantToRead_clearsProgressAndRating() {
        val updates = statusUpdates(BookStatus.LIBRARY, null, null, null, startPage = 50)

        assertTrue(StoredBook.CURRENT_PAGE in updates)
        assertNull(updates[StoredBook.CURRENT_PAGE])
        assertTrue(StoredBook.RATING in updates)
        assertNull(updates[StoredBook.RATING])
    }

    @Test
    fun wantToRead_ignoresAStartPage() {
        val updates = statusUpdates(BookStatus.LIBRARY, null, null, null, startPage = 50)

        assertNull(updates[StoredBook.CURRENT_PAGE])
    }

    @Test
    fun reading_withAStartPage_savesThatPage() {
        val updates = statusUpdates(BookStatus.READING, started, null, null, startPage = 42)

        assertEquals(42, updates[StoredBook.CURRENT_PAGE])
    }

    @Test
    fun reading_withoutAStartPage_leavesProgressAlone() {
        val updates = statusUpdates(BookStatus.READING, started, null, null, startPage = null)

        assertFalse(StoredBook.CURRENT_PAGE in updates)
        assertFalse(StoredBook.RATING in updates)
    }

    @Test
    fun reading_carriesTheTimesThrough() {
        val updates = statusUpdates(BookStatus.READING, started, null, null, startPage = null)

        assertEquals(started, updates[StoredBook.STARTED_READING])
        assertNull(updates[StoredBook.FINISHED_READING])
        assertNull(updates[StoredBook.FINISHED_ON])
    }

    @Test
    fun finished_savesTheTimesAndTheDisplayDate() {
        val updates = statusUpdates(BookStatus.FINISHED, started, finished, chosen, startPage = null)

        assertEquals(started, updates[StoredBook.STARTED_READING])
        assertEquals(finished, updates[StoredBook.FINISHED_READING])
        assertEquals("05/03/2025", updates[StoredBook.FINISHED_ON])
        assertFalse(StoredBook.CURRENT_PAGE in updates)
        assertFalse(StoredBook.RATING in updates)
    }

    @Test
    fun finished_withoutADate_savesNoDisplayDate() {
        val updates = statusUpdates(BookStatus.FINISHED, started, finished, null, startPage = null)

        assertTrue(StoredBook.FINISHED_ON in updates)
        assertNull(updates[StoredBook.FINISHED_ON])
        assertTrue(StoredBook.DID_NOT_FINISH in updates)
        assertNull(updates[StoredBook.DID_NOT_FINISH])
    }

    @Test
    fun didNotFinish_setsFlag_clearsFinishAndRating_andLeavesProgressAlone() {
        val updates = statusUpdates(BookStatus.DID_NOT_FINISH, started, null, null, startPage = null)

        assertEquals(true, updates[StoredBook.DID_NOT_FINISH])
        assertEquals(started, updates[StoredBook.STARTED_READING])
        assertNull(updates[StoredBook.FINISHED_READING])
        assertNull(updates[StoredBook.FINISHED_ON])
        assertTrue(StoredBook.RATING in updates)
        assertNull(updates[StoredBook.RATING])
        assertFalse(StoredBook.CURRENT_PAGE in updates)
    }
}
