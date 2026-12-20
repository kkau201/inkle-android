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

/** Changing the password of an email and password account. */
class ChangePasswordViewModelTest : BaseViewModelTest() {

    private val authRepository = FakeAuthRepository().apply { current = TestData.authUser }
    private lateinit var viewModel: ChangePasswordViewModel

    private val state get() = viewModel.uiState.value

    @Before
    fun setUp() {
        viewModel = ChangePasswordViewModel(authRepository, services())
    }

    /** Fills the form with a change that is fine, unless a field is overridden. */
    private fun fill(current: String = "old-secret", new: String = "new-secret", confirm: String = new) {
        viewModel.onCurrentPasswordChanged(current)
        viewModel.onNewPasswordChanged(new)
        viewModel.onConfirmPasswordChanged(confirm)
    }

    private fun assertNothingChanged() {
        assertTrue(authRepository.passwordUpdates.isEmpty())
    }

    // region The rules

    @Test
    fun errors_aGoodChange_hasNone() {
        assertFalse(passwordChangeErrors("old-secret", "new-secret", "new-secret").any)
    }

    @Test
    fun errors_noCurrentPassword_isMissing() {
        assertEquals(PasswordError.MISSING, passwordChangeErrors("", "new-secret", "new-secret").current)
    }

    @Test
    fun errors_newPasswordUnderSixCharacters_isTooShort() {
        assertEquals(PasswordError.TOO_SHORT, passwordChangeErrors("old-secret", "12345", "12345").new)
        assertNull(passwordChangeErrors("old-secret", "123456", "123456").new)
    }

    @Test
    fun errors_spacesDoNotCountTowardsTheLength() {
        assertEquals(PasswordError.TOO_SHORT, passwordChangeErrors("old-secret", "ab    ", "ab    ").new)
    }

    @Test
    fun errors_theSamePasswordAgain_isRejected() {
        assertEquals(
            PasswordError.SAME_AS_CURRENT,
            passwordChangeErrors("old-secret", "old-secret", "old-secret").new
        )
    }

    @Test
    fun errors_aConfirmationThatDiffers_isAMismatch() {
        assertEquals(PasswordError.MISMATCH, passwordChangeErrors("old-secret", "new-secret", "new-secrex").confirm)
    }

    @Test
    fun errors_everyProblemIsReportedAtOnce() {
        val errors = passwordChangeErrors("", "123", "456")

        assertEquals(PasswordError.MISSING, errors.current)
        assertEquals(PasswordError.TOO_SHORT, errors.new)
        assertEquals(PasswordError.MISMATCH, errors.confirm)
    }

    // endregion

    // region Saving

    @Test
    fun save_confirmsTheCurrentPasswordThenChangesIt_andLeaves() = runTest {
        collectNavigation()
        fill()

        viewModel.onSaveClick()

        assertEquals(listOf("old-secret"), authRepository.passwordReauths)
        assertEquals(listOf("new-secret"), authRepository.passwordUpdates)
        assertEquals(str(R.string.change_password_done), appUi.toastFlow.value)
        assertEquals(listOf<NavigationEvent?>(NavigateBack), navigationEvents)
        assertFalse(state.saving)
    }

    @Test
    fun save_withProblems_showsThemAndSendsNothing() = runTest {
        collectNavigation()
        fill(current = "", new = "123", confirm = "456")

        viewModel.onSaveClick()

        assertEquals(PasswordError.MISSING, state.currentError)
        assertEquals(PasswordError.TOO_SHORT, state.newError)
        assertEquals(PasswordError.MISMATCH, state.confirmError)
        assertTrue(authRepository.passwordReauths.isEmpty())
        assertNothingChanged()
        assertTrue(navigationEvents.isEmpty())
    }

    @Test
    fun save_wrongCurrentPassword_saysSo_andChangesNothing() = runTest {
        collectNavigation()
        authRepository.reauthError = AuthException(AuthFailure.INVALID_CREDENTIALS)
        fill()

        viewModel.onSaveClick()

        assertEquals(PasswordError.WRONG, state.currentError)
        assertNothingChanged()
        assertTrue(navigationEvents.isEmpty())
        assertFalse(state.saving)
    }

    @Test
    fun save_firebaseSaysTheNewPasswordIsTooWeak_showsItOnTheField() = runTest {
        authRepository.updatePasswordError = AuthException(AuthFailure.WEAK_PASSWORD)
        fill()

        viewModel.onSaveClick()

        assertEquals(PasswordError.TOO_SHORT, state.newError)
        assertNull(state.currentError)
    }

    @Test
    fun save_offline_showsTheNetworkErrorWithoutBlamingAField() = runTest {
        collectNavigation()
        authRepository.reauthError = AuthException(AuthFailure.NETWORK)
        fill()

        viewModel.onSaveClick()

        assertEquals(str(R.string.auth_error_network), appUi.toastFlow.value)
        assertNull(state.currentError)
        assertNothingChanged()
        assertTrue(navigationEvents.isEmpty())
    }

    @Test
    fun save_somethingUnexpected_showsAGeneralError_andStays() = runTest {
        collectNavigation()
        authRepository.updatePasswordError = IllegalStateException("boom")
        fill()

        viewModel.onSaveClick()

        assertEquals(str(R.string.change_password_error), appUi.toastFlow.value)
        assertTrue(navigationEvents.isEmpty())
        assertFalse(state.saving)
    }

    // endregion

    // region Editing

    @Test
    fun editingAField_clearsItsError() = runTest {
        fill(current = "", new = "123", confirm = "456")
        viewModel.onSaveClick()

        viewModel.onCurrentPasswordChanged("x")
        assertNull(state.currentError)

        viewModel.onConfirmPasswordChanged("y")
        assertNull(state.confirmError)
    }

    @Test
    fun changingTheNewPassword_clearsAMismatchThatWasAboutTheOldOne() = runTest {
        fill(new = "new-secret", confirm = "different")
        viewModel.onSaveClick()
        assertEquals(PasswordError.MISMATCH, state.confirmError)

        viewModel.onNewPasswordChanged("different")

        assertNull(state.confirmError)
    }

    @Test
    fun showPasswords_isToggled() {
        assertFalse(state.showPasswords)

        viewModel.onShowPasswordsChanged(true)

        assertTrue(state.showPasswords)
    }

    // endregion
}
