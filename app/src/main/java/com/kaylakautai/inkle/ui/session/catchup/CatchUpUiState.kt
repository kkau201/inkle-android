package com.kaylakautai.inkle.ui.session.catchup

/** The book the sheet is open for, and where the reader is in it. */
internal data class CatchUpBook(
    val bookId: String,
    val title: String,
    val authors: List<String>,
    val pageCount: Int,
    /** The page the reader is on. */
    val place: Int
) {
    /** How far through the book the reader is, as a whole percentage. */
    val percent: Int get() = (place * 100 / pageCount).coerceIn(0, 100)
}

/** What the sheet shows below the form. */
internal sealed interface CatchUpResult {
    /** Waiting for the reader to name a chapter. */
    data object Asking : CatchUpResult

    data object Loading : CatchUpResult

    /** A summary that passed every check, for the chapter the AI [readAs]. */
    data class Ready(val readAs: String, val chapterEndPage: Int, val summary: String) : CatchUpResult

    /** The reply was held back for [reason]; the percentages are for the message. */
    data class Blocked(
        val reason: BlockReason,
        val chapterEndPercent: Int?,
        val readerPercent: Int
    ) : CatchUpResult

    /** The publisher's description, which carries no spoilers. [blurb] is null if there isn't one. */
    data class Premise(val blurb: String?) : CatchUpResult

    /** The summary couldn't be fetched (no connection, or the AI failed). */
    data object Failed : CatchUpResult

    /** Today's allowance of new summaries is used up. */
    data object LimitReached : CatchUpResult
}

/** The chapter-summary sheet. Closed while [book] is null. */
internal data class CatchUpUiState(
    /** Whether AI chapter summaries are enabled in Settings. */
    val enabled: Boolean = true,
    val book: CatchUpBook? = null,
    val mode: ChapterMode = ChapterMode.NUMBER,
    val input: String = "",
    /** The reader tapped Summarise without a usable chapter. */
    val inputError: Boolean = false,
    val scope: RecapScope = RecapScope.THIS_CHAPTER,
    val result: CatchUpResult = CatchUpResult.Asking,
    /** Whether a real summary can be produced here; when false only the description is offered. */
    val summariesAvailable: Boolean = false
)
