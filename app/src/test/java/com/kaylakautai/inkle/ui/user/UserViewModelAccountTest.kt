package com.kaylakautai.inkle.ui.user

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthException
import com.kaylakautai.inkle.auth.AuthFailure
import com.kaylakautai.inkle.auth.EmailVerificationStatus
import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.auth.FakeGoogleIdTokenProvider
import com.kaylakautai.inkle.auth.NoActivityException
import com.kaylakautai.inkle.auth.ReauthMethod
import com.kaylakautai.inkle.common.DependencyContextWrapper
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.FakeFirestore
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.fakeContext
import com.kaylakautai.inkle.testing.str
import com.kaylakautai.inkle.ui.destinations.LoginScreenDestination
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Logout and account deletion (with on-the-spot reauthentication) on the profile screen. */
class UserViewModelAccountTest : BaseViewModelTest() {

    private val authRepository = FakeAuthRepository().apply { current = TestData.authUser }
    private val tokenProvider = FakeGoogleIdTokenProvider()
    private val fireRepository =
        FakeFirestore(currentUserId = { authRepository.currentUserId }).repository
    private lateinit var viewModel: UserViewModel

    private val toLogin = NavigateTo(LoginScreenDestination, clearBackStack = true)

    @Before
    fun setUp() {
        viewModel = UserViewModel(
            fireRepository,
            authRepository,
            tokenProvider,
            FakeClock(),
            DependencyContextWrapper(fakeContext())
        )
        viewModel.setMainViewModel(mainViewModel)
    }

    private fun typePassword(password: String) = dialog().passwordInput!!.onValueChange(password)

    private fun assertNothingDeleted() {
        assertEquals(0, authRepository.deleteCount)
        verify(exactly = 0) { fireRepository.clearUserData() }
    }

    // region Logout

    @Test
    fun logout_signsOutClearsCacheAndGoesToLogin() = runTest {
        collectNavigation()

        viewModel.onLogoutClick()
        dialog().onPrimaryClick!!()

        assertEquals(1, authRepository.signOutCount)
        verify { fireRepository.clearUserData() }
        assertEquals(listOf<NavigationEvent?>(toLogin), navigationEvents)
        assertNull(mainViewModel.dialogFlow.value)
    }

    @Test
    fun logout_cancelled_staysSignedIn() = runTest {
        collectNavigation()

        viewModel.onLogoutClick()
        assertEquals(str(R.string.logout_title), dialog().title)
        dialog().onSecondaryClick!!()

        assertEquals(0, authRepository.signOutCount)
        verify(exactly = 0) { fireRepository.clearUserData() }
        assertTrue(navigationEvents.isEmpty())
        assertNull(mainViewModel.dialogFlow.value)
    }

    // endregion

    // region Verify email reminder

    @Test
    fun unverifiedEmailAccount_showsReminderWithTheirAddress() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.PENDING

        viewModel.loadUser()

        assertEquals(TestData.EMAIL, viewModel.uiState.value.unverifiedEmail)
        assertFalse(viewModel.uiState.value.emailJustVerified)
    }

    @Test
    fun verifiedAccount_noReminderAndNoThanks() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.NOT_NEEDED

        viewModel.loadUser()

        assertNull(viewModel.uiState.value.unverifiedEmail)
        assertFalse(viewModel.uiState.value.emailJustVerified)
    }

    @Test
    fun verifyingThenReturning_swapsReminderForThanksThenClears() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.PENDING
        viewModel.loadUser()
        assertNotNull(viewModel.uiState.value.unverifiedEmail)

        // User taps the link in the email, then comes back to the app (screen resumes).
        authRepository.verificationStatus = EmailVerificationStatus.JUST_VERIFIED
        viewModel.loadUser()

        assertNull(viewModel.uiState.value.unverifiedEmail)
        assertTrue(viewModel.uiState.value.emailJustVerified)

        // After the card has shown for a moment.
        viewModel.onEmailVerifiedShown()
        assertFalse(viewModel.uiState.value.emailJustVerified)
    }

    @Test
    fun justVerified_thanksShownEvenAfterNotNow() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.PENDING
        viewModel.loadUser()
        viewModel.onDismissVerificationClick()

        authRepository.verificationStatus = EmailVerificationStatus.JUST_VERIFIED
        viewModel.loadUser()

        assertTrue(viewModel.uiState.value.emailJustVerified)
    }

    @Test
    fun resend_sendsOnceAndConfirms() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.PENDING
        viewModel.loadUser()

        viewModel.onResendVerificationClick()
        viewModel.onResendVerificationClick()

        assertEquals(1, authRepository.verificationEmailsRequested)
        assertTrue(viewModel.uiState.value.verificationResent)
        assertEquals(str(R.string.verify_email_resent), mainViewModel.toastFlow.value)
    }

    @Test
    fun resend_fails_saysSoAndAllowsRetry() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.PENDING
        authRepository.verificationEmailSends = false
        viewModel.loadUser()

        viewModel.onResendVerificationClick()

        assertEquals(str(R.string.verify_email_resend_failed), mainViewModel.toastFlow.value)
        assertEquals(false, viewModel.uiState.value.verificationResent)
    }

    @Test
    fun notNow_hidesReminderEvenWhenScreenReloads() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.PENDING
        viewModel.loadUser()

        viewModel.onDismissVerificationClick()
        viewModel.loadUser()

        assertNull(viewModel.uiState.value.unverifiedEmail)
    }

    // endregion

    // region Delete account: Google

    @Test
    fun deleteGoogleAccount_confirmWithGoogle_reauthsThenDeletesAndGoesToLogin() = runTest {
        collectNavigation()

        viewModel.onDeleteAccountClick()
        assertEquals(str(R.string.delete_account_message_google), dialog().message)
        assertNull(dialog().passwordInput)
        dialog().onPrimaryClick!!()

        assertEquals(1, tokenProvider.requestCount)
        assertEquals(listOf("fake-id-token"), authRepository.googleReauthTokens)
        assertEquals(1, authRepository.deleteCount)
        verify { fireRepository.clearUserData() }
        assertEquals(str(R.string.delete_account_done), mainViewModel.toastFlow.value)
        assertEquals(listOf<NavigationEvent?>(toLogin), navigationEvents)
        assertEquals(LoadingState.Idle, mainViewModel.loadingFlow.value)
        // No logout detour any more.
        assertEquals(0, authRepository.signOutCount)
    }

    @Test
    fun deleteGoogleAccount_pickerClosed_deletesNothingAndSaysNothing() = runTest {
        collectNavigation()
        tokenProvider.onRequest = { throw GetCredentialCancellationException("closed") }

        viewModel.onDeleteAccountClick()
        dialog().onPrimaryClick!!()

        assertNothingDeleted()
        assertNull(mainViewModel.toastFlow.value)
        assertTrue(navigationEvents.isEmpty())
        assertEquals(LoadingState.Idle, mainViewModel.loadingFlow.value)
    }

    @Test
    fun deleteGoogleAccount_differentGoogleAccountPicked_deletesNothing() = runTest {
        authRepository.reauthError = AuthException(AuthFailure.WRONG_ACCOUNT)

        viewModel.onDeleteAccountClick()
        dialog().onPrimaryClick!!()

        assertNothingDeleted()
        assertEquals(str(R.string.auth_error_wrong_account), mainViewModel.toastFlow.value)
    }

    @Test
    fun deleteGoogleAccount_noScreenForPicker_showsGoogleError() = runTest {
        tokenProvider.onRequest = { throw NoActivityException() }

        viewModel.onDeleteAccountClick()
        dialog().onPrimaryClick!!()

        assertNothingDeleted()
        assertEquals(str(R.string.google_sign_in_failed), mainViewModel.toastFlow.value)
        assertEquals(LoadingState.Idle, mainViewModel.loadingFlow.value)
    }

    @Test
    fun deleteGoogleAccount_noGoogleAccountOnDevice_showsGoogleError() = runTest {
        tokenProvider.onRequest = { throw NoCredentialException("no accounts") }

        viewModel.onDeleteAccountClick()
        dialog().onPrimaryClick!!()

        assertNothingDeleted()
        assertEquals(str(R.string.google_sign_in_failed), mainViewModel.toastFlow.value)
    }

    @Test
    fun deleteAccount_whileAnotherRequestIsLoading_isIgnored() = runTest {
        mainViewModel.updateLoadingState(LoadingState.Loading())

        viewModel.onDeleteAccountClick()
        dialog().onPrimaryClick!!()

        assertEquals(0, tokenProvider.requestCount)
        assertNothingDeleted()
    }

    @Test
    fun deleteAccount_cancelled_doesNothing() = runTest {
        collectNavigation()

        viewModel.onDeleteAccountClick()
        dialog().onSecondaryClick!!()

        assertEquals(0, tokenProvider.requestCount)
        assertNothingDeleted()
        assertTrue(navigationEvents.isEmpty())
        assertNull(mainViewModel.dialogFlow.value)
    }

    // endregion

    // region Delete account: email/password

    @Test
    fun deletePasswordAccount_correctPassword_reauthsThenDeletes() = runTest {
        collectNavigation()
        authRepository.reauthMethod = ReauthMethod.PASSWORD

        viewModel.onDeleteAccountClick()
        assertEquals(str(R.string.delete_account_message_password), dialog().message)
        assertNotNull(dialog().passwordInput)
        typePassword("secret1")
        assertEquals("secret1", dialog().passwordInput!!.value)
        dialog().onPrimaryClick!!()

        assertEquals(listOf("secret1"), authRepository.passwordReauths)
        assertEquals(0, tokenProvider.requestCount)
        assertEquals(1, authRepository.deleteCount)
        assertEquals(listOf<NavigationEvent?>(toLogin), navigationEvents)
    }

    @Test
    fun deletePasswordAccount_emptyPassword_asksForItWithoutTrying() = runTest {
        authRepository.reauthMethod = ReauthMethod.PASSWORD

        viewModel.onDeleteAccountClick()
        dialog().onPrimaryClick!!()

        assertEquals(
            str(R.string.delete_account_password_required),
            dialog().passwordInput!!.error
        )
        assertTrue(authRepository.passwordReauths.isEmpty())
        assertNothingDeleted()
    }

    @Test
    fun deletePasswordAccount_wrongPassword_reopensDialogWithErrorAndDeletesNothing() = runTest {
        authRepository.reauthMethod = ReauthMethod.PASSWORD
        authRepository.reauthError = AuthException(AuthFailure.INVALID_CREDENTIALS)

        viewModel.onDeleteAccountClick()
        typePassword("wrong")
        dialog().onPrimaryClick!!()

        assertNothingDeleted()
        assertEquals(str(R.string.delete_account_wrong_password), dialog().passwordInput!!.error)
        assertEquals("", dialog().passwordInput!!.value)
        assertEquals(LoadingState.Idle, mainViewModel.loadingFlow.value)

        // Typing again clears the error.
        typePassword("s")
        assertNull(dialog().passwordInput!!.error)
    }

    @Test
    fun deletePasswordAccount_offline_showsNetworkErrorWithoutReopeningDialog() = runTest {
        authRepository.reauthMethod = ReauthMethod.PASSWORD
        authRepository.reauthError = AuthException(AuthFailure.NETWORK)

        viewModel.onDeleteAccountClick()
        typePassword("secret1")
        dialog().onPrimaryClick!!()

        assertNothingDeleted()
        assertEquals(str(R.string.auth_error_network), mainViewModel.toastFlow.value)
        assertNull(mainViewModel.dialogFlow.value)
    }

    // endregion

    @Test
    fun deleteAccount_deletionFailsAfterReauth_showsErrorAndStays() = runTest {
        collectNavigation()
        authRepository.deleteError = IllegalStateException("Firestore unavailable")

        viewModel.onDeleteAccountClick()
        dialog().onPrimaryClick!!()

        assertEquals(str(R.string.delete_account_error), mainViewModel.toastFlow.value)
        assertTrue(navigationEvents.isEmpty())
        verify(exactly = 0) { fireRepository.clearUserData() }
        assertEquals(LoadingState.Idle, mainViewModel.loadingFlow.value)
    }

}
