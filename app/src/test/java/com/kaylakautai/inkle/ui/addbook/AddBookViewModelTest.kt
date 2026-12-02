package com.kaylakautai.inkle.ui.addbook

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.model.isManualBookId
import com.kaylakautai.inkle.nav.AddBook
import com.kaylakautai.inkle.nav.Details
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.FakeFirestore
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.str
import com.kaylakautai.inkle.ui.stamps.StampCelebrations
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Month

class AddBookViewModelTest : BaseViewModelTest() {

    private val authRepository = FakeAuthRepository().apply { current = TestData.authUser }
    private val firestore = FakeFirestore(currentUserId = { authRepository.currentUserId })
    private val fireRepository = firestore.repository
    /** Today is 15 June 2026, so the year and the future-date rules are predictable. */
    private val clock = FakeClock().apply { set(2026, Month.JUNE, 15) }
    private val celebrations = StampCelebrations(clock)
    private lateinit var viewModel: AddBookViewModel

    private val state get() = viewModel.uiState.value

    @Before
    fun setUp() {
        firestore.books = TestData.books
        createViewModel()
    }

    private fun createViewModel(route: AddBook = AddBook()) {
        viewModel = AddBookViewModel(
            fireRepository,
            authRepository,
            celebrations,
            clock,
            route,
            services()
        )
    }

    /** Types the title; the other fields keep their defaults (Library, no authors or pages). */
    private fun fillTitle(title: String = "Dune") = viewModel.onTitleChanged(title)

    private fun savedDocument() = firestore.addedBooks.single()

    // region Required fields and trimming

    @Test
    fun blankTitle_showsErrorAndSavesNothing() = runTest {
        viewModel.onTitleChanged("   ")

        viewModel.onSaveClick()

        assertEquals(str(R.string.add_book_title_required), state.titleError)
        assertTrue(firestore.addedBooks.isEmpty())
        assertFalse(state.saving)
    }

    @Test
    fun typingAfterAnError_clearsIt() = runTest {
        viewModel.onSaveClick()

        viewModel.onTitleChanged("D")

        assertNull(state.titleError)
    }

    @Test
    fun title_isTrimmedWhenSaved() = runTest {
        fillTitle("  Dune  ")

        viewModel.onSaveClick()

        assertEquals("Dune", savedDocument()[StoredBook.TITLE])
    }

    @Test
    fun title_isCutToTheLimitAsTyped() {
        fillTitle("t".repeat(TextLimits.TITLE + 10))

        assertEquals(TextLimits.TITLE, state.title.length)
    }

    @Test
    fun title_fromTheRoute_isPrefilled() {
        createViewModel(AddBook(title = "Emma", authors = "Jane Austen", pageCount = 474))

        assertEquals("Emma", state.title)
        assertEquals("Jane Austen", state.authors)
        assertEquals("474", state.pages)
    }

    @Test
    fun savingWithOnlyTheTitle_storesJustTheTitleAndALibraryStatus() = runTest {
        fillTitle()

        viewModel.onSaveClick()

        val doc = savedDocument()
        assertEquals(TestData.UID, doc[StoredBook.USER_ID])
        assertEquals("Dune", doc[StoredBook.TITLE])
        assertFalse(StoredBook.AUTHORS in doc)
        assertFalse(StoredBook.PAGE_COUNT in doc)
        assertFalse(StoredBook.STARTED_READING in doc)
        assertFalse(StoredBook.FINISHED_READING in doc)
        assertFalse(StoredBook.FINISHED_ON in doc)
        assertFalse(StoredBook.CURRENT_PAGE in doc)
    }

    @Test
    fun savedBook_getsAManualId() = runTest {
        fillTitle()

        viewModel.onSaveClick()

        val id = savedDocument()[StoredBook.GOOGLE_BOOK_ID] as String
        assertTrue(id.isManualBookId())
        assertTrue(id.length <= 100)
    }

    // endregion

    // region Authors

    @Test
    fun authors_splitOnCommasAndNewLines() = runTest {
        fillTitle()
        viewModel.onAuthorsChanged("Jane Austen, Ann Radcliffe\nMary Shelley")

        viewModel.onSaveClick()

        assertEquals(
            listOf("Jane Austen", "Ann Radcliffe", "Mary Shelley"),
            savedDocument()[StoredBook.AUTHORS]
        )
    }

    @Test
    fun authors_blankEntriesAreDropped() = runTest {
        fillTitle()
        viewModel.onAuthorsChanged(" , \n Jane Austen ,, ")

        viewModel.onSaveClick()

        assertEquals(listOf("Jane Austen"), savedDocument()[StoredBook.AUTHORS])
    }

    @Test
    fun authors_onlyBlanks_storesNoAuthors() = runTest {
        fillTitle()
        viewModel.onAuthorsChanged(" , ")

        viewModel.onSaveClick()

        assertFalse(StoredBook.AUTHORS in savedDocument())
    }

    @Test
    fun authors_tooMany_areRejected() = runTest {
        fillTitle()
        viewModel.onAuthorsChanged((1..StoredBook.MAX_AUTHORS + 1).joinToString(", ") { "Author $it" })

        viewModel.onSaveClick()

        assertEquals(str(R.string.add_book_authors_too_many), state.authorsError)
        assertTrue(firestore.addedBooks.isEmpty())
    }

    @Test
    fun authors_tenIsAllowed() = runTest {
        fillTitle()
        viewModel.onAuthorsChanged((1..StoredBook.MAX_AUTHORS).joinToString(", ") { "Author $it" })

        viewModel.onSaveClick()

        assertEquals(StoredBook.MAX_AUTHORS, (savedDocument()[StoredBook.AUTHORS] as List<*>).size)
    }

    @Test
    fun authorName_tooLong_isRejected() = runTest {
        fillTitle()
        viewModel.onAuthorsChanged("a".repeat(TextLimits.AUTHOR_NAME + 1))

        viewModel.onSaveClick()

        assertEquals(str(R.string.add_book_author_too_long), state.authorsError)
        assertTrue(firestore.addedBooks.isEmpty())
    }

    @Test
    fun authorName_atTheLimit_isKept() = runTest {
        fillTitle()
        val name = "a".repeat(TextLimits.AUTHOR_NAME)
        viewModel.onAuthorsChanged(name)

        viewModel.onSaveClick()

        assertEquals(listOf(name), savedDocument()[StoredBook.AUTHORS])
    }

    // endregion

    // region Pages

    @Test
    fun pages_keepOnlyDigits() {
        viewModel.onPagesChanged("1,2a")

        assertEquals("12", state.pages)
    }

    @Test
    fun pages_savedAsPageCount() = runTest {
        fillTitle()
        viewModel.onPagesChanged("474")

        viewModel.onSaveClick()

        assertEquals(474, savedDocument()[StoredBook.PAGE_COUNT])
    }

    @Test
    fun pages_zero_isRejected() = runTest {
        fillTitle()
        viewModel.onPagesChanged("0")

        viewModel.onSaveClick()

        assertEquals(str(R.string.add_book_pages_error), state.pagesError)
        assertTrue(firestore.addedBooks.isEmpty())
    }

    @Test
    fun pages_aboveTheLimit_isRejected_andTheLimitIsAllowed() = runTest {
        fillTitle()
        viewModel.onPagesChanged((StoredBook.MAX_PAGE + 1).toString())
        viewModel.onSaveClick()
        assertEquals(str(R.string.add_book_pages_error), state.pagesError)

        viewModel.onPagesChanged(StoredBook.MAX_PAGE.toString())
        viewModel.onSaveClick()

        assertEquals(StoredBook.MAX_PAGE, savedDocument()[StoredBook.PAGE_COUNT])
    }

    // endregion

    // region Reading

    @Test
    fun reading_setsStartedReading_andTheOptionalPage() = runTest {
        fillTitle()
        viewModel.onStatusChanged(BookStatus.READING)
        viewModel.onCurrentPageChanged("42")

        viewModel.onSaveClick()

        val doc = savedDocument()
        assertNotNull(doc[StoredBook.STARTED_READING])
        assertFalse(StoredBook.FINISHED_READING in doc)
        assertFalse(StoredBook.FINISHED_ON in doc)
        assertEquals(42, doc[StoredBook.CURRENT_PAGE])
    }

    @Test
    fun reading_withoutAPage_startsWithNoPage() = runTest {
        fillTitle()
        viewModel.onStatusChanged(BookStatus.READING)

        viewModel.onSaveClick()

        assertNotNull(savedDocument()[StoredBook.STARTED_READING])
        assertFalse(StoredBook.CURRENT_PAGE in savedDocument())
    }

    @Test
    fun reading_pageBeyondThePageCount_isRejected() = runTest {
        fillTitle()
        viewModel.onPagesChanged("200")
        viewModel.onStatusChanged(BookStatus.READING)
        viewModel.onCurrentPageChanged("201")

        viewModel.onSaveClick()

        assertEquals(str(R.string.add_book_page_range_error), state.currentPageError)
        assertTrue(firestore.addedBooks.isEmpty())

        viewModel.onCurrentPageChanged("200")
        viewModel.onSaveClick()
        assertEquals(200, savedDocument()[StoredBook.CURRENT_PAGE])
    }

    @Test
    fun reading_pageWithoutAPageCount_isLimitedToTheRulesMaximum() = runTest {
        fillTitle()
        viewModel.onStatusChanged(BookStatus.READING)
        viewModel.onCurrentPageChanged((StoredBook.MAX_PAGE + 1).toString())

        viewModel.onSaveClick()

        assertEquals(str(R.string.add_book_page_range_error), state.currentPageError)
        assertTrue(firestore.addedBooks.isEmpty())
    }

    @Test
    fun reading_noStampCard() = runTest {
        fillTitle()
        viewModel.onStatusChanged(BookStatus.READING)

        viewModel.onSaveClick()

        assertNull(celebrations.pending.value)
    }

    // endregion

    // region Finished

    @Test
    fun finished_defaultsToThisYear() {
        viewModel.onStatusChanged(BookStatus.FINISHED)

        assertEquals(2026, state.finishedYear)
        assertEquals(2026, state.maxFinishedYear)
    }

    @Test
    fun finished_setsBothTimestampsAndTheDisplayDate() = runTest {
        fillTitle()
        viewModel.onStatusChanged(BookStatus.FINISHED)
        viewModel.onFinishedYearChanged(2025)
        viewModel.onFinishedMonthChanged(3)
        viewModel.onFinishedDayChanged("5")

        viewModel.onSaveClick()

        val doc = savedDocument()
        assertEquals("05/03/2025", doc[StoredBook.FINISHED_ON])
        assertNotNull(doc[StoredBook.STARTED_READING])
        assertNotNull(doc[StoredBook.FINISHED_READING])
        // A book finished the day it was added starts and finishes on the same date.
        assertEquals(doc[StoredBook.STARTED_READING], doc[StoredBook.FINISHED_READING])
    }

    @Test
    fun finished_yearOnly_isAllowed() = runTest {
        fillTitle()
        viewModel.onStatusChanged(BookStatus.FINISHED)
        viewModel.onFinishedYearChanged(2019)

        viewModel.onSaveClick()

        assertEquals("2019", savedDocument()[StoredBook.FINISHED_ON])
    }

    @Test
    fun finished_dayThatDoesNotExist_isFlagged() = runTest {
        fillTitle()
        viewModel.onStatusChanged(BookStatus.FINISHED)
        viewModel.onFinishedYearChanged(2023)
        viewModel.onFinishedMonthChanged(2)
        viewModel.onFinishedDayChanged("29")

        viewModel.onSaveClick()

        assertTrue(state.finishedDayError)
        assertTrue(firestore.addedBooks.isEmpty())
    }

    @Test
    fun finished_todayIsAllowed() = runTest {
        fillTitle()
        viewModel.onStatusChanged(BookStatus.FINISHED)
        viewModel.onFinishedMonthChanged(6)
        viewModel.onFinishedDayChanged("15")

        viewModel.onSaveClick()

        assertEquals("15/06/2026", savedDocument()[StoredBook.FINISHED_ON])
    }

    @Test
    fun finished_dayInTheFuture_isRejected() = runTest {
        fillTitle()
        viewModel.onStatusChanged(BookStatus.FINISHED)
        viewModel.onFinishedMonthChanged(6)
        viewModel.onFinishedDayChanged("16")

        viewModel.onSaveClick()

        assertEquals(str(R.string.add_book_finished_future), state.finishedDateError)
        assertTrue(firestore.addedBooks.isEmpty())
    }

    @Test
    fun finished_monthInTheFuture_isRejected() = runTest {
        fillTitle()
        viewModel.onStatusChanged(BookStatus.FINISHED)
        viewModel.onFinishedMonthChanged(7)

        viewModel.onSaveClick()

        assertEquals(str(R.string.add_book_finished_future), state.finishedDateError)
        assertTrue(firestore.addedBooks.isEmpty())
    }

    @Test
    fun finished_finishedThisYear_popsUpTheStampCard() = runTest {
        fillTitle()
        viewModel.onStatusChanged(BookStatus.FINISHED)

        viewModel.onSaveClick()

        assertEquals(savedDocument()[StoredBook.GOOGLE_BOOK_ID], celebrations.pending.value)
    }

    @Test
    fun finished_inAnEarlierYear_noStampCard() = runTest {
        fillTitle()
        viewModel.onStatusChanged(BookStatus.FINISHED)
        viewModel.onFinishedYearChanged(2025)

        viewModel.onSaveClick()

        assertNull(celebrations.pending.value)
    }

    @Test
    fun finished_yearOutOfRange_isIgnored() {
        viewModel.onStatusChanged(BookStatus.FINISHED)

        viewModel.onFinishedYearChanged(2027)
        assertEquals(2026, state.finishedYear)

        viewModel.onFinishedYearChanged(1899)
        assertEquals(2026, state.finishedYear)
    }

    @Test
    fun switchingBackToLibrary_dropsTheOtherStatusFields() = runTest {
        fillTitle()
        viewModel.onStatusChanged(BookStatus.READING)
        viewModel.onCurrentPageChanged("5")
        viewModel.onStatusChanged(BookStatus.LIBRARY)

        viewModel.onSaveClick()

        val doc = savedDocument()
        assertFalse(StoredBook.STARTED_READING in doc)
        assertFalse(StoredBook.CURRENT_PAGE in doc)
    }

    // endregion

    // region Saving

    @Test
    fun save_navigatesToTheNewBooksDetails_andClosesTheForm() = runTest {
        collectNavigation()
        fillTitle()

        viewModel.onSaveClick()

        val event = navigationEvents.filterIsInstance<NavigateTo>().single()
        assertEquals(
            NavigateTo(Details(savedDocument()[StoredBook.GOOGLE_BOOK_ID] as String), popCurrent = true),
            event
        )
    }

    @Test
    fun save_saysItWasSaved() = runTest {
        fillTitle()

        viewModel.onSaveClick()

        assertEquals(str(R.string.book_saved_toast), appUi.toastFlow.value)
    }

    @Test
    fun save_offline_saysItWillSyncAndStillLeaves() = runTest {
        collectNavigation()
        firestore.online = false
        fillTitle()

        viewModel.onSaveClick()

        assertEquals(str(R.string.saved_offline_toast), appUi.toastFlow.value)
        assertEquals(1, navigationEvents.filterIsInstance<NavigateTo>().size)
    }

    @Test
    fun save_fails_saysSoAndStaysOnTheForm() = runTest {
        collectNavigation()
        firestore.bookAddError = FakeFirestore.unavailable()
        fillTitle()

        viewModel.onSaveClick()

        assertEquals(str(R.string.book_save_error), appUi.toastFlow.value)
        assertTrue(navigationEvents.filterIsInstance<NavigateTo>().isEmpty())
        assertFalse(state.saving)
    }

    @Test
    fun save_signedOut_savesNothing() = runTest {
        fillTitle()
        authRepository.current = null

        viewModel.onSaveClick()

        assertTrue(firestore.addedBooks.isEmpty())
        assertEquals(str(R.string.book_save_error), appUi.toastFlow.value)
    }

    @Test
    fun doubleTap_savesOnce() = runTest {
        fillTitle()

        viewModel.onSaveClick()
        viewModel.onSaveClick()

        assertEquals(1, firestore.addedBooks.size)
    }

    @Test
    fun saving_isFlaggedInTheStateWhileInProgress_andClearedOnFailure() = runTest {
        firestore.bookAddError = FakeFirestore.unavailable()
        fillTitle()

        viewModel.onSaveClick()

        // A failed save can be tried again. (The fake records the failed attempt too.)
        assertFalse(state.saving)
        firestore.bookAddError = null
        viewModel.onSaveClick()
        assertEquals(2, firestore.addedBooks.size)
        assertEquals(str(R.string.book_saved_toast), appUi.toastFlow.value)
    }

    // endregion

    // region Duplicates

    @Test
    fun duplicate_sameTitleIgnoringCaseAndSpacing_asksFirst() = runTest {
        // TestData's Emma has no authors, so a title match alone is a duplicate here.
        fillTitle("  emma ")
        viewModel.onSaveClick()

        assertEquals(str(R.string.add_book_duplicate_message), dialog().message)
        assertTrue(firestore.addedBooks.isEmpty())
        assertFalse(state.saving)
    }

    @Test
    fun duplicate_sameTitleAndAuthors_asksFirst() = runTest {
        firestore.books += TestData.readingBook.copy(id = "persuasion-2", authors = listOf("Jane Austen"))
        fillTitle("Persuasion")
        viewModel.onAuthorsChanged("jane  austen")

        viewModel.onSaveClick()

        assertEquals(str(R.string.add_book_duplicate_message), dialog().message)
        assertTrue(firestore.addedBooks.isEmpty())
    }

    @Test
    fun duplicate_addAnyway_savesIt() = runTest {
        collectNavigation()
        firestore.books += TestData.readingBook.copy(id = "persuasion-2", authors = listOf("Jane Austen"))
        fillTitle("Persuasion")
        viewModel.onAuthorsChanged("Jane Austen")
        viewModel.onSaveClick()

        dialog().onPrimaryClick!!()

        assertEquals(1, firestore.addedBooks.size)
        assertNull(appUi.dialogFlow.value)
        assertEquals(1, navigationEvents.filterIsInstance<NavigateTo>().size)
    }

    @Test
    fun duplicate_cancel_savesNothing() = runTest {
        fillTitle("Emma")
        viewModel.onSaveClick()

        dialog().onSecondaryClick!!()

        assertTrue(firestore.addedBooks.isEmpty())
        assertNull(appUi.dialogFlow.value)
        assertFalse(state.saving)
    }

    @Test
    fun sameTitle_differentAuthors_isNotADuplicate() = runTest {
        firestore.books += TestData.readingBook.copy(id = "persuasion-2", authors = listOf("Jane Austen"))
        fillTitle("Persuasion")
        viewModel.onAuthorsChanged("Someone Else")

        viewModel.onSaveClick()

        assertEquals(1, firestore.addedBooks.size)
        assertNull(appUi.dialogFlow.value)
    }

    // endregion
}
