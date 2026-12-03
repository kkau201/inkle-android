package com.kaylakautai.inkle.ui.session.catchup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecapGuardTest {

    private fun problem(summary: String, endPage: Int = 190) = summaryProblem(summary, endPage)

    @Test
    fun aShortCleanSummary_passes() {
        assertNull(problem("Alice joins the Hatter and the March Hare at a tea party. They ask her riddles."))
    }

    @Test
    fun noText_isEmpty() {
        assertEquals(SummaryProblem.EMPTY, problem(""))
        assertEquals(SummaryProblem.EMPTY, problem("   \n"))
    }

    @Test
    fun overEightyWords_isTooLong() {
        assertNull(problem(List(MAX_WORDS) { "word" }.joinToString(" ") + "."))
        assertEquals(SummaryProblem.TOO_LONG, problem(List(MAX_WORDS + 1) { "word" }.joinToString(" ") + "."))
    }

    @Test
    fun overFourSentences_isTooLong() {
        assertNull(problem("One. Two. Three. Four."))
        assertEquals(SummaryProblem.TOO_LONG, problem("One. Two. Three. Four. Five."))
    }

    @Test
    fun aPageAfterTheChapter_isRejected() {
        assertEquals(SummaryProblem.PAGE_PAST_CHAPTER, problem("It is explained on page 191.", endPage = 190))
        assertEquals(SummaryProblem.PAGE_PAST_CHAPTER, problem("Turn to Page 400.", endPage = 190))
    }

    @Test
    fun aPageUpToTheChapter_isFine() {
        assertNull(problem("It begins on page 190.", endPage = 190))
        assertNull(problem("It begins on page 12.", endPage = 190))
    }

    @Test
    fun outcomeWords_areRejected() {
        listOf(
            "The Hatter dies.",
            "He was killed.",
            "A twist changes everything.",
            "It all turns out to be a dream.",
            "In the end she wakes.",
            "She reveals the secret.",
            "He ultimately agrees.",
            "He ends up alone."
        ).forEach { summary ->
            assertEquals(summary, SummaryProblem.OUTCOME_WORDS, problem(summary))
        }
    }

    @Test
    fun outcomeWords_matchWholeWordsOnly() {
        // "dies" inside "studies", "twist" inside "twisting", and so on, are not outcomes.
        assertNull(problem("She studies the twisting path."))
    }
}
