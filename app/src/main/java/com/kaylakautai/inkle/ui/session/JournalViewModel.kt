package com.kaylakautai.inkle.ui.session

import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.nav.Dashboard
import com.kaylakautai.inkle.nav.Journal
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.ui.components.DialogState
import com.kaylakautai.inkle.ui.dashboard.DashboardTab
import com.kaylakautai.inkle.ui.dashboard.PendingDashboardTab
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

@HiltViewModel(assistedFactory = JournalViewModel.Factory::class)
class JournalViewModel @AssistedInject constructor(
    private val fireRepository: FireRepository,
    private val authRepository: AuthRepository,
    private val pendingTab: PendingDashboardTab,
    private val pendingSessionLog: PendingSessionLog,
    @Assisted private val args: Journal,
    services: ViewModelServices
) : BaseViewModel(services), DefaultLifecycleObserver {

    val uiState: StateFlow<JournalUiState>
        field = MutableStateFlow(JournalUiState())

    private var fetched = false

    init {
        watchShelf()
    }

    fun onLoad() {
        if (fetched) return
        fetched = true
        val userId = authRepository.currentUserId ?: return
        viewModelScope.launch {
            if (fireRepository.savedBooks.value.isEmpty()) {
                try {
                    fireRepository.fetchSavedBooksByUser(userId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Couldn't refresh books for journal", e)
                }
            }
            if (fireRepository.sessions.value.isEmpty()) {
                try {
                    fireRepository.fetchSessions(userId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Couldn't refresh sessions for journal", e)
                }
            }
        }
    }

    private fun watchShelf() {
        viewModelScope.launch {
            combine(fireRepository.savedBooks, fireRepository.sessions) { books, sessions ->
                val book = books.find { it.shelfId() == args.bookId }
                val bookSessions = sessions.filter { it.googleBookId == args.bookId }
                book to bookSessions
            }.collect { (book, bookSessions) ->
                val isReading = book?.bookStatus == BookStatus.READING
                uiState.update {
                    JournalUiState(
                        book = book,
                        sessions = bookSessions,
                        isReading = isReading
                    )
                }
            }
        }
    }

    fun onLogSessionClick() {
        val shelfId = uiState.value.book?.shelfId() ?: return
        if (!uiState.value.isReading) return
        pendingSessionLog.request(shelfId)
        pendingTab.request(DashboardTab.Session)
        navigate(NavigateTo(Dashboard, clearBackStack = true))
    }

    fun onRemoveSession(session: MSession) {
        if (session.id == null) return
        showDialog(
            DialogState(
                title = getString(R.string.session_remove_title),
                message = getString(R.string.session_remove_message),
                primaryButtonText = getString(R.string.session_remove),
                secondaryButtonText = getString(R.string.update_cancel),
                onPrimaryClick = {
                    dismissDialog()
                    deleteSession(session)
                },
                onSecondaryClick = { dismissDialog() },
                onDismissRequest = { dismissDialog() }
            )
        )
    }

    private fun deleteSession(session: MSession) {
        val sessionId = session.id ?: return
        val book = uiState.value.book
        // Removed together, so the book's page and its journal stay in step.
        val page = book?.pageAfterRemoving(session)
        viewModelScope.launch {
            try {
                val result = fireRepository.deleteSession(sessionId, page)
                showWriteToast(
                    result,
                    savedRes = R.string.session_removed,
                    offlineRes = R.string.removed_offline_toast
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "deleteSession: Error removing session", e)
                showToast(getString(R.string.session_error))
            }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(args: Journal): JournalViewModel
    }

    private companion object {
        const val TAG = "JournalViewModel"
    }
}
