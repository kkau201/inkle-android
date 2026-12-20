package com.kaylakautai.inkle.ui.details.update

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.nav.NavigateBack
import com.kaylakautai.inkle.nav.UpdateBook
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.FakeFirestore
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.TestData.datedFinishedBook
import com.kaylakautai.inkle.testing.TestData.readingBook
import com.kaylakautai.inkle.testing.TestData.unsavedBook
import com.kaylakautai.inkle.testing.fakeContext
import com.kaylakautai.inkle.testing.str
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.ui.stamps.StampCelebrations
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar

/** The Update book screen: notes, rating, reading status and finished date. */
class UpdateViewModelTest : BaseViewModelTest() {

    private val firestore = FakeFirestore()
    private val clock = FakeClock()
    private val celebrations = StampCelebrations(clock)
    private lateinit var viewModel: UpdateViewModel

    private val state get() = viewModel.uiState.value
    private val thisYear = Calendar.getInstance().get(Calendar.YEAR)

    @Before
    fun setUp() {
        firestore.books = TestData.books + datedFinishedBook
    }

    private fun createViewModel(googleBookId: String) {
        viewModel = UpdateViewModel(
            firestore.repository,
            UpdateBook(googleBookId),
            celebrations,
            clock,
            services()
        )
    }

    private fun open(googleBookId: String) {
        createViewModel(googleBookId)
        viewModel.loadBook()
    }

    private fun lastUpdate(): Map<String, Any?> = firestore.bookUpdates.single().second

    // region Loading

    @Test
    fun open_readingBook_fillsFormFromShelf() = runTest {
        open(readingBook.googleBookId!!)

        assertTrue(state.isSaved)
        assertEquals(readingBook.id, state.bookId)
        assertEquals(readingBook, state.book)
        assertEquals("", state.noteInput)
        assertEquals(BookStatus.READING, state.selectedStatus)
        assertEquals(0, state.selectedRating)
        assertFalse(state.finishedOnError)
    }

    @Test
    fun open_notFinishedYet_finishedDateDefaultsToThisYear() = runTest {
        open(readingBook.googleBookId!!)

        assertEquals(thisYear, state.finishedYear)
        assertNull(state.finishedMonth)
        assertEquals("", state.finishedDay)
    }

    @Test
    fun open_finishedBook_showsNotesRatingAndFinishedDate() = runTest {
        open(datedFinishedBook.googleBookId!!)

        assertEquals(datedFinishedBook.notes, state.noteInput)
        assertEquals(4, state.selectedRating)
        assertEquals(BookStatus.FINISHED, state.selectedStatus)
        assertEquals(2025, state.finishedYear)
        assertEquals(3, state.finishedMonth)
        assertEquals("5", state.finishedDay)
    }

    @Test
    fun open_bookNotOnShelf_hasNothingToEdit() = runTest {
        open(unsavedBook.googleBookId!!)

        assertFalse(state.isSaved)
        assertNull(state.book)
        assertEquals(BookStatus.LIBRARY, state.selectedStatus)
    }

    @Test
    fun open_shelfReadFails_showsError() = runTest {
        firestore.booksError = FakeFirestore.unavailable()

        open(readingBook.googleBookId!!)

        assertNull(state.book)
        assertEquals(LoadingState.Failed("Firestore unavailable"), appUi.loadingFlow.value)
        assertErrorDialog(R.string.error_unknown)
    }

    // endregion

    // region Editing

    @Test
    fun notes_areLimited() {
        createViewModel(readingBook.googleBookId!!)

        viewModel.onNoteInputChanged("x".repeat(TextLimits.BOOK_NOTES + 5))

        assertEquals(TextLimits.BOOK_NOTES, state.noteInput.length)
    }

    @Test
    fun rating_canBeChanged() {
        createViewModel(readingBook.googleBookId!!)

        viewModel.onRatingChanged(3)

        assertEquals(3, state.selectedRating)
    }

    @Test
    fun choosingFinished_withNoYearYet_startsAtThisYear() {
        createViewModel(readingBook.googleBookId!!)

        viewModel.onStatusChanged(BookStatus.FINISHED)

        assertEquals(BookStatus.FINISHED, state.selectedStatus)
        assertEquals(thisYear, state.finishedYear)
    }

    @Test
    fun finishedYear_outsideAllowedRange_isIgnored() = runTest {
        open(datedFinishedBook.googleBookId!!)

        viewModel.onFinishedYearChanged(MIN_FINISHED_YEAR - 1)
        viewModel.onFinishedYearChanged(thisYear + 1)

        assertEquals(2025, state.finishedYear)
    }

    @Test
    fun finishedDay_keepsTwoDigitsAndClearingMonthClearsDay() = runTest {
        open(datedFinishedBook.googleBookId!!)

        viewModel.onFinishedDayChanged("1x23")
        assertEquals("12", state.finishedDay)

        viewModel.onFinishedMonthChanged(null)

        assertNull(state.finishedMonth)
        assertEquals("", state.finishedDay)
    }

    // endregion

    // region Saving

    @Test
    fun save_nothingChanged_saysSoAndWritesNothing() = runTest {
        open(datedFinishedBook.googleBookId!!)

        viewModel.onSaveClick()

        assertEquals(str(R.string.update_no_changes_made), appUi.toastFlow.value)
        assertTrue(firestore.bookUpdates.isEmpty())
    }

    @Test
    fun save_bookWithNoNotes_unchanged_saysNoChanges() = runTest {
        // No note is stored as missing; the empty field mustn't count as a change.
        open(readingBook.googleBookId!!)

        viewModel.onSaveClick()

        assertEquals(str(R.string.update_no_changes_made), appUi.toastFlow.value)
        assertTrue(firestore.bookUpdates.isEmpty())
    }

    @Test
    fun save_bookWithNoNotes_addingOne_savesIt() = runTest {
        open(readingBook.googleBookId!!)
        viewModel.onNoteInputChanged("Captain Wentworth!")

        viewModel.onSaveClick()

        assertEquals(mapOf(StoredBook.NOTES to "Captain Wentworth!"), lastUpdate())
    }

    @Test
    fun save_notesAndRating_writesOnlyThoseThenConfirmsAndGoesBack() = runTest {
        collectNavigation()
        open(datedFinishedBook.googleBookId!!)
        viewModel.onNoteInputChanged("Better on a second read.")
        viewModel.onRatingChanged(5)

        viewModel.onSaveClick()

        val (id, updates) = firestore.bookUpdates.single()
        assertEquals(datedFinishedBook.id, id)
        assertEquals(
            mapOf(StoredBook.NOTES to "Better on a second read.", StoredBook.RATING to 5.0),
            updates
        )
        assertEquals(str(R.string.update_book_success), appUi.toastFlow.value)
        assertEquals(listOf<NavigationEvent?>(NavigateBack), navigationEvents)
    }

    @Test
    fun save_inProgress_showsFullScreenLoaderAndIgnoresSecondTap() = runTest {
        collectNavigation()
        firestore.holdBookUpdates = true
        open(datedFinishedBook.googleBookId!!)
        viewModel.onRatingChanged(5)

        viewModel.onSaveClick()
        viewModel.onSaveClick()

        assertEquals(1, firestore.bookUpdates.size)
        assertEquals(
            LoadingState.Loading(LoadingState.LoadingType.FULL_SCREEN),
            appUi.loadingFlow.value
        )
        assertNull(appUi.toastFlow.value)
        assertTrue(navigationEvents.isEmpty())

        firestore.finishHeldBookUpdates()

        // No fixed wait: done as soon as Firestore confirms.
        assertEquals(str(R.string.update_book_success), appUi.toastFlow.value)
        assertEquals(LoadingState.Idle, appUi.loadingFlow.value)
        assertEquals(listOf<NavigationEvent?>(NavigateBack), navigationEvents)
    }

    @Test
    fun loadBook_knowsTheLatestYearToPick() = runTest {
        clock.set(2031, java.time.Month.MARCH, 9)

        open(readingBook.googleBookId!!)

        assertEquals(2031, state.maxFinishedYear)
    }

    @Test
    fun save_updatesTheSharedShelfSoDetailsShowsTheChange() = runTest {
        // As on the Dashboard: the shared shelf updates itself when the books change.
        firestore.repository.startListening(TestData.UID)
        open(readingBook.googleBookId!!)
        viewModel.onStatusChanged(BookStatus.FINISHED)

        viewModel.onSaveClick()

        val shelfCopy = firestore.repository.savedBooks.value.single { it.id == readingBook.id }
        assertEquals(BookStatus.FINISHED, shelfCopy.bookStatus)
    }

    @Test
    fun save_ratingCleared_removesIt() = runTest {
        open(datedFinishedBook.googleBookId!!)
        viewModel.onRatingChanged(0)

        viewModel.onSaveClick()

        val updates = lastUpdate()
        assertTrue(StoredBook.RATING in updates)
        assertNull(updates[StoredBook.RATING])
    }

    @Test
    fun save_readingToFinished_keepsStartDateAndSavesFinishedDate() = runTest {
        open(readingBook.googleBookId!!)
        viewModel.onStatusChanged(BookStatus.FINISHED)
        viewModel.onFinishedYearChanged(2025)
        viewModel.onFinishedMonthChanged(6)
        viewModel.onFinishedDayChanged("14")

        viewModel.onSaveClick()

        val updates = lastUpdate()
        assertFalse(StoredBook.STARTED_READING in updates)
        assertNotNull(updates[StoredBook.FINISHED_READING])
        assertEquals("14/06/2025", updates[StoredBook.FINISHED_ON])
        assertEquals(
            BookStatus.FINISHED,
            firestore.books.single { it.id == readingBook.id }.bookStatus
        )
    }

    @Test
    fun save_readingToFinishedThisYear_popsUpTheStampCard() = runTest {
        open(readingBook.googleBookId!!)
        viewModel.onStatusChanged(BookStatus.FINISHED) // this year by default

        viewModel.onSaveClick()

        assertEquals(readingBook.googleBookId, celebrations.pending.value)
    }

    @Test
    fun save_readingToFinishedInAnEarlierYear_noStampCard() = runTest {
        open(readingBook.googleBookId!!)
        viewModel.onStatusChanged(BookStatus.FINISHED)
        viewModel.onFinishedYearChanged(thisYear - 1)

        viewModel.onSaveClick()

        assertNull(celebrations.pending.value)
    }

    @Test
    fun save_alreadyFinishedBook_noStampCard() = runTest {
        // Editing a finished book's rating isn't finishing it again.
        open(datedFinishedBook.googleBookId!!)
        viewModel.onFinishedYearChanged(thisYear)
        viewModel.onRatingChanged(5)

        viewModel.onSaveClick()

        assertNull(celebrations.pending.value)
    }

    @Test
    fun save_finishedWithYearOnly_isAllowed() = runTest {
        open(readingBook.googleBookId!!)
        viewModel.onStatusChanged(BookStatus.FINISHED)
        viewModel.onFinishedYearChanged(2024)

        viewModel.onSaveClick()

        assertEquals("2024", lastUpdate()[StoredBook.FINISHED_ON])
    }

    @Test
    fun save_finishedOnDayThatDoesNotExist_flagsDateAndWritesNothing() = runTest {
        open(readingBook.googleBookId!!)
        viewModel.onStatusChanged(BookStatus.FINISHED)
        viewModel.onFinishedYearChanged(2023)
        viewModel.onFinishedMonthChanged(2)
        viewModel.onFinishedDayChanged("29")

        viewModel.onSaveClick()

        assertTrue(state.finishedOnError)
        assertTrue(firestore.bookUpdates.isEmpty())

        // Editing the date clears the error.
        viewModel.onFinishedDayChanged("28")
        assertFalse(state.finishedOnError)
    }

    @Test
    fun save_finishedToWantToRead_clearsAllDates() = runTest {
        open(datedFinishedBook.googleBookId!!)
        viewModel.onStatusChanged(BookStatus.LIBRARY)

        viewModel.onSaveClick()

        val updates = lastUpdate()
        assertNull(updates[StoredBook.STARTED_READING])
        assertNull(updates[StoredBook.FINISHED_READING])
        assertNull(updates[StoredBook.FINISHED_ON])
        assertTrue(
            listOf(StoredBook.STARTED_READING, StoredBook.FINISHED_READING, StoredBook.FINISHED_ON)
                .all { it in updates })
    }

    @Test
    fun save_wantToReadToReading_setsStartDate() = runTest {
        firestore.books = listOf(TestData.libraryBook.copy(notes = "Recommended by Anne"))
        open(TestData.libraryBook.googleBookId!!)
        viewModel.onStatusChanged(BookStatus.READING)

        viewModel.onSaveClick()

        val updates = lastUpdate()
        assertNotNull(updates[StoredBook.STARTED_READING])
        assertFalse(StoredBook.FINISHED_READING in updates)
        assertFalse(StoredBook.CURRENT_PAGE in updates)
    }

    @Test
    fun save_wantToReadToReading_withPage_savesThatPage() = runTest {
        firestore.books = listOf(TestData.libraryBook)
        open(TestData.libraryBook.googleBookId!!)
        viewModel.onStatusChanged(BookStatus.READING)
        viewModel.onCurrentPageChanged("4a2")

        assertEquals("42", state.currentPageInput)
        viewModel.onSaveClick()

        assertEquals(42, lastUpdate()[StoredBook.CURRENT_PAGE])
    }

    @Test
    fun open_readingBook_showsThePageTheyreOn() = runTest {
        firestore.books = listOf(TestData.readingBook.copy(currentPage = 140))

        open(TestData.readingBook.googleBookId!!)

        assertEquals("140", state.currentPageInput)
    }

    @Test
    fun save_readingBook_correctedPage_savesIt() = runTest {
        firestore.books = listOf(TestData.readingBook.copy(currentPage = 140))
        open(TestData.readingBook.googleBookId!!)

        viewModel.onCurrentPageChanged("152")
        viewModel.onSaveClick()

        assertEquals(152, lastUpdate()[StoredBook.CURRENT_PAGE])
    }

    @Test
    fun save_readingBook_pageCleared_removesIt() = runTest {
        firestore.books = listOf(TestData.readingBook.copy(currentPage = 140))
        open(TestData.readingBook.googleBookId!!)

        viewModel.onCurrentPageChanged("")
        viewModel.onSaveClick()

        // Removed rather than saved empty: progress then comes from the logged sessions.
        val updates = lastUpdate()
        assertTrue(StoredBook.CURRENT_PAGE in updates)
        assertNull(updates[StoredBook.CURRENT_PAGE])
    }

    @Test
    fun save_backToWantToRead_clearsThePage() = runTest {
        firestore.books = listOf(TestData.readingBook.copy(currentPage = 140))
        open(TestData.readingBook.googleBookId!!)

        viewModel.onStatusChanged(BookStatus.LIBRARY)
        viewModel.onSaveClick()

        val updates = lastUpdate()
        assertTrue(StoredBook.CURRENT_PAGE in updates)
        assertNull(updates[StoredBook.CURRENT_PAGE])
    }

    @Test
    fun currentPage_keepsDigitsOnly_upToTheHighestPage() = runTest {
        firestore.books = listOf(TestData.readingBook)
        open(TestData.readingBook.googleBookId!!)

        viewModel.onCurrentPageChanged("1a2b3c4d5e6f7")

        assertEquals("123456", state.currentPageInput)
    }

    @Test
    fun save_wantToReadToReading_pageOutOfRange_writesNothing() = runTest {
        firestore.books = listOf(TestData.libraryBook)
        open(TestData.libraryBook.googleBookId!!)
        viewModel.onStatusChanged(BookStatus.READING)
        viewModel.onCurrentPageChanged("0")

        viewModel.onSaveClick()

        assertTrue(state.currentPageError)
        assertTrue(firestore.bookUpdates.isEmpty())
    }

    @Test
    fun save_fails_showsErrorAndStays() = runTest {
        collectNavigation()
        firestore.bookUpdateError = FakeFirestore.unavailable()
        open(datedFinishedBook.googleBookId!!)
        viewModel.onRatingChanged(5)

        viewModel.onSaveClick()

        assertEquals(str(R.string.update_book_error), appUi.toastFlow.value)
        assertEquals(LoadingState.Idle, appUi.loadingFlow.value)
        assertTrue(navigationEvents.isEmpty())
        assertEquals(5, state.selectedRating)
    }

    @Test
    fun save_failsThenRetried_saves() = runTest {
        collectNavigation()
        firestore.bookUpdateError = FakeFirestore.unavailable()
        open(datedFinishedBook.googleBookId!!)
        viewModel.onRatingChanged(5)
        viewModel.onSaveClick()

        firestore.bookUpdateError = null
        viewModel.onSaveClick()

        assertEquals(2, firestore.bookUpdates.size)
        assertEquals(str(R.string.update_book_success), appUi.toastFlow.value)
        assertEquals(listOf<NavigationEvent?>(NavigateBack), navigationEvents)
    }

    @Test
    fun save_offline_savesLocallyGoesBackAndSaysItWillSync() = runTest {
        collectNavigation()
        firestore.online = false
        open(datedFinishedBook.googleBookId!!)
        viewModel.onRatingChanged(5)

        viewModel.onSaveClick()

        assertEquals(str(R.string.saved_offline_toast), appUi.toastFlow.value)
        assertEquals(LoadingState.Idle, appUi.loadingFlow.value)
        assertEquals(listOf<NavigationEvent?>(NavigateBack), navigationEvents)
        assertEquals(5.0, firestore.books.single { it.id == datedFinishedBook.id }.rating)
    }

    @Test
    fun save_beforeBookLoaded_writesNothing() {
        createViewModel(readingBook.googleBookId!!)
        viewModel.onRatingChanged(5)

        viewModel.onSaveClick()

        assertTrue(firestore.bookUpdates.isEmpty())
    }

    // endregion

    // region Fixing the details of a book added by hand

    /** Added by hand with a typo, and already 100 pages in. */
    private val typoBook = readingBook.copy(
        id = "manual-doc",
        googleBookId = "manual:3f2c9a1e-0000-4000-8000-000000000003",
        title = "Dnue",
        authors = listOf("Frank Herbet"),
        pageCount = 400,
        currentPage = 100
    )

    private fun openTypoBook() {
        firestore.books += typoBook
        open(typoBook.googleBookId!!)
    }

    @Test
    fun details_manualBook_startsFromTheSavedCopy() = runTest {
        openTypoBook()

        assertTrue(state.isManual)
        assertEquals("Dnue", state.titleInput)
        assertEquals(listOf("Frank Herbet"), state.authors)
        assertEquals("400", state.pagesInput)
    }

    @Test
    fun details_googleBook_hasNoDetailsToEdit() = runTest {
        open(readingBook.googleBookId!!)
        viewModel.onTitleChanged("Something else")
        viewModel.onNoteInputChanged("a note")

        viewModel.onSaveClick()

        assertFalse(state.isManual)
        // Only the note: a Google book's title is never written.
        assertEquals(setOf(StoredBook.NOTES), lastUpdate().keys)
    }

    @Test
    fun details_saveWritesTheFixesWithTheOtherChangesInOneUpdate() = runTest {
        collectNavigation()
        openTypoBook()
        viewModel.onTitleChanged("  Dune ")
        viewModel.onRemoveAuthor("Frank Herbet")
        viewModel.onAuthorInputChanged("Frank Herbert")
        viewModel.onAddAuthor()
        viewModel.onPagesChanged("412")
        viewModel.onNoteInputChanged("Spice")

        viewModel.onSaveClick()

        val (id, updates) = firestore.bookUpdates.single()
        assertEquals("manual-doc", id)
        assertEquals(
            mapOf(
                StoredBook.NOTES to "Spice",
                StoredBook.TITLE to "Dune",
                StoredBook.AUTHORS to listOf("Frank Herbert"),
                StoredBook.PAGE_COUNT to 412
            ),
            updates
        )
        assertEquals(str(R.string.update_book_success), appUi.toastFlow.value)
        assertEquals(listOf<NavigationEvent?>(NavigateBack), navigationEvents)
    }

    @Test
    fun details_onlyWhatChangedIsWritten() = runTest {
        openTypoBook()
        viewModel.onTitleChanged("Dune")

        viewModel.onSaveClick()

        assertEquals(mapOf<String, Any?>(StoredBook.TITLE to "Dune"), lastUpdate())
    }

    @Test
    fun details_nothingChanged_saysSoAndWritesNothing() = runTest {
        openTypoBook()

        viewModel.onSaveClick()

        assertTrue(firestore.bookUpdates.isEmpty())
        assertEquals(str(R.string.update_no_changes_made), appUi.toastFlow.value)
    }

    @Test
    fun details_aNameTypedButNotEntered_isNotLost() = runTest {
        openTypoBook()
        viewModel.onAuthorInputChanged("Brian Herbert")

        viewModel.onSaveClick()

        assertEquals(listOf("Frank Herbet", "Brian Herbert"), lastUpdate()[StoredBook.AUTHORS])
    }

    @Test
    fun details_clearingAuthorsAndPages_removesThoseFields() = runTest {
        openTypoBook()
        viewModel.onRemoveAuthor("Frank Herbet")
        viewModel.onPagesChanged("")

        viewModel.onSaveClick()

        val updates = lastUpdate()
        assertTrue(updates.containsKey(StoredBook.AUTHORS))
        assertNull(updates[StoredBook.AUTHORS])
        assertTrue(updates.containsKey(StoredBook.PAGE_COUNT))
        assertNull(updates[StoredBook.PAGE_COUNT])
    }

    @Test
    fun details_titleIsRequired() = runTest {
        openTypoBook()
        viewModel.onTitleChanged("   ")

        viewModel.onSaveClick()

        assertEquals(str(R.string.add_book_title_required), state.titleError)
        assertTrue(firestore.bookUpdates.isEmpty())
    }

    @Test
    fun details_tooManyAuthors_isRejected() = runTest {
        openTypoBook()
        repeat(StoredBook.MAX_AUTHORS) { index ->
            viewModel.onAuthorInputChanged("Author $index")
            viewModel.onAddAuthor()
        }
        viewModel.onAuthorInputChanged("One too many")

        viewModel.onSaveClick()

        assertNotNull(state.authorsError)
        assertTrue(firestore.bookUpdates.isEmpty())
    }

    @Test
    fun details_fewerPagesThanTheReaderHasReached_isRejected() = runTest {
        openTypoBook()
        viewModel.onPagesChanged("99")

        viewModel.onSaveClick()

        assertEquals(str(R.string.update_pages_below_progress), state.pagesError)
        assertTrue(firestore.bookUpdates.isEmpty())
    }

    @Test
    fun details_pagesEqualToProgress_areAllowed() = runTest {
        openTypoBook()
        viewModel.onPagesChanged("100")

        viewModel.onSaveClick()

        assertEquals(100, lastUpdate()[StoredBook.PAGE_COUNT])
    }

    @Test
    fun details_pagesBelowTheOldProgress_areAllowedOnceNoLongerReading() = runTest {
        openTypoBook()
        viewModel.onStatusChanged(BookStatus.LIBRARY)
        viewModel.onPagesChanged("50")

        viewModel.onSaveClick()

        assertEquals(50, lastUpdate()[StoredBook.PAGE_COUNT])
    }

    @Test
    fun details_aProblemHereIsShownTogetherWithOneInTheStatus() = runTest {
        openTypoBook()
        viewModel.onTitleChanged("")
        viewModel.onStatusChanged(BookStatus.FINISHED)
        viewModel.onFinishedMonthChanged(2)
        viewModel.onFinishedDayChanged("31")

        viewModel.onSaveClick()

        assertNotNull(state.titleError)
        assertTrue(state.finishedOnError)
        assertTrue(firestore.bookUpdates.isEmpty())
    }

    @Test
    fun details_editingTheTitleClearsItsError() = runTest {
        openTypoBook()
        viewModel.onTitleChanged("")
        viewModel.onSaveClick()

        viewModel.onTitleChanged("Dune")

        assertNull(state.titleError)
    }

    // endregion

    @Test
    fun save_markingReadingAsDidNotFinish_setsFlagAndKeepsProgress() = runTest {
        firestore.repository.startListening(TestData.UID)
        open(readingBook.googleBookId!!)
        viewModel.onStatusChanged(BookStatus.DID_NOT_FINISH)

        viewModel.onSaveClick()

        val updates = lastUpdate()
        assertEquals(true, updates[StoredBook.DID_NOT_FINISH])
        assertNull(updates[StoredBook.FINISHED_READING])
        val shelfCopy = firestore.repository.savedBooks.value.single { it.id == readingBook.id }
        assertEquals(BookStatus.DID_NOT_FINISH, shelfCopy.bookStatus)
    }

    @Test
    fun cancel_goesBack() = runTest {
        collectNavigation()
        createViewModel(readingBook.googleBookId!!)

        viewModel.onCancelClick()

        assertEquals(listOf<NavigationEvent?>(NavigateBack), navigationEvents)
    }
}