package com.kaylakautai.inkle.ui.session.catchup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatchUpPromptTest {

    private val request = CatchUpRequest(
        title = "Alice's Adventures in Wonderland",
        authors = listOf("Lewis Carroll"),
        blurb = "<p>A girl falls down a <b>rabbit hole</b>.</p>",
        chapter = ChapterQuery.Number(7),
        scope = RecapScope.THIS_CHAPTER
    )

    @Test
    fun theRequest_hasTheBookTheChapterAndTheScope() {
        val prompt = catchUpPrompt(request)

        assertTrue(prompt.contains("Title: Alice's Adventures in Wonderland"))
        assertTrue(prompt.contains("Authors: Lewis Carroll"))
        assertTrue(prompt.contains("Publisher description (no spoilers): A girl falls down a rabbit hole."))
        assertTrue(prompt.contains("Chapter number: 7"))
        assertTrue(prompt.contains("Summarise only that chapter."))
    }

    @Test
    fun theReadersPosition_isNeverInThePrompt() {
        // Told how far they are, the AI repeated it back as where the chapter ends, which made the
        // check that compares the two useless. So it is not sent at all.
        val prompt = catchUpPrompt(request)

        assertFalse(prompt.contains("%"))
        assertFalse(prompt.contains("reader is", ignoreCase = true))
        assertFalse(prompt.contains("way through", ignoreCase = true))
    }

    @Test
    fun theWholePrompt_isExactlyWhatIsSent() {
        assertEquals(
            """
            Title: Alice's Adventures in Wonderland
            Authors: Lewis Carroll
            Publisher description (no spoilers): A girl falls down a rabbit hole.
            Chapter number: 7
            Summarise only that chapter.
            """.trimIndent(),
            catchUpPrompt(request)
        )
    }

    @Test
    fun upToTheChapter_saysSo() {
        assertTrue(
            catchUpPrompt(request.copy(scope = RecapScope.UP_TO_CHAPTER))
                .contains("Summarise everything up to and including that chapter.")
        )
    }

    @Test
    fun aChapterTitle_isQuoted_andCannotCloseItsQuotes() {
        val prompt = catchUpPrompt(request.copy(chapter = ChapterQuery.Title("The \"Mad\" Tea Party")))

        assertTrue(prompt.contains("Chapter title: \"The 'Mad' Tea Party\""))
    }

    @Test
    fun noBlurbAndNoAuthors_leavesThoseLinesOut() {
        val prompt = catchUpPrompt(request.copy(blurb = null, authors = listOf(" ")))

        assertFalse(prompt.contains("Authors"))
        assertFalse(prompt.contains("Publisher description"))
    }

    @Test
    fun aLongBlurb_isCut() {
        val prompt = catchUpPrompt(request.copy(blurb = "x".repeat(5000)))

        val line = prompt.lines().first { it.startsWith("Publisher description") }
        assertEquals("Publisher description (no spoilers): ".length + MAX_BLURB_LENGTH, line.length)
    }

    @Test
    fun titleAndAuthors_areOneLineEach() {
        val prompt = catchUpPrompt(request.copy(title = "A\nB", authors = listOf("C\nD", "E")))

        assertTrue(prompt.contains("Title: A B"))
        assertTrue(prompt.contains("Authors: C D, E"))
    }

    @Test
    fun theInstruction_isShort_andForbidsLaterEvents() {
        val instruction = catchUpSystemInstruction()

        assertTrue(instruction.split(" ").size < 150)
        assertTrue(instruction.contains("Never mention anything that happens later"))
        // The percentages come from what the AI knows of the book, not from anything else.
        assertTrue(instruction.contains("Work the percentages out from what you know"))
    }

    @Test
    fun stripHtml_removesTagsAndDecodesTheBasics() {
        assertEquals(
            "One two & \"three\"",
            stripHtml("<p>One<br/>two &amp;&nbsp;&quot;three&quot;</p>")
        )
    }
}
