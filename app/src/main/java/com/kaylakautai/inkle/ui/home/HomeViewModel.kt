package com.kaylakautai.inkle.ui.home

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.ErrorType
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.nav.Details
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.Recap
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.repo.getProfileOrThrow
import com.kaylakautai.inkle.ui.recap.RecapPeriod
import com.kaylakautai.inkle.ui.recap.RecapPromptDismissals
import com.kaylakautai.inkle.ui.recap.buildRecap
import com.kaylakautai.inkle.ui.recap.recapPromptYear
import com.kaylakautai.inkle.ui.session.hasReadToday
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val fireRepository: FireRepository,
    private val authRepository: AuthRepository,
    private val clock: Clock,
    private val recapPromptDismissals: RecapPromptDismissals,
    services: ViewModelServices
) : BaseViewModel(services), DefaultLifecycleObserver {

    val uiState: StateFlow<HomeUiState?>
        field: MutableStateFlow<HomeUiState?> = MutableStateFlow(null)

    init {
        watchForChanges()
    }

    fun onLoad() {
        viewModelScope.launch {
            try {
                updateLoadingState(LoadingState.Loading())
                val currentUserId = authRepository.currentUserId ?: throw ErrorType.UnknownUserException
                val user = fireRepository.user.value ?: fireRepository.fetchUser(currentUserId).getProfileOrThrow()
                val books = fireRepository.fetchSavedBooksByUser().getOrThrow()

                uiState.update {
                    HomeUiState(
                        displayName = user.displayName,
                        readingList = books,
                        recapPromptYear = recapPromptYearFor(books, fireRepository.sessions.value)
                    )
                }
                updateLoadingState(LoadingState.Success)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateLoadingState(LoadingState.Failed(e.message))
                showErrorDialog(e)
            }
        }
    }

    /** Once the shelf has loaded, keeps it current as the books or profile change. */
    private fun watchForChanges() {
        viewModelScope.launch {
            fireRepository.savedBooks.collect { books ->
                uiState.update {
                    it?.copy(
                        readingList = books,
                        recapPromptYear = recapPromptYearFor(books, fireRepository.sessions.value)
                    )
                }
            }
        }
        viewModelScope.launch {
            fireRepository.user.filterNotNull().collect { user ->
                uiState.update { it?.copy(displayName = user.displayName) }
            }
        }
        viewModelScope.launch {
            fireRepository.sessions.collect { sessions ->
                uiState.update {
                    it?.copy(
                        hasReadToday = sessions.hasReadToday(),
                        recapPromptYear = recapPromptYearFor(fireRepository.savedBooks.value, sessions)
                    )
                }
            }
        }
    }

    fun onBookClick(bookId: String) = navigate(NavigateTo(Details(bookId)))

    /** Opens the year's receipt. Having looked at it, the prompt has done its job. */
    fun onRecapPromptClick() {
        val year = uiState.value?.recapPromptYear ?: return
        closeRecapPrompt(year)
        navigate(NavigateTo(Recap(year = year)))
    }

    /** The reader closed the prompt: it doesn't come back this year. */
    fun onRecapPromptDismiss() {
        val year = uiState.value?.recapPromptYear ?: return
        closeRecapPrompt(year)
    }

    private fun closeRecapPrompt(year: Int) {
        recapPromptDismissals.dismiss(year)
        uiState.update { it?.copy(recapPromptYear = null) }
    }

    /**
     * The year to offer a receipt for today: inside the window, not closed before, and with
     * something to print (a year of nothing isn't worth a prompt).
     */
    private fun recapPromptYearFor(books: List<MBook>, sessions: List<MSession>): Int? {
        val year = recapPromptYear(LocalDate.now(clock)) ?: return null
        if (recapPromptDismissals.isDismissed(year)) return null
        return year.takeUnless { buildRecap(RecapPeriod(year), books, sessions, clock.zone).isEmpty }
    }

}