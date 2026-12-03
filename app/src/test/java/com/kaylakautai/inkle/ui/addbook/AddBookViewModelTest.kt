package com.kaylakautai.inkle.ui.addbook

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.ErrorType
import com.kaylakautai.inkle.data.RemoteResult
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.repo.BookRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.model.isManualBookId
import com.kaylakautai.inkle.nav.AddBook
import com.kaylakautai.inkle.nav.Details
import com.kaylakautai.inkle.nav.NavigateBack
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

@OptIn(ExperimentalCoroutinesApi::class)
class AddBookViewModelTest : BaseViewModelTest() {

    private val authRepository = FakeAuthRepository().apply { current = TestData.authUser }
    private val firestore = FakeFirestore(currentUserId = { authRepository.currentUserId })
    private val fireRepository = firestore.repository
    private val bookRepository = mockk<BookRepository>()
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
            bookRepository,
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

    /** Types a name and presses Enter, as the Authors field does. */
    private fun addAuthor(name: String) {
        viewModel.onAuthorInputChanged(name)
        viewModel.onAddAuthor()
    }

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
        assertEquals(listOf("Jane Austen"), state.authors)
        assertEquals("474", state.pages)
    }

    // region Editing a manual book's details

    /** A saved manual book with a typo in it, and progress that the edit must not touch. */
    private val typoBook = TestData.unsavedBook.copy(
        id = "manual-doc",
        googleBookId = "manual:3f2c9a1e-0000-4000-8000-000000000002",
        userId = TestData.UID,
        title = "Dnue",
        authors = listOf("Frank Herbet"),
        pageCount = 400,
        currentPage = 100
    )

    private suspend fun startEditing(book: MBook = typoBook) {
        firestore.books = TestData.books + book
        fireRepository.startListening(TestData.UID)
        fireRepository.fetchSavedBooksByUser()
        createViewModel(AddBook(editBookId = book.googleBookId))
    }

    @Test
    fun edit_startsFromTheSavedCopy() = runTest {
        startEditing()

        assertTrue(state.isEditing)
        assertEquals("Dnue", state.title)
        assertEquals(listOf("Frank Herbet"), state.authors)
        assertEquals("400", state.pages)
    }

    @Test
    fun edit_savingChangesOnlyTheDetailsOfThatBook() = runTest {
        collectNavigation()
        startEditing()
        viewModel.onTitleChanged("Dune")
        viewModel.onRemoveAuthor("Frank Herbet")
        addAuthor("Frank Herbert")
        viewModel.onPagesChanged("412")

        viewModel.onSaveClick()
        runCurrent()

        val (id, updates) = firestore.bookUpdates.single()
        assertEquals("manual-doc", id)
        assertEquals(
            mapOf(
                StoredBook.TITLE to "Dune",
                StoredBook.AUTHORS to listOf("Frank Herbert"),
                StoredBook.PAGE_COUNT to 412
            ),
            updates
        )
        // Never a new book: its id, status, progress and sessions stay as they are.
        assertTrue(firestore.addedBooks.isEmpty())
        assertEquals(str(R.string.update_book_success), appUi.toastFlow.value)
        assertEquals(NavigateBack, navigationEvents.last())
    }

    @Test
    fun edit_clearingAuthorsAndPages_removesThoseFields() = runTest {
        startEditing()
        viewModel.onRemoveAuthor("Frank Herbet")
        viewModel.onPagesChanged("")

        viewModel.onSaveClick()
        runCurrent()

        val updates = firestore.bookUpdates.single().second
        assertTrue(updates.containsKey(StoredBook.AUTHORS))
        assertNull(updates[StoredBook.AUTHORS])
        assertTrue(updates.containsKey(StoredBook.PAGE_COUNT))
        assertNull(updates[StoredBook.PAGE_COUNT])
    }

    @Test
    fun edit_noChanges_saysSoWithoutWriting() = runTest {
        collectNavigation()
        startEditing()

        viewModel.onSaveClick()
        runCurrent()

        assertTrue(firestore.bookUpdates.isEmpty())
        assertEquals(str(R.string.update_no_changes_made), appUi.toastFlow.value)
        assertEquals(NavigateBack, navigationEvents.last())
    }

    @Test
    fun edit_titleIsStillRequired() = runTest {
        startEditing()
        viewModel.onTitleChanged("   ")

        viewModel.onSaveClick()
        runCurrent()

        assertEquals(str(R.string.add_book_title_required), state.titleError)
        assertTrue(firestore.bookUpdates.isEmpty())
    }

    @Test
    fun edit_fewerPagesThanTheReaderHasReached_isRejected() = runTest {
        startEditing()
        viewModel.onPagesChanged("99")

        viewModel.onSaveClick()
        runCurrent()

        assertNotNull(state.pagesError)
        assertTrue(firestore.bookUpdates.isEmpty())
        assertFalse(state.saving)
    }

    @Test
    fun edit_pagesEqualToProgress_areAllowed() = runTest {
        startEditing()
        viewModel.onPagesChanged("100")

        viewModel.onSaveClick()
        runCurrent()

        assertEquals(100, firestore.bookUpdates.single().second[StoredBook.PAGE_COUNT])
    }

    @Test
    fun edit_sameTitleAsAnotherBook_isNotTreatedAsADuplicate() = runTest {
        startEditing()
        viewModel.onTitleChanged(TestData.readingBook.title.orEmpty())

        viewModel.onSaveClick()
        runCurrent()

        assertNull(appUi.dialogFlow.value)
        assertEquals(1, firestore.bookUpdates.size)
    }

    @Test
    fun edit_failure_showsAnErrorStaysAndCanBeRetried() = runTest {
        collectNavigation()
        startEditing()
        viewModel.onTitleChanged("Dune")
        firestore.bookUpdateError = IllegalStateException("rejected")

        viewModel.onSaveClick()
        runCurrent()

        assertEquals(str(R.string.update_book_error), appUi.toastFlow.value)
        assertTrue(navigationEvents.filterIsInstance<NavigateBack>().isEmpty())
        assertFalse(state.saving)

        firestore.bookUpdateError = null
        viewModel.onSaveClick()
        runCurrent()

        assertEquals(str(R.string.update_book_success), appUi.toastFlow.value)
        assertEquals(NavigateBack, navigationEvents.last())
    }

    @Test
    fun edit_savingTwiceQuickly_updatesOnce() = runTest {
        startEditing()
        viewModel.onTitleChanged("Dune")

        viewModel.onSaveClick()
        viewModel.onSaveClick()
        runCurrent()

        assertEquals(1, firestore.bookUpdates.size)
    }

    // endregion

    // region Scanned cover: matches and lines

    private val dune = TestData.readingBook.copy(googleBookId = "dune-id", title = "Dune", authors = listOf("Frank Herbert"))
    private val coverRoute = AddBook(
        title = "Dune",
        authors = "Frank Herbert",
        fromCover = true,
        coverLines = listOf("Dune", "Frank Herbert")
    )

    private fun givenSearch(query: String, result: RemoteResult<List<MBook>>) {
        every { bookRepository.getBooksByQuery(query) } returns flowOf(RemoteResult.Loading, result)
    }

    /** Exactly what typing the title into Search sends. */
    private val preciseQuery = "Dune"

    @Test
    fun cover_matchesFoundForThePreciseQuery_areOffered() = runTest {
        givenSearch(preciseQuery, RemoteResult.Success(listOf(dune)))

        createViewModel(coverRoute)
        runCurrent()

        assertEquals(
            listOf(CoverMatch("dune-id", "Dune", "Frank Herbert", authorNames = listOf("Frank Herbert"))),
            state.matches
        )
        assertFalse(state.findingMatches)
    }

    @Test
    fun cover_nothingForThePreciseQuery_triesALooserOne() = runTest {
        givenSearch(preciseQuery, RemoteResult.Success(emptyList()))
        givenSearch("Dune Frank Herbert", RemoteResult.Success(listOf(dune)))

        createViewModel(coverRoute)
        runCurrent()

        assertEquals("dune-id", state.matches.single().bookId)
    }

    @Test
    fun cover_noMatchAnywhere_leavesTheFormToFillIn() = runTest {
        every { bookRepository.getBooksByQuery(any()) } returns
            flowOf(RemoteResult.Success(emptyList()))

        createViewModel(coverRoute)
        runCurrent()

        assertTrue(state.matches.isEmpty())
        assertFalse(state.findingMatches)
        assertEquals("Dune", state.title)
    }

    @Test
    fun cover_offline_showsNoMatchesAndStopsAfterTheFirstError() = runTest {
        every { bookRepository.getBooksByQuery(any()) } returns
            flowOf(RemoteResult.Error(ErrorType.NoInternetException))

        createViewModel(coverRoute)
        runCurrent()

        assertTrue(state.matches.isEmpty())
        assertFalse(state.findingMatches)
        verify(exactly = 1) { bookRepository.getBooksByQuery(any()) }
    }

    @Test
    fun cover_booksByTheGuessedAuthor_comeFirstButNothingIsHidden() = runTest {
        val other = dune.copy(googleBookId = "other", title = "Dune Guide", authors = listOf("Someone Else"))
        givenSearch(preciseQuery, RemoteResult.Success(listOf(other, dune)))

        createViewModel(coverRoute)
        runCurrent()

        assertEquals(listOf("dune-id", "other"), state.matches.map { it.bookId })
    }

    @Test
    fun cover_atMostThreeMatches() = runTest {
        val many = (1..6).map { dune.copy(googleBookId = "id$it", title = "Dune $it") }
        givenSearch(preciseQuery, RemoteResult.Success(many))

        createViewModel(coverRoute)
        runCurrent()

        assertEquals(3, state.matches.size)
    }

    @Test
    fun notFromACover_neverSearches() = runTest {
        createViewModel(AddBook(title = "Dune"))
        runCurrent()

        verify(exactly = 0) { bookRepository.getBooksByQuery(any()) }
        assertFalse(state.findingMatches)
    }

    @Test
    fun onOpenMatch_opensItsDetailsOnTopOfTheForm_soBackReturnsToIt() = runTest {
        collectNavigation()

        viewModel.onOpenMatch("dune-id")

        assertEquals(
            NavigateTo(Details("dune-id")),
            navigationEvents.filterIsInstance<NavigateTo>().single()
        )
    }

    @Test
    fun onMatchClick_previewsTheMatchWithoutLeavingTheForm() = runTest {
        collectNavigation()
        showMatches(dune.copy(description = "Spice.", pageCount = 412, imgUrl = "https://img"))

        viewModel.onMatchClick("dune-id")

        assertEquals("dune-id", state.previewMatchId)
        val match = state.matches.single()
        assertEquals("Spice.", match.description)
        assertEquals(412, match.pageCount)
        assertEquals("https://img", match.imageUrl)
        assertTrue(navigationEvents.filterIsInstance<NavigateTo>().isEmpty())
    }

    @Test
    fun onDismissPreview_closesIt() = runTest {
        showMatches(dune)
        viewModel.onMatchClick("dune-id")

        viewModel.onDismissPreview()

        assertNull(state.previewMatchId)
    }

    @Test
    fun onOpenMatch_closesThePreviewAndOpensDetails() = runTest {
        collectNavigation()
        showMatches(dune)
        viewModel.onMatchClick("dune-id")

        viewModel.onOpenMatch("dune-id")

        assertNull(state.previewMatchId)
        assertEquals(NavigateTo(Details("dune-id")), navigationEvents.filterIsInstance<NavigateTo>().single())
    }

    @Test
    fun onAddMatchToShelf_savesItAsLibraryAndGoesBack() = runTest {
        collectNavigation()
        showMatches(dune.copy(pageCount = 412))
        viewModel.onMatchClick("dune-id")

        viewModel.onAddMatchToShelf("dune-id")
        runCurrent()

        val doc = savedDocument()
        assertEquals("dune-id", doc[StoredBook.GOOGLE_BOOK_ID])
        assertEquals(TestData.UID, doc[StoredBook.USER_ID])
        assertEquals("Dune", doc[StoredBook.TITLE])
        assertEquals(listOf("Frank Herbert"), doc[StoredBook.AUTHORS])
        assertEquals(412, doc[StoredBook.PAGE_COUNT])
        assertFalse(StoredBook.STARTED_READING in doc)
        assertFalse(StoredBook.FINISHED_READING in doc)
        assertEquals(str(R.string.book_saved_toast), appUi.toastFlow.value)
        assertNull(state.previewMatchId)
        assertEquals(NavigateBack, navigationEvents.last())
    }

    @Test
    fun onAddMatchToShelf_twiceQuickly_savesOnce() = runTest {
        collectNavigation()
        showMatches(dune)

        viewModel.onAddMatchToShelf("dune-id")
        viewModel.onAddMatchToShelf("dune-id")
        runCurrent()

        assertEquals(1, firestore.addedBooks.size)
    }

    @Test
    fun onAddMatchToShelf_failure_showsAnErrorAndStaysOnTheForm() = runTest {
        collectNavigation()
        showMatches(dune)
        firestore.bookAddError = FakeFirestore.unavailable()

        viewModel.onAddMatchToShelf("dune-id")
        runCurrent()

        assertEquals(str(R.string.book_save_error), appUi.toastFlow.value)
        assertTrue(navigationEvents.filterIsInstance<NavigateBack>().isEmpty())
        assertFalse(state.saving)

        // It can be tried again.
        firestore.bookAddError = null
        viewModel.onAddMatchToShelf("dune-id")
        runCurrent()

        assertEquals(str(R.string.book_saved_toast), appUi.toastFlow.value)
        assertEquals(NavigateBack, navigationEvents.last())
    }

    @Test
    fun onAddMatchToShelf_alreadyOnTheShelf_opensItInstead() = runTest {
        collectNavigation()
        showMatches(TestData.readingBook)

        viewModel.onAddMatchToShelf(TestData.readingBook.googleBookId!!)
        runCurrent()

        assertTrue(firestore.addedBooks.isEmpty())
        assertEquals(
            NavigateTo(Details(TestData.readingBook.googleBookId!!)),
            navigationEvents.filterIsInstance<NavigateTo>().single()
        )
    }

    private suspend fun TestScope.showMatches(vararg books: MBook) {
        givenSearch(preciseQuery, RemoteResult.Success(books.toList()))
        // As on the Dashboard, the shelf is loaded and kept up to date before this screen opens.
        fireRepository.startListening(TestData.UID)
        fireRepository.fetchSavedBooksByUser()
        createViewModel(coverRoute)
        runCurrent()
    }

    private suspend fun saveToShelf(book: MBook) {
        firestore.books += book.copy(id = "saved-${book.googleBookId}", userId = TestData.UID)
        fireRepository.fetchSavedBooksByUser()
    }

    @Test
    fun cover_matchOnTheShelf_isMarked() = runTest {
        val owned = TestData.readingBook
        showMatches(owned.copy(title = "Owned"), dune)

        // (The one by the guessed author is listed first, whichever way round Google sent them.)
        assertEquals(
            mapOf(owned.googleBookId to true, "dune-id" to false),
            state.matches.associate { it.bookId to it.onShelf }
        )
    }

    @Test
    fun cover_matchSavedWhileAway_isMarkedAndTheFormClosesOnReturn() = runTest {
        collectNavigation()
        showMatches(dune)
        viewModel.onOpenMatch("dune-id")

        saveToShelf(dune)
        assertTrue(state.matches.single().onShelf)
        viewModel.onScreenShown()

        assertEquals(NavigateBack, navigationEvents.last())
    }

    @Test
    fun cover_returningWithoutSaving_keepsTheForm() = runTest {
        collectNavigation()
        showMatches(dune)
        viewModel.onOpenMatch("dune-id")
        navigationEvents.clear()

        viewModel.onScreenShown()

        assertTrue(navigationEvents.isEmpty())
    }

    @Test
    fun cover_openingAMatchAlreadyOnTheShelf_doesNotCloseTheFormOnReturn() = runTest {
        collectNavigation()
        showMatches(TestData.readingBook)
        viewModel.onOpenMatch(TestData.readingBook.googleBookId!!)
        navigationEvents.clear()

        viewModel.onScreenShown()

        assertTrue(navigationEvents.isEmpty())
    }

    @Test
    fun cover_theFormClosesOnlyOnce() = runTest {
        collectNavigation()
        showMatches(dune)
        viewModel.onOpenMatch("dune-id")
        saveToShelf(dune)
        viewModel.onScreenShown()
        navigationEvents.clear()

        viewModel.onScreenShown()

        assertTrue(navigationEvents.isEmpty())
    }

    @Test
    fun coverLines_canBecomeTheTitleOrAnAuthor() = runTest {
        every { bookRepository.getBooksByQuery(any()) } returns
            flowOf(RemoteResult.Success(emptyList()))
        createViewModel(AddBook(fromCover = true, coverLines = listOf("Wrong Title", "Frank Herbert")))
        runCurrent()
        assertEquals(listOf("Wrong Title", "Frank Herbert"), state.coverLines)

        viewModel.onUseLineAsTitle("Dune")
        viewModel.onUseLineAsAuthor("Frank Herbert")

        assertEquals("Dune", state.title)
        assertEquals(listOf("Frank Herbert"), state.authors)
        assertEquals("", state.authorInput)
    }

    // endregion

    @Test
    fun checkBeforeSaving_isOnlyForAFormFilledFromACover() {
        assertFalse(state.checkBeforeSaving)

        createViewModel(AddBook(title = "Emma", fromCover = true))

        assertTrue(state.checkBeforeSaving)
    }

    @Test
    fun authors_fromTheRoute_becomePills() {
        createViewModel(AddBook(title = "Emma", authors = "Jane Austen, Ann Radcliffe\n jane austen ,, "))

        assertEquals(listOf("Jane Austen", "Ann Radcliffe"), state.authors)
    }

    @Test
    fun title_canBeClearedInOneStep() {
        fillTitle("Dune")

        viewModel.onTitleChanged("")

        assertEquals("", state.title)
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
    fun enter_turnsTheTypedNameIntoAPill_andClearsTheInput() {
        viewModel.onAuthorInputChanged("  Jane Austen ")

        viewModel.onAddAuthor()

        assertEquals(listOf("Jane Austen"), state.authors)
        assertEquals("", state.authorInput)
    }

    @Test
    fun enter_withNothingTyped_addsNothing() {
        viewModel.onAuthorInputChanged("   ")

        viewModel.onAddAuthor()

        assertTrue(state.authors.isEmpty())
    }

    @Test
    fun enter_addsPillsInTheOrderTyped() {
        addAuthor("Jane Austen")
        addAuthor("Ann Radcliffe")
        addAuthor("Mary Shelley")

        assertEquals(listOf("Jane Austen", "Ann Radcliffe", "Mary Shelley"), state.authors)
    }

    @Test
    fun enter_aNameAlreadyAdded_isNotAddedTwice_ignoringCase() {
        addAuthor("Jane Austen")

        addAuthor("jane austen")

        assertEquals(listOf("Jane Austen"), state.authors)
        assertEquals("", state.authorInput)
    }

    @Test
    fun removingAPill_removesOnlyThatName() {
        addAuthor("Jane Austen")
        addAuthor("Ann Radcliffe")

        viewModel.onRemoveAuthor("Jane Austen")

        assertEquals(listOf("Ann Radcliffe"), state.authors)
    }

    @Test
    fun authors_areSavedInOrder() = runTest {
        fillTitle()
        addAuthor("Jane Austen")
        addAuthor("Ann Radcliffe")

        viewModel.onSaveClick()

        assertEquals(listOf("Jane Austen", "Ann Radcliffe"), savedDocument()[StoredBook.AUTHORS])
    }

    @Test
    fun authors_aNameTypedButNotEntered_isStillSaved() = runTest {
        fillTitle()
        addAuthor("Jane Austen")
        viewModel.onAuthorInputChanged("  Ann Radcliffe ")

        viewModel.onSaveClick()

        assertEquals(listOf("Jane Austen", "Ann Radcliffe"), savedDocument()[StoredBook.AUTHORS])
    }

    @Test
    fun authors_noneAdded_storesNoAuthors() = runTest {
        fillTitle()
        viewModel.onAuthorInputChanged("   ")

        viewModel.onSaveClick()

        assertFalse(StoredBook.AUTHORS in savedDocument())
    }

    @Test
    fun authors_anEleventh_isRejectedWithAnError() {
        repeat(StoredBook.MAX_AUTHORS) { addAuthor("Author $it") }

        addAuthor("One too many")

        assertEquals(StoredBook.MAX_AUTHORS, state.authors.size)
        assertEquals(str(R.string.add_book_authors_too_many), state.authorsError)
        // What was typed stays, so nothing is lost.
        assertEquals("One too many", state.authorInput)
    }

    @Test
    fun authors_tenIsAllowed() = runTest {
        fillTitle()
        repeat(StoredBook.MAX_AUTHORS) { addAuthor("Author $it") }

        viewModel.onSaveClick()

        assertEquals(StoredBook.MAX_AUTHORS, (savedDocument()[StoredBook.AUTHORS] as List<*>).size)
    }

    @Test
    fun authors_tenPillsAndAPendingNameOnSave_isRejected() = runTest {
        fillTitle()
        repeat(StoredBook.MAX_AUTHORS) { addAuthor("Author $it") }
        viewModel.onAuthorInputChanged("One too many")

        viewModel.onSaveClick()

        assertEquals(str(R.string.add_book_authors_too_many), state.authorsError)
        assertTrue(firestore.addedBooks.isEmpty())
    }

    @Test
    fun authorName_isCutToTheLimitAsTyped() {
        viewModel.onAuthorInputChanged("a".repeat(TextLimits.AUTHOR_NAME + 25))

        assertEquals(TextLimits.AUTHOR_NAME, state.authorInput.length)
    }

    @Test
    fun authorName_atTheLimit_isKept() = runTest {
        fillTitle()
        val name = "a".repeat(TextLimits.AUTHOR_NAME)
        addAuthor(name)

        viewModel.onSaveClick()

        assertEquals(listOf(name), savedDocument()[StoredBook.AUTHORS])
    }

    @Test
    fun typingAfterAnAuthorsError_clearsIt() {
        repeat(StoredBook.MAX_AUTHORS) { addAuthor("Author $it") }
        addAuthor("One too many")

        viewModel.onAuthorInputChanged("x")

        assertNull(state.authorsError)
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
        addAuthor("jane  austen")

        viewModel.onSaveClick()

        assertEquals(str(R.string.add_book_duplicate_message), dialog().message)
        assertTrue(firestore.addedBooks.isEmpty())
    }

    @Test
    fun duplicate_addAnyway_savesIt() = runTest {
        collectNavigation()
        firestore.books += TestData.readingBook.copy(id = "persuasion-2", authors = listOf("Jane Austen"))
        fillTitle("Persuasion")
        addAuthor("Jane Austen")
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
        addAuthor("Someone Else")

        viewModel.onSaveClick()

        assertEquals(1, firestore.addedBooks.size)
        assertNull(appUi.dialogFlow.value)
    }

    // endregion
}
