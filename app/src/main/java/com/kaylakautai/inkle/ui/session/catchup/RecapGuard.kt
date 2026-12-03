package com.kaylakautai.inkle.ui.session.catchup

/** What is wrong with the text of a summary. */
internal enum class SummaryProblem {
    /** There is no text. */
    EMPTY,

    /** More than a short recap: over [MAX_WORDS] words or [MAX_SENTENCES] sentences. */
    TOO_LONG,

    /** It mentions a page after the end of the chapter. */
    PAGE_PAST_CHAPTER,

    /** It uses words that give away what happens (a heuristic, so it can be over-cautious). */
    OUTCOME_WORDS
}

internal const val MAX_WORDS = 80
internal const val MAX_SENTENCES = 4

private val PAGE_MENTION = Regex("""\bpages?\s+(\d{1,6})\b""", RegexOption.IGNORE_CASE)
private val SENTENCE_END = Regex("""[.!?]+(\s|$)""")
private val WORDS = Regex("""\s+""")

/**
 * Words that signal an outcome. A summary of a chapter that really does contain one is rejected
 * too, which is the safe side of a heuristic.
 */
private val OUTCOME_WORDS = Regex(
    """\b(dies|died|death|killed|kills|murdered|twist|finale|ultimately|reveals?|revealed|""" +
        """turns out|ends up|in the end|betrays?|betrayed)\b""",
    RegexOption.IGNORE_CASE
)

/**
 * The first thing wrong with [summary] as the summary of a chapter that ends around
 * [chapterEndPage], or null if the text passes. This does not know the plot: it only catches
 * length, a page number past the chapter, and wording that gives away an outcome.
 */
internal fun summaryProblem(summary: String, chapterEndPage: Int): SummaryProblem? {
    val text = summary.trim()
    if (text.isEmpty()) return SummaryProblem.EMPTY
    if (text.split(WORDS).size > MAX_WORDS || SENTENCE_END.findAll(text).count() > MAX_SENTENCES) {
        return SummaryProblem.TOO_LONG
    }
    val mentionsLaterPage = PAGE_MENTION.findAll(text)
        .any { (it.groupValues[1].toIntOrNull() ?: 0) > chapterEndPage }
    if (mentionsLaterPage) return SummaryProblem.PAGE_PAST_CHAPTER
    if (OUTCOME_WORDS.containsMatchIn(text)) return SummaryProblem.OUTCOME_WORDS
    return null
}
