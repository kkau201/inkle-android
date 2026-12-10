package com.kaylakautai.inkle.ui.recap

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.nav.Recap
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.FakeFirestore
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.str
import java.time.Month
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RecapViewModelTest : BaseViewModelTest() {

    private val authRepository = FakeAuthRepository().apply { current = TestData.authUser }
    private val firestore = FakeFirestore(currentUserId = { authRepository.currentUserId })
    private val clock = FakeClock().apply { set(2026, Month.DECEMBER, 11) }

    private val state get() = viewModel.uiState.value
    private lateinit var viewModel: RecapViewModel

    private val decemberBook = MBook(
        id = "dec",
        googleBookId = "gb-dec",
        title = "December book",
        userId = TestData.UID,
        startedReading = FakeClock.timestampAt(2026, Month.DECEMBER, 1),
        finishedReading = FakeClock.timestampAt(2026, Month.DECEMBER, 5)
    )
    private val marchBook = decemberBook.copy(
        id = "mar",
        googleBookId = "gb-mar",
        title = "March book",
        startedReading = FakeClock.timestampAt(2026, Month.MARCH, 1),
        finishedReading = FakeClock.timestampAt(2026, Month.MARCH, 5)
    )

    @Before
    fun setUp() {
        firestore.books = listOf(decemberBook, marchBook)
    }

    private fun createViewModel(route: Recap = Recap(2026, 12)) {
        viewModel = RecapViewModel(firestore.repository, authRepository, clock, route, services())
    }

    @Test
    fun loads_theRequestedMonth() = runTest {
        createViewModel()

        assertTrue(state.loaded)
        assertEquals(RecapPeriod(2026, 12), state.period)
        assertEquals(listOf("December book"), state.stats.items.map { it.title })
        assertEquals(LoadingState.Success, appUi.loadingFlow.value)
        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun noYearInRoute_showsTheWholeYear() = runTest {
        createViewModel(Recap(2026))

        assertTrue(state.period.isYear)
        assertEquals(2, state.stats.booksFinished)
    }

    @Test
    fun invalidMonth_fallsBackToTheWholeYear() = runTest {
        createViewModel(Recap(2026, 13))

        assertTrue(state.period.isYear)
    }

    @Test
    fun arrows_stopAtThePresentAndAtTheFirstActivity() = runTest {
        createViewModel()

        assertFalse(state.canGoNext)
        assertTrue(state.canGoPrevious)

        repeat(20) { viewModel.onPrevious() }

        // The first activity is March, so that's as far back as it goes.
        assertEquals(RecapPeriod(2026, 3), state.period)
        assertFalse(state.canGoPrevious)
        assertEquals(listOf("March book"), state.stats.items.map { it.title })

        viewModel.onNext()
        assertEquals(RecapPeriod(2026, 4), state.period)
    }

    @Test
    fun switchingToYearAndBack_keepsTheYear() = runTest {
        createViewModel()

        viewModel.onPeriodKindChange(wholeYear = true)
        assertEquals(RecapPeriod(2026), state.period)

        viewModel.onPeriodKindChange(wholeYear = false)
        // This year, so back to the current month.
        assertEquals(RecapPeriod(2026, 12), state.period)
    }

    @Test
    fun switchingToMonthOfAnEarlierYear_picksDecember() = runTest {
        createViewModel(Recap(2025))

        viewModel.onPeriodKindChange(wholeYear = false)

        assertEquals(RecapPeriod(2025, 12), state.period)
    }

    @Test
    fun animation_startsOn_andTheToggleFlipsItWithoutChangingThePeriod() = runTest {
        createViewModel()
        assertTrue(state.animate)

        viewModel.onToggleAnimation()
        assertFalse(state.animate)
        assertEquals(RecapPeriod(2026, 12), state.period)

        viewModel.onToggleAnimation()
        assertTrue(state.animate)
    }

    @Test
    fun animation_isOnAgainForANewScreen() = runTest {
        createViewModel()
        viewModel.onToggleAnimation()

        createViewModel()

        assertTrue(state.animate)
    }

    @Test
    fun shareFailed_tellsTheReader() = runTest {
        createViewModel()

        viewModel.onShareFailed()

        assertEquals(str(R.string.recap_share_error), appUi.toastFlow.value)
    }

    @Test
    fun saved_tellsTheReader() = runTest {
        createViewModel()

        viewModel.onSaved()

        assertEquals(str(R.string.recap_saved), appUi.toastFlow.value)
    }

    @Test
    fun saveFailed_tellsTheReader() = runTest {
        createViewModel()

        viewModel.onSaveFailed()

        assertEquals(str(R.string.recap_save_error), appUi.toastFlow.value)
    }

    @Test
    fun year_canGoNextOnlyBeforeThisYear() = runTest {
        createViewModel(Recap(2026))

        assertFalse(state.canGoNext)
        assertFalse(state.canGoPrevious)
    }
}
