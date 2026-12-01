package com.kaylakautai.inkle.common

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.nav.NavigateBack
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.repo.WriteResult
import com.kaylakautai.inkle.ui.components.DialogState

/**
 * The base of every screen ViewModel. It forwards loading, dialogs, toasts and navigation to the
 * shared [AppUi], which is injected, so there's nothing to set up before using them.
 */
abstract class BaseViewModel(
    private val services: ViewModelServices
) : ViewModel() {
    private val ui: AppUi get() = services.ui

    fun navigate(navigationEvent: NavigationEvent) {
        ui.navigate(navigationEvent)
    }

    fun navigateBack() {
        ui.navigate(NavigateBack)
    }

    fun getLoadingState() = ui.loadingFlow

    fun updateLoadingState(state: LoadingState) {
        if (state == ui.loadingFlow.value) return
        if (state is LoadingState.Loading && ui.loadingFlow.value is LoadingState.Loading) return

        ui.updateLoadingState(state)
    }

    fun showDialog(state: DialogState) {
        ui.showDialog(state)
    }

    fun dismissDialog() {
        ui.dismissDialog()
    }

    fun showErrorDialog(e: Throwable?) {
        val error = if (e is ErrorType) e else ErrorType.UnknownNetworkException(e)

        showDialog(
            DialogState(
                title = getString(error.title),
                message = getString(error.body),
                primaryButtonText = getString(error.primaryBtn),
                onPrimaryClick = {
                    dismissDialog()
                    navigateBack()
                }
            )
        )
    }

    fun showToast(text: String) {
        ui.showToast(text)
    }

    /** Confirms a write: [savedRes] if the server has it, or that it'll sync once back online. */
    fun showWriteToast(
        result: WriteResult,
        @StringRes savedRes: Int,
        @StringRes offlineRes: Int = R.string.saved_offline_toast
    ): Unit = showToast(getString(if (result == WriteResult.SAVED) savedRes else offlineRes))

    fun getString(@StringRes resId: Int): String {
        return services.context.getString(resId)
    }

    fun getString(@StringRes resId: Int, vararg args: String): String {
        return services.context.getString(resId, *args)
    }
}
