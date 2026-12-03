package com.kaylakautai.inkle.ui.home

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.ErrorType
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.nav.Details
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.repo.getProfileOrThrow
import com.kaylakautai.inkle.ui.session.hasReadToday
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val fireRepository: FireRepository,
    private val authRepository: AuthRepository,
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
                        userAvatar = user.avatar,
                        readingList = books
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
                uiState.update { it?.copy(readingList = books) }
            }
        }
        viewModelScope.launch {
            fireRepository.user.filterNotNull().collect { user ->
                uiState.update { it?.copy(displayName = user.displayName, userAvatar = user.avatar) }
            }
        }
        viewModelScope.launch {
            fireRepository.sessions.collect { sessions ->
                uiState.update { it?.copy(hasReadToday = sessions.hasReadToday()) }
            }
        }
    }

    fun onBookClick(bookId: String) = navigate(NavigateTo(Details(bookId)))

}