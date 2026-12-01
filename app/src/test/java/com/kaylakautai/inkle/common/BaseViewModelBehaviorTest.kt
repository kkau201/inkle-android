package com.kaylakautai.inkle.common

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.nav.NavigateBack
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.repo.WriteResult
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.str
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * What every screen ViewModel gets from [BaseViewModel]. It's all injected, so each of these works
 * straight after construction, with nothing to set up first.
 */
class BaseViewModelBehaviorTest : BaseViewModelTest() {

    private class TestViewModel(services: ViewModelServices) : BaseViewModel(services)

    private val viewModel = TestViewModel(services())

    @Test
    fun toast_worksStraightAfterConstruction() {
        viewModel.showToast("Hello")

        assertEquals("Hello", appUi.toastFlow.value)
    }

    @Test
    fun showWriteToast_saysSavedWhenTheServerHasIt() {
        viewModel.showWriteToast(WriteResult.SAVED, savedRes = R.string.session_saved)

        assertEquals(str(R.string.session_saved), appUi.toastFlow.value)
    }

    @Test
    fun showWriteToast_saysItWillSyncWhenSavedOffline() {
        viewModel.showWriteToast(WriteResult.SAVED_OFFLINE, savedRes = R.string.session_saved)

        assertEquals(str(R.string.saved_offline_toast), appUi.toastFlow.value)
    }

    @Test
    fun updateLoadingState_ignoresASecondLoading_andAcceptsTheNextState() {
        val first = LoadingState.Loading(LoadingState.LoadingType.FULL_SCREEN)
        viewModel.updateLoadingState(first)

        viewModel.updateLoadingState(LoadingState.Loading())
        assertEquals(first, appUi.loadingFlow.value)

        viewModel.updateLoadingState(LoadingState.Idle)
        assertEquals(LoadingState.Idle, appUi.loadingFlow.value)
    }

    @Test
    fun getLoadingState_isTheSharedState() {
        viewModel.updateLoadingState(LoadingState.Success)

        assertEquals(LoadingState.Success, viewModel.getLoadingState().value)
    }

    @Test
    fun errorDialog_primaryButton_closesItAndGoesBack() = runTest {
        collectNavigation()

        viewModel.showErrorDialog(IllegalStateException("boom"))
        dialog().onPrimaryClick!!()

        assertNull(appUi.dialogFlow.value)
        assertEquals(listOf<NavigationEvent?>(NavigateBack), navigationEvents)
    }

    @Test
    fun twoViewModels_shareTheSameUi() {
        val other = TestViewModel(services())

        viewModel.showToast("From one")
        other.showToast("From the other")

        assertEquals("From the other", appUi.toastFlow.value)
    }
}
