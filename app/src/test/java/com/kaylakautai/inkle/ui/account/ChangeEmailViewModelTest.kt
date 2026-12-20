package com.kaylakautai.inkle.ui.account

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthException
import com.kaylakautai.inkle.auth.AuthFailure
import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.nav.NavigateBack
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.str
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Changing the email of an email and password account: a link goes to the new address first. */
class ChangeEmailViewModelTest : BaseViewModelTest() {

    private val authRepository = FakeAuthRepository().apply { current = TestData.authUser }
    private lateinit var viewModel: ChangeEmailViewModel

    private val state get() = viewModel.uiState.value

    @Before
    fun setUp() {
        viewModel = ChangeEmailViewModel(authRepository, services())
    }

    private fun fill(email: String = "new@example.com", password: String = "secret1") {
        viewModel.onNewEmailChanged(email)
        viewModel.onPasswordChanged(password)
    }

    private fun assertNothingSent() {
        assertTrue(authRepository.emailChangeRequests.isEmpty())
    }

    // region The rules

    @Test
    fun error_aWellFormedNewAddress_hasNone() {
        assertNull(emailChangeError("new@example.com", "jane@example.com"))
    }

    @Test
    fun error_notAnAddress_isInvalid() {
        assertEquals(EmailError.INVALID, emailChangeError("not-an-email", "jane@example.com"))
        assertEquals(EmailError.INVALID, emailChangeError("", "jane@example.com"))
    }

    @Test
    fun error_theAddressTheyAlreadyHave_isRejected_whateverTheCaseOrSpaces() {
        assertEquals(EmailError.SAME_AS_CURRENT, emailChangeError("jane@example.com", "jane@example.com"))
        assertEquals(EmailError.SAME_AS_CURRENT, emailChangeError(" Jane@Example.com ", "jane@example.com"))
    }

    // endregion

    // region Sending the link

    @Test
    fun startsWithTheCurrentEmail() {
        assertEquals(TestData.EMAIL, state.currentEmail)
    }

    @Test
    fun send_confirmsThePasswordThenAsksForTheLink_andLeavesWithAnExplanation() = runTest {
        collectNavigation()
        fill(email = "  new@example.com  ")

        viewModel.onSendClick()

        assertEquals(listOf("secret1"), authRepository.passwordReauths)
        // Spaces from the keyboard are dropped.
        assertEquals(listOf("new@example.com"), authRepository.emailChangeRequests)
        assertEquals(listOf<NavigationEvent?>(NavigateBack), navigationEvents)
        assertEquals(str(R.string.change_email_sent_title), dialog().title)
        assertFalse(state.saving)

        dialog().onPrimaryClick!!()
        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun send_withProblems_showsThemAndSendsNothing() = runTest {
        collectNavigation()
        fill(email = "nope", password = "")

        viewModel.onSendClick()

        assertEquals(EmailError.INVALID, state.emailError)
        assertEquals(PasswordError.MISSING, state.passwordError)
        assertTrue(authRepository.passwordReauths.isEmpty())
        assertNothingSent()
        assertTrue(navigationEvents.isEmpty())
    }

    @Test
    fun send_theSameEmail_isRejectedWithoutAskingFirebase() = runTest {
        fill(email = TestData.EMAIL)

        viewModel.onSendClick()

        assertEquals(EmailError.SAME_AS_CURRENT, state.emailError)
        assertTrue(authRepository.passwordReauths.isEmpty())
    }

    @Test
    fun send_wrongPassword_saysSo_andSendsNothing() = runTest {
        collectNavigation()
        authRepository.reauthError = AuthException(AuthFailure.INVALID_CREDENTIALS)
        fill()

        viewModel.onSendClick()

        assertEquals(PasswordError.WRONG, state.passwordError)
        assertNothingSent()
        assertTrue(navigationEvents.isEmpty())
        assertNull(appUi.dialogFlow.value)
    }

    @Test
    fun send_addressUsedByAnotherAccount_showsItOnTheField() = runTest {
        authRepository.emailChangeError = AuthException(AuthFailure.EMAIL_IN_USE)
        fill()

        viewModel.onSendClick()

        assertEquals(EmailError.IN_USE, state.emailError)
        assertNull(state.passwordError)
    }

    @Test
    fun send_firebaseRejectsTheAddress_showsItAsInvalid() = runTest {
        authRepository.emailChangeError = AuthException(AuthFailure.INVALID_EMAIL)
        fill()

        viewModel.onSendClick()

        assertEquals(EmailError.INVALID, state.emailError)
    }

    @Test
    fun send_offline_showsTheNetworkError_andStays() = runTest {
        collectNavigation()
        authRepository.reauthError = AuthException(AuthFailure.NETWORK)
        fill()

        viewModel.onSendClick()

        assertEquals(str(R.string.auth_error_network), appUi.toastFlow.value)
        assertNull(state.emailError)
        assertNothingSent()
        assertTrue(navigationEvents.isEmpty())
    }

    @Test
    fun send_somethingUnexpected_showsAGeneralError_andStays() = runTest {
        collectNavigation()
        authRepository.emailChangeError = IllegalStateException("boom")
        fill()

        viewModel.onSendClick()

        assertEquals(str(R.string.change_email_error), appUi.toastFlow.value)
        assertTrue(navigationEvents.isEmpty())
        assertFalse(state.saving)
    }

    // endregion

    // region Editing

    @Test
    fun editingAField_clearsItsError() = runTest {
        fill(email = "nope", password = "")
        viewModel.onSendClick()

        viewModel.onNewEmailChanged("new@example.com")
        assertNull(state.emailError)

        viewModel.onPasswordChanged("x")
        assertNull(state.passwordError)
    }

    @Test
    fun showPassword_isToggled() {
        assertFalse(state.showPassword)

        viewModel.onShowPasswordChanged(true)

        assertTrue(state.showPassword)
    }

    // endregion
}
