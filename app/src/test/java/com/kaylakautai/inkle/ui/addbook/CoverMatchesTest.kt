package com.kaylakautai.inkle.ui.addbook

import com.kaylakautai.inkle.common.ErrorType
import com.kaylakautai.inkle.data.RemoteResult
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.repo.BookRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverMatchesTest {

    private fun match(id: String, vararg authors: String) = CoverMatch(id, "Dune", authors.toList())

    private fun book(id: String?, title: String?, vararg authors: String) = MBook(
        googleBookId = id,
        title = title,
        authors = authors.toList().ifEmpty { null },
        imgUrl = "",
        description = "  "
    )

    private val repository = mockk<BookRepository>()

    private fun givenSearch(query: String, result: RemoteResult<List<MBook>>) {
        every { repository.getBooksByQuery(query) } returns flowOf(RemoteResult.Loading, result)
    }

    // region Queries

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

    // endregion

    // region Ranking

    @Test
    fun rankByAuthor_putsTheGuessedAuthorFirstKeepingOrderWithinGroups() {
        val ranked = rankByAuthor(
            listOf(
                match("a", "Someone Else"),
                match("b", "Frank Herbert"),
                match("c", "Other"),
                match("d", "Brian Herbert", "Kevin J. Anderson")
            ),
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

    // endregion

    // region Finding

    @Test
    fun authors_areShownAsOneLine() {
        assertEquals("Brian Herbert, Kevin J. Anderson", match("d", "Brian Herbert", "Kevin J. Anderson").authors)
        assertEquals("", match("e").authors)
    }

    @Test
    fun find_returnsTheFirstQueryThatFindsSomething_withTheAuthorFirst() = runTest {
        givenSearch(
            "Dune",
            RemoteResult.Success(listOf(book("other", "Dune Guide", "Someone Else"), book("dune", "Dune", "Frank Herbert")))
        )

        val found = repository.findCoverMatches("Dune", "Frank Herbert", listOf("Dune", "Frank Herbert"))

        assertEquals(listOf("dune", "other"), found.map { it.bookId })
        verify(exactly = 1) { repository.getBooksByQuery(any()) }
    }

    @Test
    fun find_nothingForTheTitle_triesWhatWasReadOffTheCover() = runTest {
        givenSearch("Dune", RemoteResult.Success(emptyList()))
        givenSearch("Dune Frank Herbert", RemoteResult.Success(listOf(book("dune", "Dune"))))

        val found = repository.findCoverMatches("Dune", "Frank Herbert", listOf("Dune", "Frank Herbert"))

        assertEquals(listOf("dune"), found.map { it.bookId })
    }

    @Test
    fun find_isCappedAtTheLimit() = runTest {
        givenSearch("Dune", RemoteResult.Success((1..6).map { book("id$it", "Dune $it") }))

        val found = repository.findCoverMatches("Dune", "", listOf("Dune"), limit = 2)

        assertEquals(listOf("id1", "id2"), found.map { it.bookId })
    }

    @Test
    fun find_skipsBooksWithoutAnIdOrTitle_andBlankDetails() = runTest {
        givenSearch(
            "Dune",
            RemoteResult.Success(listOf(book(null, "No id"), book("no-title", " "), book("ok", "Dune")))
        )

        val found = repository.findCoverMatches("Dune", "", listOf("Dune"))

        val match = found.single()
        assertEquals("ok", match.bookId)
        // A blank cover or description is no cover or description.
        assertEquals(null, match.imageUrl)
        assertEquals(null, match.description)
    }

    @Test
    fun find_anError_returnsNothingWithoutTryingLooserQueries() = runTest {
        givenSearch("Dune", RemoteResult.Error(ErrorType.NoInternetException))

        val found = repository.findCoverMatches("Dune", "", listOf("Dune", "Frank Herbert"))

        assertTrue(found.isEmpty())
        verify(exactly = 1) { repository.getBooksByQuery(any()) }
    }

    @Test
    fun find_aFailingLookup_returnsNothing() = runTest {
        val failing: Flow<RemoteResult<List<MBook>>> = flow { error("boom") }
        every { repository.getBooksByQuery("Dune") } returns failing

        assertTrue(repository.findCoverMatches("Dune", "", listOf("Dune")).isEmpty())
    }

    // endregion
}
