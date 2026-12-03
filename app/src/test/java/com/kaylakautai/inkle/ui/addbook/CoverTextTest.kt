package com.kaylakautai.inkle.ui.addbook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoverTextTest {

    private fun line(text: String, height: Int, top: Int) = OcrLine(text, height, top)

    @Test
    fun aTypicalCover_bigTitleAndSmallerAuthor() {
        val guess = guessTitleAndAuthor(
            listOf(
                line("Jane Austen", 40, 900),
                line("Pride and Prejudice", 120, 100)
            )
        )

        assertEquals(CoverGuess("Pride and Prejudice", "Jane Austen"), guess)
    }

    @Test
    fun aByLine_isStrippedAndPreferredAsTheAuthor() {
        val guess = guessTitleAndAuthor(
            listOf(
                line("Dune", 150, 100),
                line("by Frank Herbert", 50, 800),
                line("Some Other Words", 30, 500)
            )
        )

        assertEquals(CoverGuess("Dune", "Frank Herbert"), guess)
    }

    @Test
    fun aWrappedTitle_isJoinedTopToBottom() {
        val guess = guessTitleAndAuthor(
            listOf(
                line("Darkness", 118, 260),
                line("The Left Hand of", 120, 120),
                line("Ursula K. Le Guin", 40, 900)
            )
        )

        assertEquals(CoverGuess("The Left Hand of Darkness", "Ursula K. Le Guin"), guess)
    }

    @Test
    fun noiseLines_areDropped() {
        val guess = guessTitleAndAuthor(
            listOf(
                line("A NOVEL", 200, 50),
                line("“Brilliant, a must read”", 90, 80),
                line("#1 New York Times Bestseller", 90, 90),
                line("12 34", 150, 95),
                line("Circe", 130, 300),
                line("Madeline Miller", 45, 880)
            )
        )

        assertEquals(CoverGuess("Circe", "Madeline Miller"), guess)
    }

    @Test
    fun allCapsText_isTitleCased() {
        val guess = guessTitleAndAuthor(
            listOf(
                line("THE HOBBIT", 140, 100),
                line("J. R. R. TOLKIEN", 50, 900)
            )
        )

        assertEquals(CoverGuess("The Hobbit", "J. R. R. Tolkien"), guess)
    }

    @Test
    fun twoAuthors_areSeparatedByCommas() {
        val guess = guessTitleAndAuthor(
            listOf(
                line("Good Omens", 140, 100),
                line("Terry Pratchett and Neil Gaiman", 45, 900)
            )
        )

        assertEquals("Terry Pratchett, Neil Gaiman", guess?.authors)
    }

    @Test
    fun noAuthorLooksLikeAName_leavesAuthorsBlank() {
        val guess = guessTitleAndAuthor(
            listOf(
                line("Dune", 150, 100),
                line("A long sentence that is clearly not a name at all", 40, 800)
            )
        )

        assertEquals(CoverGuess("Dune", ""), guess)
    }

    @Test
    fun onlyTheTitleRead_isStillUseful() {
        assertEquals(CoverGuess("Emma", ""), guessTitleAndAuthor(listOf(line("Emma", 100, 10))))
    }

    @Test
    fun readableCoverLines_areTopToBottomWithoutNoiseRepeatsOrByPrefix() {
        val lines = readableCoverLines(
            listOf(
                line("by FRANK HERBERT", 50, 800),
                line("A NOVEL", 60, 50),
                line("DUNE", 150, 100),
                line("Dune", 90, 400),
                line("12", 20, 900)
            )
        )

        assertEquals(listOf("Dune", "Frank Herbert"), lines)
    }

    @Test
    fun readableCoverLines_areCapped() {
        val many = (1..30).map { line("Line number $it", 40, it * 50) }

        assertEquals(MAX_COVER_LINES, readableCoverLines(many).size)
    }

    @Test
    fun searchQueries_theTitleAloneComesFirst_likeTypingItIntoSearch() {
        assertEquals(
            listOf("Dune", "Dune Frank Herbert Messiah"),
            coverSearchQueries("Dune", listOf("Dune", "Frank Herbert", "Messiah"))
        )
    }

    @Test
    fun searchQueries_whenEverythingIsJustTheTitle_isNotRepeated() {
        assertEquals(listOf("Emma"), coverSearchQueries("Emma", listOf("Emma")))
    }

    @Test
    fun searchQueries_quotesAndExtraSpacesAreRemoved() {
        assertEquals("The Book", coverSearchQueries("The \"Book\"", emptyList()).first())
    }

    private fun match(id: String, authors: String) = CoverMatch(id, "Dune", authors)

    @Test
    fun rankByAuthor_putsTheGuessedAuthorFirstKeepingOrderWithinGroups() {
        val ranked = rankByAuthor(
            listOf(match("a", "Someone Else"), match("b", "Frank Herbert"), match("c", "Other"), match("d", "Brian Herbert, Kevin J. Anderson")),
            "Frank Herbert"
        )

        assertEquals(listOf("b", "d", "a", "c"), ranked.map { it.bookId })
    }

    @Test
    fun rankByAuthor_neverHidesABook() {
        val matches = listOf(match("a", "Someone Else"), match("b", "Other"))

        assertEquals(matches, rankByAuthor(matches, "Frank Herbert"))
    }

    @Test
    fun rankByAuthor_withNoGuess_leavesTheOrder() {
        val matches = listOf(match("a", "X Y"), match("b", "Frank Herbert"))

        assertEquals(matches, rankByAuthor(matches, ""))
    }

    @Test
    fun emptyInput_returnsNothing() {
        assertNull(guessTitleAndAuthor(emptyList()))
    }

    @Test
    fun garbage_returnsNothing() {
        assertNull(
            guessTitleAndAuthor(
                listOf(line("--", 50, 10), line("1234567", 60, 20), line("a", 30, 30), line("", 10, 40))
            )
        )
    }
}
