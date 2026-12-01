package com.kaylakautai.inkle

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.ViewModel
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.nav.Navigator
import com.kaylakautai.inkle.ui.components.DialogState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val navigator: Navigator
) : ViewModel(), DefaultLifecycleObserver {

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
