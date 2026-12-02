package com.kaylakautai.inkle.model

import com.google.firebase.Timestamp
import com.kaylakautai.inkle.ui.model.BookStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class MBookStatusTest {

    private val started = Timestamp(1_700_000_000L, 0)
    private val finished = Timestamp(1_710_000_000L, 0)

    @Test
    fun notStarted_isInTheLibrary() {
        assertEquals(BookStatus.LIBRARY, MBook(googleBookId = "gb-emma").bookStatus)
    }

    @Test
    fun started_andNotFinished_isReading() {
        assertEquals(BookStatus.READING, MBook(startedReading = started).bookStatus)
    }

    @Test
    fun started_andFinished_isFinished() {
        assertEquals(BookStatus.FINISHED, MBook(startedReading = started, finishedReading = finished).bookStatus)
    }
}
