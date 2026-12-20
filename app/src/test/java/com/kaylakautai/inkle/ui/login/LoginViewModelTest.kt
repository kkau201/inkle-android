package com.kaylakautai.inkle.ui.login

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthException
import com.kaylakautai.inkle.auth.AuthFailure
import com.kaylakautai.inkle.auth.AuthUser
import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.auth.FakeGoogleIdTokenProvider
import com.kaylakautai.inkle.auth.NoActivityException
import com.kaylakautai.inkle.auth.NoGoogleAccountException
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.Dashboard
import com.kaylakautai.inkle.nav.NavigationEvent
import com.kaylakautai.inkle.nav.Onboarding
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.TestData.UID
import com.kaylakautai.inkle.testing.fakeContext
import com.kaylakautai.inkle.testing.str
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LoginViewModelTest : BaseViewModelTest() {

    private val tokenProvider = FakeGoogleIdTokenProvider()
    private val authRepository = FakeAuthRepository()

    private lateinit var viewModel: LoginViewModel

    @Before
    fun setUp() {
        createViewModel()
    }

    private fun createViewModel(devLogin: DevLogin = DevLogin()) {
        viewModel = LoginViewModel(
            services(),
            tokenProvider,
            authRepository,
            devLogin
        )
    }

    // region Dev login (fills the form from a throwaway test account; debug builds only)

    private val devAccount = DevLogin(email = "dev@example.test", password = "dev-password")

    @Test
    fun devLogin_noAccount_isNotAvailableAndFillsNothing() = runTest {
        assertFalse(viewModel.uiState.value.devLoginAvailable)

        viewModel.onDevLoginFill()

        assertEquals("", viewModel.uiState.value.email)
        assertEquals("", viewModel.uiState.value.password)
    }

    @Test
    fun devLogin_halfFilledAccount_isNotAvailable() = runTest {
        createViewModel(DevLogin(email = "dev@example.test", password = ""))

        viewModel.onDevLoginFill()

        assertFalse(viewModel.uiState.value.devLoginAvailable)
        assertEquals("", viewModel.uiState.value.email)
    }

    @Test
    fun devLogin_fillsTheFormAndMarksItValid_butDoesNotSignIn() = runTest {
        collectNavigation()
        createViewModel(devAccount)
        assertTrue(viewModel.uiState.value.devLoginAvailable)

        viewModel.onDevLoginFill()

        val state = viewModel.uiState.value
        assertEquals("dev@example.test", state.email)
        assertEquals("dev-password", state.password)
        assertTrue(state.isEmailValid)
        assertTrue(state.isPasswordValid)
        // Filling is all it does: signing in is still the Login button's job.
        assertTrue(authRepository.emailSignIns.isEmpty())
        assertTrue(navigationEvents.isEmpty())
    }

    @Test
    fun devLogin_whileSigningUp_switchesToLoginFirst() = runTest {
        createViewModel(devAccount)
        viewModel.onSwitchScreens(LoginScreenState.SIGN_UP)

        viewModel.onDevLoginFill()

        assertEquals(LoginScreenState.LOGIN, viewModel.uiState.value.loginScreenState)
        assertEquals("dev@example.test", viewModel.uiState.value.email)
    }

    // endregion

    private val dashboard = NavigateTo(to = Dashboard, popCurrent = true)
    private fun onboarding(verifyEmail: String? = null) = NavigateTo(to = Onboarding(verifyEmail), popCurrent = true)

    // region Google sign-in

    @Test
    fun googleSignIn_newUser_createsUserDocumentAndNavigatesToOnboarding() = runTest {
        collectNavigation()

        viewModel.onGoogleSignInClick()

        assertEquals(listOf("fake-id-token"), authRepository.receivedIdTokens)
        assertEquals(listOf(UID to TestData.DISPLAY_NAME), authRepository.createdUserDocuments)
        assertEquals(listOf<NavigationEvent?>(onboarding()), navigationEvents)
        assertEquals(LoadingState.Idle, appUi.loadingFlow.value)
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun googleSignIn_existingUser_doesNotCreateDuplicateDocument() = runTest {
        collectNavigation()
        authRepository.existingUserDocuments += UID

        viewModel.onGoogleSignInClick()

        assertTrue(authRepository.createdUserDocuments.isEmpty())
        assertEquals(listOf<NavigationEvent?>(dashboard), navigationEvents)
    }

    @Test
    fun googleSignIn_noGoogleName_usesEmailPrefixAsDisplayName() = runTest {
        authRepository.signedInUser =
            AuthUser(uid = "uid-2", displayName = " ", email = "bookworm@gmail.com")

        viewModel.onGoogleSignInClick()

        assertEquals(listOf("uid-2" to "bookworm"), authRepository.createdUserDocuments)
    }

    @Test
    fun googleSignIn_showsLoadingWhileWaitingForAccountPicker() = runTest {
        val token = CompletableDeferred<String>()
        tokenProvider.onRequest = { token.await() }

        viewModel.onGoogleSignInClick()
        assertTrue(appUi.loadingFlow.value is LoadingState.Loading)

        token.complete("late-token")
        assertEquals(LoadingState.Idle, appUi.loadingFlow.value)
        assertEquals(listOf("late-token"), authRepository.receivedIdTokens)
    }

    @Test
    fun googleSignIn_clickWhileLoading_isIgnored() = runTest {
        tokenProvider.onRequest = { CompletableDeferred<String>().await() }

        viewModel.onGoogleSignInClick()
        viewModel.onGoogleSignInClick()

        assertEquals(1, tokenProvider.requestCount)
    }

    @Test
    fun googleSignIn_userCancels_noErrorAndNoNavigation() = runTest {
        collectNavigation()
        tokenProvider.onRequest = { throw GetCredentialCancellationException("cancelled") }

        viewModel.onGoogleSignInClick()

        assertNull(viewModel.uiState.value.errorMessage)
        assertTrue(navigationEvents.isEmpty())
        assertEquals(LoadingState.Idle, appUi.loadingFlow.value)
    }

    @Test
    fun googleSignIn_screenClosedWhilePickerOpen_resetsLoadingWithoutError() = runTest {
        collectNavigation()
        tokenProvider.onRequest = { CompletableDeferred<String>().await() }
        viewModel.onGoogleSignInClick()
        assertTrue(appUi.loadingFlow.value is LoadingState.Loading)

        // What happens when the ViewModel is cleared mid-request.
        viewModel.viewModelScope.cancel()

        assertEquals(LoadingState.Idle, appUi.loadingFlow.value)
        assertNull(viewModel.uiState.value.errorMessage)
        assertTrue(navigationEvents.isEmpty())
    }

    @Test
    fun googleSignIn_unexpectedError_showsGenericMessageNotRawText() = runTest {
        authRepository.signInError = IllegalStateException("internal details")

        viewModel.onGoogleSignInClick()

        assertEquals(str(R.string.sign_in_failed), viewModel.uiState.value.errorMessage)
    }

    @Test
    fun googleSignIn_noActivity_showsGoogleError() = runTest {
        tokenProvider.onRequest = { throw NoActivityException() }

        viewModel.onGoogleSignInClick()

        assertEquals(str(R.string.google_sign_in_failed), viewModel.uiState.value.errorMessage)
    }

    @Test
    fun googleSignIn_noGoogleAccountOnDevice_tellsUserToAddOne() = runTest {
        tokenProvider.onRequest = { throw NoGoogleAccountException() }

        viewModel.onGoogleSignInClick()

        assertEquals(str(R.string.google_sign_in_no_account), viewModel.uiState.value.errorMessage)
        assertTrue(authRepository.receivedIdTokens.isEmpty())
    }

    @Test
    fun googleSignIn_otherCredentialError_showsGenericGoogleError() = runTest {
        tokenProvider.onRequest = { throw GetCredentialUnknownException("boom") }

        viewModel.onGoogleSignInClick()

        assertEquals(str(R.string.google_sign_in_failed), viewModel.uiState.value.errorMessage)
        assertTrue(authRepository.receivedIdTokens.isEmpty())
    }

    @Test
    fun googleSignIn_emailHasPasswordAccount_tellsUserToLogInWithPassword() = runTest {
        collectNavigation()
        authRepository.signInError = AuthException(AuthFailure.ACCOUNT_EXISTS_WITH_DIFFERENT_SIGN_IN)

        viewModel.onGoogleSignInClick()

        assertEquals(str(R.string.auth_error_use_password), viewModel.uiState.value.errorMessage)
        assertTrue(navigationEvents.isEmpty())
        assertTrue(authRepository.createdUserDocuments.isEmpty())
        assertEquals(LoadingState.Idle, appUi.loadingFlow.value)
    }

    @Test
    fun googleSignIn_clearsPreviousError() = runTest {
        tokenProvider.onRequest = { throw NoGoogleAccountException() }
        viewModel.onGoogleSignInClick()
        assertEquals(str(R.string.google_sign_in_no_account), viewModel.uiState.value.errorMessage)

        tokenProvider.onRequest = { "fake-id-token" }
        viewModel.onGoogleSignInClick()

        assertNull(viewModel.uiState.value.errorMessage)
    }

    // endregion

    // region Email login / register

    @Test
    fun emailLogin_success_signsInWithFormValuesAndNavigates() = runTest {
        collectNavigation()
        authRepository.existingUserDocuments += UID
        viewModel.onEmailChange("reader@example.com")
        viewModel.onPasswordChange("secret")

        viewModel.onSubmitClick()

        assertEquals(listOf("reader@example.com" to "secret"), authRepository.emailSignIns)
        assertTrue(authRepository.createdUserDocuments.isEmpty())
        assertEquals(listOf<NavigationEvent?>(dashboard), navigationEvents)
        assertEquals(LoadingState.Idle, appUi.loadingFlow.value)
    }

    @Test
    fun emailLogin_missingUserDocument_createsItBeforeNavigating() = runTest {
        // e.g. sign-up created the account but the profile write failed
        collectNavigation()
        authRepository.signedInUser =
            AuthUser(uid = "uid-4", displayName = null, email = "lost.reader@example.com")

        viewModel.onSubmitClick()

        assertEquals(listOf("uid-4" to "lost.reader"), authRepository.createdUserDocuments)
        assertEquals(listOf<NavigationEvent?>(onboarding()), navigationEvents)
    }

    @Test
    fun register_profileWriteFails_showsErrorAndNextLoginRepairsIt() = runTest {
        collectNavigation()
        authRepository.signedInUser =
            AuthUser(uid = "uid-5", displayName = null, email = "new.reader@example.com")
        authRepository.createDocumentError = IllegalStateException("Firestore write failed")
        viewModel.onSwitchScreens(LoginScreenState.SIGN_UP)

        viewModel.onSubmitClick()

        // Account exists, but no profile: stay on the screen and say so.
        assertEquals(str(R.string.sign_in_failed), viewModel.uiState.value.errorMessage)
        assertTrue(navigationEvents.isEmpty())
        assertTrue(authRepository.createdUserDocuments.isEmpty())

        // Later the user logs in with the same account and the profile gets created.
        authRepository.createDocumentError = null
        viewModel.onSwitchScreens(LoginScreenState.LOGIN)
        viewModel.onSubmitClick()

        assertEquals(listOf("uid-5" to "new.reader"), authRepository.createdUserDocuments)
        assertEquals(listOf<NavigationEvent?>(onboarding()), navigationEvents)
    }

    @Test
    fun emailLogin_wrongPassword_showsFriendlyMessageAndStaysOnLogin() = runTest {
        collectNavigation()
        authRepository.signInError = AuthException(AuthFailure.INVALID_CREDENTIALS)

        viewModel.onSubmitClick()

        assertEquals(
            str(R.string.auth_error_invalid_credentials),
            viewModel.uiState.value.errorMessage
        )
        assertTrue(navigationEvents.isEmpty())
        assertEquals(LoadingState.Idle, appUi.loadingFlow.value)
    }

    @Test
    fun emailLogin_offline_showsNetworkMessage() = runTest {
        authRepository.signInError = AuthException(AuthFailure.NETWORK)

        viewModel.onSubmitClick()

        assertEquals(str(R.string.auth_error_network), viewModel.uiState.value.errorMessage)
    }

    @Test
    fun register_success_createsUserDocumentFromEmailAndNavigatesToOnboarding() = runTest {
        collectNavigation()
        authRepository.signedInUser =
            AuthUser(uid = "uid-3", displayName = null, email = "new.reader@example.com")
        viewModel.onSwitchScreens(LoginScreenState.SIGN_UP)
        viewModel.onEmailChange("new.reader@example.com")
        viewModel.onPasswordChange("secret1")

        viewModel.onSubmitClick()

        assertEquals(
            listOf("new.reader@example.com" to "secret1"),
            authRepository.emailRegistrations
        )
        assertEquals(listOf("uid-3" to "new.reader"), authRepository.createdUserDocuments)
        assertEquals(listOf<NavigationEvent?>(onboarding(verifyEmail = "new.reader@example.com")), navigationEvents)
    }

    @Test
    fun register_sendsVerificationEmailAndDefersCheckYourEmailDialogUntilAfterOnboarding() = runTest {
        collectNavigation()
        viewModel.onSwitchScreens(LoginScreenState.SIGN_UP)

        viewModel.onSubmitClick()

        assertEquals(1, authRepository.verificationEmailsRequested)
        assertNull(appUi.dialogFlow.value)
        assertEquals(listOf<NavigationEvent?>(onboarding(verifyEmail = TestData.EMAIL)), navigationEvents)
    }

    @Test
    fun register_verificationEmailFails_noDialogButStillOpensOnboarding() = runTest {
        collectNavigation()
        authRepository.verificationEmailSends = false
        viewModel.onSwitchScreens(LoginScreenState.SIGN_UP)

        viewModel.onSubmitClick()

        assertNull(appUi.dialogFlow.value)
        assertEquals(listOf<NavigationEvent?>(onboarding(verifyEmail = null)), navigationEvents)
    }

    @Test
    fun emailLogin_doesNotSendVerificationEmail() = runTest {
        viewModel.onSubmitClick()

        assertEquals(0, authRepository.verificationEmailsRequested)
    }

    @Test
    fun register_emailInUse_explainsHowToSignIn() = runTest {
        authRepository.signInError = AuthException(AuthFailure.EMAIL_IN_USE)
        viewModel.onSwitchScreens(LoginScreenState.SIGN_UP)

        viewModel.onSubmitClick()

        assertEquals(str(R.string.auth_error_email_in_use), viewModel.uiState.value.errorMessage)
        assertTrue(authRepository.createdUserDocuments.isEmpty())
        assertEquals(0, authRepository.verificationEmailsRequested)
    }

    @Test
    fun emailLogin_trimsEmailButSendsPasswordAsTyped() = runTest {
        viewModel.onEmailChange("  reader@example.com ")
        viewModel.onPasswordChange(" pass word ")

        viewModel.onSubmitClick()

        assertEquals(listOf("reader@example.com" to " pass word "), authRepository.emailSignIns)
    }

    @Test
    fun register_trimsEmail() = runTest {
        viewModel.onSwitchScreens(LoginScreenState.SIGN_UP)
        viewModel.onEmailChange("new.reader@example.com ")
        viewModel.onPasswordChange("secret1")

        viewModel.onSubmitClick()

        assertEquals(
            listOf("new.reader@example.com" to "secret1"),
            authRepository.emailRegistrations
        )
    }

    // endregion

    // region Forgot password

    @Test
    fun forgotPassword_noValidEmail_asksForEmailWithoutSending() = runTest {
        viewModel.onEmailChange("reader@")

        viewModel.onForgotPasswordClick()

        assertEquals(
            str(R.string.reset_password_enter_email),
            viewModel.uiState.value.errorMessage
        )
        assertTrue(authRepository.passwordResetEmails.isEmpty())
    }

    @Test
    fun forgotPassword_validEmail_sendsResetToTrimmedEmailAndConfirms() = runTest {
        viewModel.onEmailChange(" reader@example.com ")

        viewModel.onForgotPasswordClick()

        assertEquals(listOf("reader@example.com"), authRepository.passwordResetEmails)
        assertEquals(str(R.string.reset_password_sent), appUi.toastFlow.value)
        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals(LoadingState.Idle, appUi.loadingFlow.value)
    }

    @Test
    fun forgotPassword_failure_showsFriendlyMessage() = runTest {
        authRepository.passwordResetError = AuthException(AuthFailure.TOO_MANY_REQUESTS)
        viewModel.onEmailChange("reader@example.com")

        viewModel.onForgotPasswordClick()

        assertEquals(
            str(R.string.auth_error_too_many_requests),
            viewModel.uiState.value.errorMessage
        )
        assertNull(appUi.toastFlow.value)
        assertEquals(LoadingState.Idle, appUi.loadingFlow.value)
    }

    // endregion

    // region Form validation

    @Test
    fun emailChange_blankIsInvalid() {
        viewModel.onEmailChange("   ")
        assertFalse(viewModel.uiState.value.isEmailValid)

        viewModel.onEmailChange("reader@example.com")
        assertTrue(viewModel.uiState.value.isEmailValid)
    }

    @Test
    fun emailChange_malformedIsInvalidButKeepsInput() {
        viewModel.onEmailChange("reader@example")

        assertFalse(viewModel.uiState.value.isEmailValid)
        assertEquals("reader@example", viewModel.uiState.value.email)
    }

    @Test
    fun emailChange_trailingSpaceIsStillValid() {
        viewModel.onEmailChange("reader@example.com ")

        assertTrue(viewModel.uiState.value.isEmailValid)
    }

    @Test
    fun passwordChange_loginAcceptsAnyNonBlankPassword() {
        viewModel.onPasswordChange("a")
        assertTrue(viewModel.uiState.value.isPasswordValid)
    }

    @Test
    fun passwordChange_signUpRequiresSixCharacters() {
        viewModel.onSwitchScreens(LoginScreenState.SIGN_UP)

        viewModel.onPasswordChange("12345")
        assertFalse(viewModel.uiState.value.isPasswordValid)

        viewModel.onPasswordChange("123456")
        assertTrue(viewModel.uiState.value.isPasswordValid)
    }

    @Test
    fun switchScreens_resetsFormAndError() = runTest {
        tokenProvider.onRequest = { throw NoGoogleAccountException() }
        viewModel.onGoogleSignInClick()
        viewModel.onEmailChange("reader@example.com")
        viewModel.onPasswordChange("secret")

        viewModel.onSwitchScreens(LoginScreenState.SIGN_UP)

        assertEquals(
            LoginUiState(loginScreenState = LoginScreenState.SIGN_UP),
            viewModel.uiState.value
        )
    }

    // endregion

}
