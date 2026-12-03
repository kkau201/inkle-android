package com.kaylakautai.inkle.ui.session.catchup

import com.kaylakautai.inkle.testing.TestData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatchUpPolicyTest {

    /** A Google book being read, 500 pages long. */
    private val book = TestData.readingBook.copy(pageCount = 500)

    // region Who can use it

    @Test
    fun eligible_aGoogleBookBeingReadFarEnoughInAndNotNearlyDone() {
        assertTrue(catchUpEligible(book, place = 235))
    }

    @Test
    fun eligible_minimumPage_isTwenty() {
        assertFalse(catchUpEligible(book, place = 19))
        assertTrue(catchUpEligible(book, place = 20))
    }

    @Test
    fun eligible_ceiling_isNinetyPercent() {
        assertTrue(catchUpEligible(book, place = 450)) // exactly 90%
        assertFalse(catchUpEligible(book, place = 455)) // 91%
    }

    @Test
    fun eligible_aBookNotBeingRead_isNot() {
        assertFalse(catchUpEligible(TestData.libraryBook.copy(pageCount = 500), place = 235))
        assertFalse(catchUpEligible(TestData.finishedBook.copy(pageCount = 500), place = 235))
    }

    @Test
    fun eligible_withoutAPageCount_isNot() {
        assertFalse(catchUpEligible(book.copy(pageCount = null), place = 235))
        assertFalse(catchUpEligible(book.copy(pageCount = 0), place = 235))
    }

    @Test
    fun eligible_aManualBook_isNot() {
        val manual = book.copy(googleBookId = "manual:3f2c9a1e-0000-4000-8000-000000000001")

        assertFalse(catchUpEligible(manual, place = 235))
    }

    @Test
    fun eligible_withoutAGoogleId_isNot() {
        assertFalse(catchUpEligible(book.copy(googleBookId = null), place = 235))
        assertFalse(catchUpEligible(book.copy(googleBookId = " "), place = 235))
    }

    // endregion

    // region Checking a reply

    private fun reply(
        chapter: String? = "Chapter 12, The Mad Tea Party",
        endPercent: Int? = 38,
        confidence: RecapConfidence = RecapConfidence.HIGH,
        summary: String = "Alice sits down at a tea party with the Hatter and the March Hare.",
        latestEventPercent: Int? = 38
    ) = ChapterReply(chapter, endPercent, confidence, summary, latestEventPercent)

    /** The reader is on page 235 of 500: 47%. */
    private fun check(reply: ChapterReply) = checkReply(reply, readerPlace = 235, pageCount = 500)

    private fun assertBlocked(reason: BlockReason, check: ReplyCheck) {
        assertTrue("Expected blocked, was $check", check is ReplyCheck.Blocked)
        assertEquals(reason, (check as ReplyCheck.Blocked).reason)
    }

    @Test
    fun reply_aChapterWellBehindTheReader_isAllowed() {
        val check = check(reply(endPercent = 38))

        // 38% of 500 pages.
        assertEquals(ReplyCheck.Allowed(chapterEndPage = 190), check)
    }

    @Test
    fun reply_margin_isThreePointsBehindTheReader() {
        // The reader is at 47%, so 44% is the last percentage allowed.
        assertEquals(ReplyCheck.Allowed(220), check(reply(endPercent = 44, latestEventPercent = 44)))
        assertBlocked(BlockReason.TOO_CLOSE_TO_READER, check(reply(endPercent = 45, latestEventPercent = 45)))
    }

    @Test
    fun reply_aChapterEndingExactlyWhereTheReaderIs_isTooClose_notAhead() {
        // The AI echoing the reader's own position gets a message that says so, not "further on".
        assertEquals(
            ReplyCheck.Blocked(BlockReason.TOO_CLOSE_TO_READER, chapterEndPercent = 47, readerPercent = 47),
            check(reply(endPercent = 47, latestEventPercent = 47))
        )
    }

    @Test
    fun reply_aChapterEndingJustPastTheReader_isAhead() {
        assertBlocked(BlockReason.AHEAD_OF_READER, check(reply(endPercent = 48, latestEventPercent = 48)))
    }

    @Test
    fun reply_aChapterAheadOfTheReader_isBlockedWithBothPercentages() {
        val check = check(reply(endPercent = 66, latestEventPercent = 66))

        assertEquals(ReplyCheck.Blocked(BlockReason.AHEAD_OF_READER, chapterEndPercent = 66, readerPercent = 47), check)
    }

    @Test
    fun reply_ceiling_isNinetyPercent() {
        // Reader at 98% (page 490 of 500): 91% is behind them by margin, but past the ceiling.
        val readerAt98 = { r: ChapterReply -> checkReply(r, readerPlace = 490, pageCount = 500) }

        assertBlocked(BlockReason.PAST_CEILING, readerAt98(reply(endPercent = 91, latestEventPercent = 91)))
        assertTrue(readerAt98(reply(endPercent = 90, latestEventPercent = 90)) is ReplyCheck.Allowed)
    }

    @Test
    fun reply_aChapterAheadAndPastTheCeiling_saysItIsAhead() {
        assertBlocked(BlockReason.AHEAD_OF_READER, check(reply(endPercent = 95, latestEventPercent = 95)))
    }

    @Test
    fun reply_lowConfidence_isBlocked() {
        assertBlocked(BlockReason.LOW_CONFIDENCE, check(reply(confidence = RecapConfidence.LOW)))
    }

    @Test
    fun reply_aChapterTheAiCouldNotFind_isBlocked() {
        assertBlocked(BlockReason.CHAPTER_NOT_FOUND, check(reply(chapter = null)))
        assertBlocked(BlockReason.CHAPTER_NOT_FOUND, check(reply(chapter = "  ")))
        assertBlocked(BlockReason.CHAPTER_NOT_FOUND, check(reply(endPercent = null)))
    }

    @Test
    fun reply_percentagesOutOfRange_areTreatedAsNotFound() {
        assertBlocked(BlockReason.CHAPTER_NOT_FOUND, check(reply(endPercent = -1)))
        assertBlocked(BlockReason.CHAPTER_NOT_FOUND, check(reply(endPercent = 101)))
    }

    @Test
    fun reply_aSummaryThatReachesPastTheChapter_isBlocked() {
        assertBlocked(BlockReason.SUMMARY_LEAKS, check(reply(endPercent = 38, latestEventPercent = 39)))
        assertTrue(check(reply(endPercent = 38, latestEventPercent = 38)) is ReplyCheck.Allowed)
        assertTrue(check(reply(endPercent = 38, latestEventPercent = 12)) is ReplyCheck.Allowed)
    }

    @Test
    fun reply_withoutAReportOfHowFarItReaches_isBlocked() {
        assertBlocked(BlockReason.SUMMARY_REJECTED, check(reply(latestEventPercent = null)))
        assertBlocked(BlockReason.SUMMARY_REJECTED, check(reply(latestEventPercent = 120)))
    }

    @Test
    fun reply_aSummaryThatFailsTheTextChecks_isBlocked() {
        assertBlocked(BlockReason.SUMMARY_REJECTED, check(reply(summary = "")))
        assertBlocked(BlockReason.SUMMARY_REJECTED, check(reply(summary = "The Hatter dies.")))
        assertBlocked(BlockReason.SUMMARY_REJECTED, check(reply(summary = "See page 400 for more.")))
    }

    @Test
    fun reply_aVeryShortBookStillGetsAtLeastPageOne() {
        val check = checkReply(reply(endPercent = 0, latestEventPercent = 0), readerPlace = 30, pageCount = 40)

        assertEquals(ReplyCheck.Allowed(chapterEndPage = 1), check)
    }

    // endregion
}
