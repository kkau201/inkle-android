package com.kaylakautai.inkle.network

import org.junit.Assert.assertEquals
import org.junit.Test

class HttpLoggingTest {

    @Test
    fun redactApiKey_hidesTheKeyAfterOtherParameters() {
        val line = "--> GET https://example.test/books/v1/volumes?q=emma&key=SECRET123 http/1.1"

        assertEquals(
            "--> GET https://example.test/books/v1/volumes?q=emma&key=*** http/1.1",
            line.redactApiKey()
        )
    }

    @Test
    fun redactApiKey_hidesTheKeyWhenItIsTheFirstParameter() {
        val line = "<-- 200 https://example.test/volumes/abc?key=SECRET123&fields=id (120ms)"

        assertEquals(
            "<-- 200 https://example.test/volumes/abc?key=***&fields=id (120ms)",
            line.redactApiKey()
        )
    }

    @Test
    fun redactApiKey_leavesOtherLinesAlone() {
        val body = """{"items":[{"id":"a1","volumeInfo":{"title":"Emma"}}]}"""

        assertEquals(body, body.redactApiKey())
    }
}
