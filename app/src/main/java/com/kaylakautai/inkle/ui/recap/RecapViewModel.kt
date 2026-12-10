package com.kaylakautai.inkle.ui.recap

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.nav.Recap
import com.kaylakautai.inkle.repo.FireRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth

/**
 * The reading receipt: what the reader finished and read in a month or a year, worked out from
 * the shelf and sessions the repository already keeps live. Nothing here is stored.
 */
@HiltViewModel(assistedFactory = RecapViewModel.Factory::class)
class RecapViewModel @AssistedInject constructor(
    private val fireRepository: FireRepository,
    private val authRepository: AuthRepository,
    private val clock: Clock,
    /** The period this screen opened on: the route it was opened with. */
    @Assisted args: Recap,
    services: ViewModelServices
) : BaseViewModel(services) {

    private val period = MutableStateFlow(
        RecapPeriod(year = args.year, month = args.month?.takeIf { it in 1..12 })
    )
    private val loaded = MutableStateFlow(false)

    /** Kept only while this screen is open, so it's back on the next time it's opened. */
    private val animate = MutableStateFlow(true)

    val uiState: StateFlow<RecapUiState>
        field: MutableStateFlow<RecapUiState> = MutableStateFlow(
            stateFor(period.value, emptyList(), emptyList(), loaded = false, animate = true)
        )

    init {
        viewModelScope.launch {
            combine(
                fireRepository.savedBooks,
                fireRepository.sessions,
                period,
                loaded,
                animate
            ) { books, sessions, period, loaded, animate ->
                stateFor(period, books, sessions, loaded, animate)
            }.collect { state -> uiState.update { state } }
        }
        viewModelScope.launch { load() }
    }

    /** Switches between the month and the whole year the receipt is for. */
    fun onPeriodKindChange(wholeYear: Boolean) {
        val current = period.value
        if (wholeYear == current.isYear) return
        period.value = if (wholeYear) {
            RecapPeriod(current.year)
        } else {
            val now = YearMonth.now(clock)
            RecapPeriod(current.year, if (current.year == now.year) now.monthValue else 12)
        }
    }

    /** The receipt picture couldn't be made or handed to the share sheet. */
    fun onShareFailed() {
        showToast(getString(R.string.recap_share_error))
    }

    fun onSaved() {
        showToast(getString(R.string.recap_saved))
    }

    fun onSaveFailed() {
        showToast(getString(R.string.recap_save_error))
    }

    fun onToggleAnimation() {
        animate.update { !it }
    }

    fun onPrevious() {
        if (uiState.value.canGoPrevious) period.update { it.previous() }
    }

    fun onNext() {
        if (uiState.value.canGoNext) period.update { it.next() }
    }

    /** Reads the shelf and sessions, in case the screen was reopened before the listeners ran. */
    private suspend fun load() {
        updateLoadingState(LoadingState.Loading())
        try {
            fireRepository.fetchSavedBooksByUser().getOrThrow()
            authRepository.currentUserId?.let { fireRepository.fetchSessions(it) }
            loaded.value = true
            updateLoadingState(LoadingState.Success)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Loading the recap failed: $e")
            updateLoadingState(LoadingState.Failed(e.message))
            showErrorDialog(e)
        }
    }

    private fun stateFor(
        period: RecapPeriod,
        books: List<MBook>,
        sessions: List<MSession>,
        loaded: Boolean,
        animate: Boolean
    ): RecapUiState {
        val zone = clock.zone
        val now = YearMonth.now(clock)
        val earliest = earliestActivity(books, sessions, zone) ?: now
        val month = period.month
        val canGoPrevious: Boolean
        val canGoNext: Boolean
        if (month == null) {
            canGoPrevious = period.year > earliest.year
            canGoNext = period.year < now.year
        } else {
            val shown = YearMonth.of(period.year, month)
            canGoPrevious = shown > earliest
            canGoNext = shown < now
        }
        return RecapUiState(
            period = period,
            stats = buildRecap(period, books, sessions, zone),
            today = LocalDate.now(clock),
            loaded = loaded,
            canGoPrevious = canGoPrevious,
            canGoNext = canGoNext,
            animate = animate
        )
    }

    @AssistedFactory
    interface Factory {
        fun create(args: Recap): RecapViewModel
    }

    private companion object {
        const val TAG = "RecapViewModel"
    }
}
