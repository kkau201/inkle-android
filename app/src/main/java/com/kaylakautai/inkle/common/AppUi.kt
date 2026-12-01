package com.kaylakautai.inkle.common

import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.nav.Navigator
import com.kaylakautai.inkle.ui.components.DialogState
import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * What every screen shares: the full-screen loader, the dialog, toasts, and navigation requests.
 * `MainContent` shows them and every ViewModel changes them through [BaseViewModel], which gets
 * this injected.
 *
 * It lives as long as the activity does, including through rotation, but not past it. Left over
 * state (a loader that was showing, a pending dialog or navigation) is gone on the next launch.
 */
@ActivityRetainedScoped
class AppUi @Inject constructor(
    private val navigator: Navigator
) {
    /** Navigation requests, for the nav host to carry out. */
    val navigationEvents: Flow<NavigationEvent>
        get() = navigator.events

    val loadingFlow: StateFlow<LoadingState>
        field: MutableStateFlow<LoadingState> = MutableStateFlow(LoadingState.Idle)

    val dialogFlow: StateFlow<DialogState?>
        field: MutableStateFlow<DialogState?> = MutableStateFlow(null)

    val toastFlow: StateFlow<String?>
        field: MutableStateFlow<String?> = MutableStateFlow(null)

    fun navigate(navigationEvent: NavigationEvent) = navigator.navigate(navigationEvent)

    fun updateLoadingState(state: LoadingState) = loadingFlow.update { state }

    fun showDialog(state: DialogState) = dialogFlow.update { state }
    fun dismissDialog() = dialogFlow.update { null }

    fun showToast(text: String) = toastFlow.update { text }
    fun resetToast() {
        toastFlow.value = null
    }
}
