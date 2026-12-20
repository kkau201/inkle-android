package com.kaylakautai.inkle.ui.session.catchup

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.data.RemoteResult
import com.kaylakautai.inkle.repo.BookRepository
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.FakeRecapAgreement
import com.kaylakautai.inkle.testing.FakeRecapCache
import com.kaylakautai.inkle.testing.FakeRecapQuota
import com.kaylakautai.inkle.testing.FakeRecapGenerator
import com.kaylakautai.inkle.testing.FakeSharedPreferences
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.str
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CatchUpViewModelTest : BaseViewModelTest() {

    /** A Google book being read, 500 pages long. */
    private val book = TestData.readingBook.copy(authors = listOf("Lewis Carroll"), pageCount = 500)
    private val bookId = book.googleBookId!!

    private val bookRepository = mockk<BookRepository>()
    private val generator = FakeRecapGenerator()
    private val agreement = FakeRecapAgreement(agreed = true)
    private val cache = FakeRecapCache()
    private val quota = FakeRecapQuota()
    private val appSettings = AppSettings(FakeSharedPreferences())
    private lateinit var viewModel: CatchUpViewModel

    private val state get() = viewModel.uiState.value

    @Before
    fun setUp() {
        givenDescription("<p>A girl falls down a rabbit hole.</p>")
        createViewModel()
    }

    private fun createViewModel() {
        viewModel = CatchUpViewModel(bookRepository, generator, agreement, cache, quota, appSettings, services())
    }

    private fun givenDescription(description: String?) {
        every { bookRepository.getBookInfo(bookId) } returns
            flowOf(RemoteResult.Loading, RemoteResult.Success(book.copy(description = description)))
    }

    /** The reader is on page 235 of 500: 47%. */
    private fun open() = viewModel.onOpen(book, place = 235)

    private fun TestScope.summarise(chapter: String = "12") {
        viewModel.onInputChanged(chapter)
        viewModel.onSummarise()
        runCurrent()
    }

    // region Opening

    @Test
    fun open_anEligibleBook_opensTheSheetOnTheForm() {
        open()

        val opened = state.book!!
        assertEquals(bookId, opened.bookId)
        assertEquals(235, opened.place)
        assertEquals(47, opened.percent)
        assertEquals(CatchUpResult.Asking, state.result)
        assertEquals(ChapterMode.NUMBER, state.mode)
        assertEquals(RecapScope.THIS_CHAPTER, state.scope)
        assertTrue(state.summariesAvailable)
    }

    @Test
    fun open_aBookThatIsNotEligible_doesNothing() {
        viewModel.onOpen(book, place = 5)
        viewModel.onOpen(book.copy(pageCount = null), place = 235)
        viewModel.onOpen(TestData.libraryBook.copy(pageCount = 500), place = 235)

        assertNull(state.book)
        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun open_whenDisabledInSettings_doesNothingAndExposesDisabledState() {
        appSettings.setAiSummariesEnabled(false)

        open()

        assertFalse(state.enabled)
        assertNull(state.book)
        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun disablingInSettingsWhileSheetIsOpen_closesTheSheet() {
        open()
        assertEquals(bookId, state.book?.bookId)

        appSettings.setAiSummariesEnabled(false)

        assertFalse(state.enabled)
        assertNull(state.book)
    }

    @Test
    fun open_firstTime_warnsAboutSpoilersAndDataSent_andOpensNothingYet() {
        agreement.agreed = false

        open()

        assertNull(state.book)
        assertEquals(str(R.string.catch_up_agreement_title), dialog().title)
        assertEquals(str(R.string.catch_up_agreement_message), dialog().message)
        assertEquals(str(R.string.catch_up_agreement_agree), dialog().primaryButtonText)
    }

    @Test
    fun open_agreeing_isRememberedAndOpensTheSheet() {
        agreement.agreed = false
        open()

        dialog().onPrimaryClick!!()

        assertTrue(agreement.agreed)
        assertNull(appUi.dialogFlow.value)
        assertEquals(bookId, state.book?.bookId)
    }

    @Test
    fun open_notNow_opensNothingAndAsksAgainNextTime() {
        agreement.agreed = false
        open()

        dialog().onSecondaryClick!!()

        assertFalse(agreement.agreed)
        assertNull(state.book)
        assertNull(appUi.dialogFlow.value)

        open()
        assertEquals(str(R.string.catch_up_agreement_title), dialog().title)
    }

    @Test
    fun open_afterAgreeing_doesNotAskAgain() {
        open()

        assertNull(appUi.dialogFlow.value)
        assertEquals(bookId, state.book?.bookId)
    }

    @Test
    fun open_withoutAnAiService_needsNoAgreement() {
        generator.available = false
        agreement.agreed = false

        open()

        assertNull(appUi.dialogFlow.value)
        assertFalse(state.summariesAvailable)
        assertEquals(bookId, state.book?.bookId)
    }

    // endregion

    // region The form

    @Test
    fun form_numberMode_keepsOnlyDigits() {
        open()

        viewModel.onInputChanged("ch 1a2")

        assertEquals("12", state.input)
    }

    @Test
    fun form_changingMode_clearsTheField() {
        open()
        viewModel.onInputChanged("12")

        viewModel.onModeChanged(ChapterMode.TITLE)
        assertEquals("", state.input)
        viewModel.onInputChanged("The Mad Tea Party")
        assertEquals("The Mad Tea Party", state.input)

        viewModel.onModeChanged(ChapterMode.NUMBER)
        assertEquals("", state.input)
    }

    @Test
    fun form_summariseWithNothingTyped_showsAnErrorAndAsksNothing() = runTest {
        open()

        viewModel.onSummarise()
        runCurrent()

        assertTrue(state.inputError)
        assertEquals(CatchUpResult.Asking, state.result)
        assertTrue(generator.requests.isEmpty())
    }

    @Test
    fun form_typingClearsTheError() = runTest {
        open()
        viewModel.onSummarise()

        viewModel.onInputChanged("1")

        assertFalse(state.inputError)
    }

    // endregion

    // region Summarising

    @Test
    fun summarise_aReplyThatPassesEveryCheck_isShown() = runTest {
        open()

        summarise("12")

        assertEquals(
            CatchUpResult.Ready(
                readAs = "Chapter 12, The Mad Tea Party",
                chapterEndPage = 190,
                summary = "Alice sits down at a tea party with the Hatter and the March Hare."
            ),
            state.result
        )
    }

    @Test
    fun summarise_sendsOnlyTheBookTheChapterTheScopeAndThePosition() = runTest {
        open()
        viewModel.onScopeChanged(RecapScope.UP_TO_CHAPTER)

        summarise("12")

        assertEquals(
            CatchUpRequest(
                title = "Persuasion",
                authors = listOf("Lewis Carroll"),
                blurb = "A girl falls down a rabbit hole.",
                chapter = ChapterQuery.Number(12),
                scope = RecapScope.UP_TO_CHAPTER
            ),
            generator.requests.single()
        )
    }

    @Test
    fun summarise_byTitle_sendsTheTitle() = runTest {
        open()
        viewModel.onModeChanged(ChapterMode.TITLE)

        summarise("The Mad Tea Party")

        assertEquals(ChapterQuery.Title("The Mad Tea Party"), generator.requests.single().chapter)
    }

    @Test
    fun summarise_noDescription_isStillAsked() = runTest {
        givenDescription(null)
        open()

        summarise()

        assertNull(generator.requests.single().blurb)
    }

    @Test
    fun summarise_aChapterAheadOfTheReader_isHeldBack() = runTest {
        generator.reply = FakeRecapGenerator.cleanReply().copy(chapterEndPercent = 66, latestEventPercent = 66)
        open()

        summarise("20")

        assertEquals(
            CatchUpResult.Blocked(BlockReason.AHEAD_OF_READER, chapterEndPercent = 66, readerPercent = 47),
            state.result
        )
    }

    @Test
    fun summarise_aChapterTheAiPlacesWhereTheReaderIs_isHeldBackAsTooClose() = runTest {
        generator.reply = FakeRecapGenerator.cleanReply().copy(chapterEndPercent = 47, latestEventPercent = 47)
        open()

        summarise("12")

        assertEquals(
            CatchUpResult.Blocked(BlockReason.TOO_CLOSE_TO_READER, chapterEndPercent = 47, readerPercent = 47),
            state.result
        )
    }

    @Test
    fun summarise_lowConfidence_isHeldBack() = runTest {
        generator.reply = FakeRecapGenerator.cleanReply().copy(confidence = RecapConfidence.LOW)
        open()

        summarise()

        assertTrue(state.result is CatchUpResult.Blocked)
        assertEquals(BlockReason.LOW_CONFIDENCE, (state.result as CatchUpResult.Blocked).reason)
    }

    @Test
    fun summarise_aSummaryThatGivesAwayAnOutcome_isHeldBack() = runTest {
        generator.reply = FakeRecapGenerator.cleanReply().copy(summary = "The Hatter dies.")
        open()

        summarise()

        assertEquals(BlockReason.SUMMARY_REJECTED, (state.result as CatchUpResult.Blocked).reason)
    }

    @Test
    fun summarise_theAiFailing_showsFailed() = runTest {
        generator.failure = IllegalStateException("429")
        open()

        summarise()

        assertEquals(CatchUpResult.Failed, state.result)
    }

    @Test
    fun summarise_whileLoading_isNotStartedTwice() = runTest {
        generator.gate = CompletableDeferred()
        open()
        viewModel.onInputChanged("12")

        viewModel.onSummarise()
        runCurrent()
        viewModel.onSummarise()
        runCurrent()

        assertEquals(CatchUpResult.Loading, state.result)
        assertEquals(1, generator.requests.size)
    }

    @Test
    fun summarise_closingTheSheetCancelsTheRequest() = runTest {
        generator.gate = CompletableDeferred()
        open()
        viewModel.onInputChanged("12")
        viewModel.onSummarise()
        runCurrent()

        viewModel.onDismiss()
        generator.gate!!.complete(Unit)
        runCurrent()

        assertNull(state.book)
        assertEquals(CatchUpResult.Asking, state.result)
    }

    // endregion

    // region The device cache and the daily limit

    private val key get() = recapCacheKey(bookId, ChapterQuery.Number(12), RecapScope.THIS_CHAPTER)

    @Test
    fun cache_aNewReply_isKept() = runTest {
        open()

        summarise("12")

        assertEquals(FakeRecapGenerator.cleanReply(), cache.entries[key])
        assertEquals(1, quota.taken)
    }

    @Test
    fun cache_askingAgain_costsNothing() = runTest {
        open()
        summarise("12")
        viewModel.onChangeChapter()

        summarise("12")

        assertEquals(1, generator.requests.size)
        assertEquals(1, quota.taken)
        assertTrue(state.result is CatchUpResult.Ready)
    }

    @Test
    fun cache_aKeptReply_isCheckedAgainstTheReadersPositionNow() = runTest {
        // The reader was further on when this was fetched; now they are at 47% and it is ahead of them.
        cache.put(key, FakeRecapGenerator.cleanReply().copy(chapterEndPercent = 66, latestEventPercent = 66))
        open()

        summarise("12")

        assertTrue(generator.requests.isEmpty())
        assertEquals(BlockReason.AHEAD_OF_READER, (state.result as CatchUpResult.Blocked).reason)
    }

    @Test
    fun cache_aReplyHeldBack_isKeptToo() = runTest {
        generator.reply = FakeRecapGenerator.cleanReply().copy(chapterEndPercent = 66, latestEventPercent = 66)
        open()
        summarise("12")
        viewModel.onChangeChapter()

        summarise("12")

        assertEquals(1, generator.requests.size)
    }

    @Test
    fun cache_aFailure_isNotKept_andCanBeTriedAgain() = runTest {
        generator.failure = IllegalStateException("offline")
        open()
        summarise("12")
        assertEquals(CatchUpResult.Failed, state.result)
        assertTrue(cache.entries.isEmpty())

        generator.failure = null
        viewModel.onSummarise()
        runCurrent()

        assertTrue(state.result is CatchUpResult.Ready)
    }

    @Test
    fun limit_aFailedRequest_doesNotUseTheAllowance() = runTest {
        generator.failure = IllegalStateException("The model is busy")
        open()

        summarise("12")

        assertEquals(CatchUpResult.Failed, state.result)
        assertEquals(0, quota.taken)
    }

    @Test
    fun limit_manyFailuresInARow_neverRunTheAllowanceOut() = runTest {
        quota.allowed = 2
        generator.failure = IllegalStateException("The model is busy")
        open()

        repeat(5) {
            viewModel.onInputChanged("12")
            viewModel.onSummarise()
            runCurrent()
            assertEquals(CatchUpResult.Failed, state.result)
            viewModel.onChangeChapter()
        }

        assertEquals(5, generator.requests.size)
        assertEquals(2, quota.allowed)
        assertEquals(0, quota.taken)
    }

    @Test
    fun limit_afterAFailure_theLastRequestOfTheDayStillWorks() = runTest {
        quota.allowed = 1
        generator.failure = IllegalStateException("offline")
        open()
        summarise("12")
        assertEquals(CatchUpResult.Failed, state.result)

        generator.failure = null
        viewModel.onSummarise()
        runCurrent()

        assertTrue(state.result is CatchUpResult.Ready)
        assertEquals(1, quota.taken)
    }

    @Test
    fun limit_aReplyTheChecksHoldBack_stillCounts() = runTest {
        generator.reply = FakeRecapGenerator.cleanReply().copy(chapterEndPercent = 66, latestEventPercent = 66)
        open()

        summarise("20")

        assertTrue(state.result is CatchUpResult.Blocked)
        assertEquals(1, quota.taken)
    }

    @Test
    fun cache_aDifferentChapterOrScope_isAnotherRequest() = runTest {
        open()
        summarise("12")
        viewModel.onChangeChapter()
        summarise("13")
        viewModel.onChangeChapter()
        viewModel.onScopeChanged(RecapScope.UP_TO_CHAPTER)
        viewModel.onSummarise()
        runCurrent()

        assertEquals(3, generator.requests.size)
    }

    @Test
    fun limit_whenTodaysAllowanceIsUsed_nothingIsAsked() = runTest {
        quota.allowed = 0
        open()

        summarise("12")

        assertEquals(CatchUpResult.LimitReached, state.result)
        assertTrue(generator.requests.isEmpty())
    }

    @Test
    fun limit_aKeptReplyStillWorksAfterTheAllowanceIsUsed() = runTest {
        cache.put(key, FakeRecapGenerator.cleanReply())
        quota.allowed = 0
        open()

        summarise("12")

        assertTrue(state.result is CatchUpResult.Ready)
        assertEquals(0, quota.taken)
    }

    @Test
    fun limit_theDescriptionIsStillOfferedWhenTheLimitIsReached() = runTest {
        quota.allowed = 0
        open()
        summarise("12")

        viewModel.onShowPremise()
        runCurrent()

        assertEquals(CatchUpResult.Premise("A girl falls down a rabbit hole."), state.result)
    }

    @Test
    fun limit_withoutAnAiService_usesNoAllowance() = runTest {
        generator.available = false
        open()

        summarise("12")

        assertEquals(0, quota.taken)
    }

    @Test
    fun debugReset_givesBackTheAllowanceAndForgetsKeptReplies() = runTest {
        quota.allowed = 0
        cache.put(key, FakeRecapGenerator.cleanReply())
        open()
        summarise("13")
        assertEquals(CatchUpResult.LimitReached, state.result)

        viewModel.onResetUsage()

        assertEquals(CatchUpResult.Asking, state.result)
        assertTrue(cache.entries.isEmpty())
        // A chapter that was cached is fetched fresh now, and the allowance works again.
        summarise("12")
        assertEquals(1, generator.requests.size)
        assertTrue(state.result is CatchUpResult.Ready)
        assertEquals(1, quota.taken)
    }

    @Test
    fun debugReset_whileAsking_keepsTheForm() = runTest {
        open()
        viewModel.onInputChanged("12")

        viewModel.onResetUsage()

        assertEquals(CatchUpResult.Asking, state.result)
        assertEquals("12", state.input)
    }

    // endregion

    // region Without an AI service, and the fallbacks

    @Test
    fun withoutAnAiService_summariseShowsThePublishersDescription() = runTest {
        generator.available = false
        open()

        summarise()

        assertEquals(CatchUpResult.Premise("A girl falls down a rabbit hole."), state.result)
        assertTrue(generator.requests.isEmpty())
    }

    @Test
    fun withoutAnAiServiceOrADescription_thePremiseIsEmpty() = runTest {
        generator.available = false
        givenDescription(null)
        open()

        summarise()

        assertEquals(CatchUpResult.Premise(null), state.result)
    }

    @Test
    fun showPremise_afterAHeldBackReply_showsTheDescription() = runTest {
        generator.reply = FakeRecapGenerator.cleanReply().copy(chapterEndPercent = 66, latestEventPercent = 66)
        open()
        summarise("20")

        viewModel.onShowPremise()
        runCurrent()

        assertEquals(CatchUpResult.Premise("A girl falls down a rabbit hole."), state.result)
    }

    @Test
    fun descriptionThatCannotBeFetched_isTreatedAsNone() = runTest {
        every { bookRepository.getBookInfo(bookId) } returns flowOf(RemoteResult.Error(null))
        generator.available = false
        open()

        summarise()

        assertEquals(CatchUpResult.Premise(null), state.result)
    }

    @Test
    fun aManualBook_neverAsksGoogleBooks() = runTest {
        viewModel.onOpen(book.copy(googleBookId = "manual:3f2c9a1e-0000-4000-8000-000000000001"), place = 235)
        runCurrent()

        assertNull(state.book)
        verify(exactly = 0) { bookRepository.getBookInfo(any()) }
    }

    // endregion

    // region Going back

    @Test
    fun changeChapter_returnsToTheFormKeepingWhatWasTyped() = runTest {
        open()
        summarise("12")

        viewModel.onChangeChapter()

        assertEquals(CatchUpResult.Asking, state.result)
        assertEquals("12", state.input)
    }

    @Test
    fun dismiss_closesTheSheetAndForgetsTheForm() = runTest {
        open()
        summarise("12")

        viewModel.onDismiss()

        assertEquals(CatchUpUiState(), state)
    }

    @Test
    fun open_again_startsWithAFreshForm() = runTest {
        open()
        summarise("12")
        viewModel.onDismiss()

        open()

        assertEquals("", state.input)
        assertEquals(CatchUpResult.Asking, state.result)
    }

    // endregion
}
