package com.kaylakautai.inkle.ui.session.catchup

import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.isManualBookId
import com.kaylakautai.inkle.ui.session.percentAt

/*
 * Who can summarise a chapter, and whether what the AI said about it may be shown.
 *
 * The app never has the book's text, so a summary is written from the AI's general knowledge of
 * the book and can't be guaranteed spoiler-free. These checks are what keep it from reaching
 * past the reader: the reader's chapter is only a request, and the AI's own report of where
 * that chapter ends is compared with the reader's real position before anything is shown.
 */

/** The limits, in one place so they are easy to change. */
internal object CatchUpLimits {
    /** The reader must be at least this far in, or there is hardly a chapter to ask about. */
    const val MIN_PAGE = 20

    /** A chapter must end at least this many percentage points behind the reader. */
    const val MARGIN_POINTS = 3

    /** Nothing past this percentage of the book is ever summarised, the reader's position aside. */
    const val CEILING_PERCENT = 90
}

/** How sure the AI says it is about which chapter was meant and what happens in it. */
internal enum class RecapConfidence { HIGH, LOW }

/**
 * What the AI reports for a chapter request (its structured output). [matchedChapter] is the
 * chapter it understood, [chapterEndPercent] where in the whole book that chapter ends, and
 * [latestEventPercent] how far into the book the latest event in [summary] happens.
 */
internal data class ChapterReply(
    val matchedChapter: String?,
    val chapterEndPercent: Int?,
    val confidence: RecapConfidence,
    val summary: String,
    val latestEventPercent: Int?
)

/** Why a reply is not shown. */
internal enum class BlockReason {
    /** The AI couldn't place the chapter. */
    CHAPTER_NOT_FOUND,

    /** The AI wasn't sure which chapter was meant, or what happens in it. */
    LOW_CONFIDENCE,

    /** The chapter ends beyond where the reader is. */
    AHEAD_OF_READER,

    /** The chapter ends at, or within the margin before, where the reader is. */
    TOO_CLOSE_TO_READER,

    /** The chapter is in the last stretch of the book, which is never summarised. */
    PAST_CEILING,

    /** The summary talks about something after the end of the chapter. */
    SUMMARY_LEAKS,

    /** The summary failed the text checks (see [summaryProblem]). */
    SUMMARY_REJECTED
}

/** Whether a reply may be shown. */
internal sealed interface ReplyCheck {
    /** It may. [chapterEndPage] is the page the chapter ends around. */
    data class Allowed(val chapterEndPage: Int) : ReplyCheck

    /** It may not, for [reason]. The percentages are for the message to the reader. */
    data class Blocked(
        val reason: BlockReason,
        val chapterEndPercent: Int?,
        val readerPercent: Int
    ) : ReplyCheck
}

/**
 * Whether [book], with the reader on [place], can have a chapter summarised: a Google book
 * (a manual one has no description and the AI won't know it) being read, with a known length,
 * far enough in and not nearly done.
 */
internal fun catchUpEligible(book: MBook, place: Int): Boolean {
    val id = book.googleBookId?.takeIf { it.isNotBlank() } ?: return false
    if (id.isManualBookId()) return false
    if (book.bookStatus != BookStatus.READING) return false
    if (place < CatchUpLimits.MIN_PAGE) return false
    val percent = book.percentAt(place) ?: return false
    return percent <= CatchUpLimits.CEILING_PERCENT
}

/**
 * Checks what the AI said about a chapter against where the reader really is ([readerPlace] of
 * [pageCount] pages). Every check must pass for the summary to be shown.
 */
internal fun checkReply(reply: ChapterReply, readerPlace: Int, pageCount: Int): ReplyCheck {
    val readerPercent = (readerPlace * 100 / pageCount).coerceIn(0, 100)
    val end = reply.chapterEndPercent
    fun blocked(reason: BlockReason) = ReplyCheck.Blocked(reason, end, readerPercent)

    if (reply.matchedChapter.isNullOrBlank() || end == null || end !in 0..100) {
        return blocked(BlockReason.CHAPTER_NOT_FOUND)
    }
    if (reply.confidence != RecapConfidence.HIGH) return blocked(BlockReason.LOW_CONFIDENCE)
    // Page and percentage cutoff: the chapter must end well behind the reader's real position.
    if (end > readerPercent) return blocked(BlockReason.AHEAD_OF_READER)
    if (end > readerPercent - CatchUpLimits.MARGIN_POINTS) return blocked(BlockReason.TOO_CLOSE_TO_READER)
    if (end > CatchUpLimits.CEILING_PERCENT) return blocked(BlockReason.PAST_CEILING)

    val latest = reply.latestEventPercent
    // No report of how far the summary reaches can't be trusted, so it counts as a problem.
    if (latest == null || latest !in 0..100) return blocked(BlockReason.SUMMARY_REJECTED)
    if (latest > end) return blocked(BlockReason.SUMMARY_LEAKS)

    val endPage = (end * pageCount / 100.0).toInt().coerceAtLeast(1)
    if (summaryProblem(reply.summary, endPage) != null) return blocked(BlockReason.SUMMARY_REJECTED)
    return ReplyCheck.Allowed(chapterEndPage = endPage)
}
