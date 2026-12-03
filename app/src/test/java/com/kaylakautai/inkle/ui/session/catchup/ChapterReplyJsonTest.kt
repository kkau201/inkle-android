package com.kaylakautai.inkle.ui.session.catchup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ChapterReplyJsonTest {

    @Test
    fun aWellFormedReply_isRead() {
        val reply = parseChapterReply(
            """{"matchedChapter":"Chapter 12, The Mad Tea Party","chapterEndPercent":38,""" +
                """"confidence":"high","summary":"Alice has tea.","latestEventPercent":38}"""
        )

        assertEquals(
            ChapterReply("Chapter 12, The Mad Tea Party", 38, RecapConfidence.HIGH, "Alice has tea.", 38),
            reply
        )
    }

    @Test
    fun nullFields_areKeptAsNull() {
        val reply = parseChapterReply(
            """{"matchedChapter":null,"chapterEndPercent":null,"confidence":"low","summary":"","latestEventPercent":null}"""
        )

        assertNull(reply.matchedChapter)
        assertNull(reply.chapterEndPercent)
        assertNull(reply.latestEventPercent)
        assertEquals(RecapConfidence.LOW, reply.confidence)
    }

    @Test
    fun confidence_isHighOnlyWhenClearlyHigh() {
        fun confidence(value: String) =
            parseChapterReply("""{"confidence":"$value"}""").confidence

        assertEquals(RecapConfidence.HIGH, confidence("high"))
        assertEquals(RecapConfidence.HIGH, confidence(" HIGH "))
        assertEquals(RecapConfidence.LOW, confidence("low"))
        assertEquals(RecapConfidence.LOW, confidence("medium"))
        assertEquals(RecapConfidence.LOW, confidence(""))
    }

    @Test
    fun missingFields_meanNotFound_notACrash() {
        val reply = parseChapterReply("{}")

        assertNull(reply.matchedChapter)
        assertEquals(RecapConfidence.LOW, reply.confidence)
        assertEquals("", reply.summary)
    }

    @Test
    fun extraFields_areIgnored() {
        val reply = parseChapterReply("""{"summary":"Hi.","somethingElse":1,"confidence":"high"}""")

        assertEquals("Hi.", reply.summary)
    }

    @Test
    fun surroundingWhitespace_isIgnored() {
        assertEquals("Hi.", parseChapterReply("\n  {\"summary\":\"Hi.\"}  \n").summary)
    }

    @Test
    fun somethingThatIsNotJson_throws() {
        assertThrows(Exception::class.java) { parseChapterReply("Sorry, I can't help with that.") }
        assertThrows(Exception::class.java) { parseChapterReply("") }
        assertThrows(Exception::class.java) { parseChapterReply("[1,2]") }
    }

    @Test
    fun aReply_survivesBeingKeptAndReadBack() {
        val reply = ChapterReply("Chapter 3", 12, RecapConfidence.HIGH, "A summary.", 10)

        assertEquals(reply, parseChapterReply(reply.toJson()))
        assertEquals(
            reply.copy(matchedChapter = null, chapterEndPercent = null, confidence = RecapConfidence.LOW, latestEventPercent = null),
            parseChapterReply(
                reply.copy(matchedChapter = null, chapterEndPercent = null, confidence = RecapConfidence.LOW, latestEventPercent = null)
                    .toJson()
            )
        )
    }
}
