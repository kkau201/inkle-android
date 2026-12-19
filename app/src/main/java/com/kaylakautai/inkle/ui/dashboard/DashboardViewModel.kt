package com.kaylakautai.inkle.ui.dashboard

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.ErrorType
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.repo.getProfileOrThrow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val fireRepository: FireRepository,
    private val authRepository: AuthRepository,
    private val pendingTab: PendingDashboardTab,
    services: ViewModelServices
) : BaseViewModel(services), DefaultLifecycleObserver {

    val uiState: StateFlow<DashboardUiState>
        field: MutableStateFlow<DashboardUiState> = MutableStateFlow(DashboardUiState())

    init {
        // A request from outside the app, such as the home screen widget, to open a tab. Taken
        // once: the reader is free to move to another tab afterwards.
        viewModelScope.launch {
            pendingTab.requested.filterNotNull().collect { tab ->
                uiState.update { it.copy(currentTab = tab) }
                pendingTab.clear()
            }
        }
    }

    fun onLoad() {
        // Every tab then updates by itself when the user's data changes, even on another device.
        authRepository.currentUserId?.let { userId ->
            fireRepository.startListening(userId)
            // Fire and forget: runs once per user and never blocks the dashboard from loading.
            viewModelScope.launch { fireRepository.migrateUserData(userId) }
        }
        viewModelScope.launch {
            try {
                val currentUserId =
                    authRepository.currentUserId ?: throw ErrorType.UnknownUserException
                fireRepository.fetchUser(currentUserId).getProfileOrThrow()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateLoadingState(LoadingState.Failed(e.message))
                showErrorDialog(e)
            }
        }
    }


    fun onTabClick(tab: DashboardTab) {
        uiState.update { it.copy(currentTab = tab) }
    }
}