package com.kaylakautai.inkle.common

import com.kaylakautai.inkle.nav.Details
import com.kaylakautai.inkle.nav.NavigateBack
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.Navigator
import com.kaylakautai.inkle.ui.components.DialogState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The state and requests every screen shares. */
class AppUiTest {

    private val ui = AppUi(Navigator())

    @Test
    fun startsWithNothingShowing() {
        assertEquals(LoadingState.Idle, ui.loadingFlow.value)
        assertNull(ui.dialogFlow.value)
        assertNull(ui.toastFlow.value)
    }

    @Test
    fun loadingState_isWhatWasLastSet() {
        ui.updateLoadingState(LoadingState.Loading())
        assertEquals(LoadingState.Loading(), ui.loadingFlow.value)

        ui.updateLoadingState(LoadingState.Success)
        assertEquals(LoadingState.Success, ui.loadingFlow.value)
    }

    @Test
    fun dialog_isShownThenDismissed() {
        val dialog = DialogState(title = "Title", message = "Message")

        ui.showDialog(dialog)
        assertEquals(dialog, ui.dialogFlow.value)

        ui.dismissDialog()
        assertNull(ui.dialogFlow.value)
    }

    @Test
    fun toast_isShownThenReset() {
        ui.showToast("Saved")
        assertEquals("Saved", ui.toastFlow.value)

        ui.resetToast()
        assertNull(ui.toastFlow.value)
    }

    @Test
    fun navigate_queuesTheRequestsForTheNavHost_inOrder() = runTest {
        ui.navigate(NavigateTo(Details("gb-emma")))
        ui.navigate(NavigateBack)

        assertEquals(NavigateTo(Details("gb-emma")), ui.navigationEvents.first())
        assertEquals(NavigateBack, ui.navigationEvents.first())
    }
}
