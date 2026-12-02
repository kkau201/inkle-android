package com.kaylakautai.inkle.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IsbnTest {
    @Test
    fun parse_validIsbn13_isReturned() {
        assertEquals("9780306406157", Isbn.parse("9780306406157"))
    }

    @Test
    fun parse_ignoresHyphensAndSpaces() {
        assertEquals("9780306406157", Isbn.parse("978-0-306-40615-7"))
        assertEquals("9780306406157", Isbn.parse(" 978 0306406157 "))
    }

    @Test
    fun parse_979Prefix_isAccepted() {
        assertEquals("9791090636071", Isbn.parse("9791090636071"))
    }

    @Test
    fun parse_badCheckDigit_isRejected() {
        assertNull(Isbn.parse("9780306406158"))
    }

    @Test
    fun parse_wrongLength_isRejected() {
        assertNull(Isbn.parse("978030640615"))
        assertNull(Isbn.parse("97803064061570"))
        assertNull(Isbn.parse(""))
    }

    @Test
    fun parse_isbn10_isRejected() {
        assertNull(Isbn.parse("0306406152"))
    }

    @Test
    fun parse_upc_isRejected() {
        assertNull(Isbn.parse("036000291452"))
    }

    @Test
    fun parse_magazineBarcode977_isRejected() {
        // A valid EAN-13, but 977 is a magazine, not a book.
        assertNull(Isbn.parse("9771234567003"))
    }

    @Test
    fun parse_nonDigits_areRejected() {
        assertNull(Isbn.parse("https://example.com/978030640615"))
        assertNull(Isbn.parse("97803064061X7"))
    }

    @Test
    fun parse_null_isRejected() {
        assertNull(Isbn.parse(null))
    }
}
