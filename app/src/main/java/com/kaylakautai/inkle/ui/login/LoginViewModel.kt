package com.kaylakautai.inkle.ui.login

import android.util.Log
import androidx.core.util.PatternsCompat
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthException
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.auth.AuthUser
import com.kaylakautai.inkle.auth.GoogleIdTokenProvider
import com.kaylakautai.inkle.auth.NoGoogleAccountException
import com.kaylakautai.inkle.auth.NoActivityException
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.common.messageRes
import com.kaylakautai.inkle.nav.Dashboard
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.Onboarding
import com.kaylakautai.inkle.ui.components.DialogState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

@HiltViewModel
class LoginViewModel @Inject constructor(
    services: ViewModelServices,
    private val googleIdTokenProvider: GoogleIdTokenProvider,
    private val authRepository: AuthRepository,
    private val devLogin: DevLogin
) : BaseViewModel(services) {

    private val _uiState: MutableStateFlow<LoginUiState> =
        MutableStateFlow(LoginUiState(devLoginAvailable = devLogin.available))
    val uiState: StateFlow<LoginUiState> = _uiState

    fun onEmailChange(input: String) {
        _uiState.update { it.copy(email = input, isEmailValid = isValidEmail(input)) }
    }

    fun onPasswordChange(input: String) {
        val minimum = if (uiState.value.loginScreenState == LoginScreenState.SIGN_UP) 6 else 1
        val isValid = input.trim().length >= minimum
        _uiState.update { it.copy(password = input, isPasswordValid = isValid) }
    }

    /**
     * Fills the form with the dev account (see [DevLogin]); does nothing without one. It only
     * fills: signing in is still the Login button's job.
     */
    fun onDevLoginFill() {
        if (!devLogin.available) return
        if (uiState.value.loginScreenState != LoginScreenState.LOGIN) {
            onSwitchScreens(LoginScreenState.LOGIN)
        }
        onEmailChange(devLogin.email)
        onPasswordChange(devLogin.password)
    }

    fun updatePasswordVisibility(visible: Boolean) {
        _uiState.update { it.copy(passwordVisibility = visible) }
    }

    fun onSwitchScreens(state: LoginScreenState) {
        _uiState.update {
            it.copy(
                email = "",
                password = "",
                isEmailValid = false,
                isPasswordValid = false,
                loginScreenState = state,
                errorMessage = null
            )
        }
    }

    fun onSubmitClick() {
        if (uiState.value.loginScreenState == LoginScreenState.LOGIN) onLoginClick() else onRegisterClick()
    }

    private fun onLoginClick() = launchSignIn("Email login") {
        // Email is trimmed (keyboards often add a trailing space); the password is sent as typed.
        SignInOutcome(
            user = authRepository.signInWithEmail(uiState.value.email.trim(), uiState.value.password)
        )
    }

    private fun onRegisterClick() = launchSignIn("Register") {
        val user = authRepository.registerWithEmail(uiState.value.email.trim(), uiState.value.password)
        // Optional: a verified address lets Firebase keep the password if the user later
        // signs in with Google using the same Gmail address.
        val verifyEmail = if (authRepository.sendEmailVerification()) {
            user.email ?: uiState.value.email.trim()
        } else {
            null
        }
        SignInOutcome(user = user, verifyEmail = verifyEmail)
    }

    fun onGoogleSignInClick() = launchSignIn("Google sign-in") {
        val idToken = googleIdTokenProvider.requestIdToken()
        SignInOutcome(user = authRepository.signInWithGoogle(idToken))
    }

    /** Sends a password reset link to the email typed in the form. */
    fun onForgotPasswordClick() {
        val email = uiState.value.email.trim()
        if (!isValidEmail(email)) {
            _uiState.update { it.copy(errorMessage = getString(R.string.reset_password_enter_email)) }
            return
        }
        _uiState.update { it.copy(errorMessage = null) }
        if (getLoadingState().value is LoadingState.Loading) return

        viewModelScope.launch {
            updateLoadingState(LoadingState.Loading())
            try {
                authRepository.sendPasswordResetEmail(email)
                showToast(getString(R.string.reset_password_sent, email))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Password reset failed: $e")
                _uiState.update { it.copy(errorMessage = errorMessageFor(e)) }
            } finally {
                updateLoadingState(LoadingState.Idle)
            }
        }
    }

    /**
     * Runs a sign-in [action] with the shared loading/error handling, makes sure the signed-in
     * user has a profile document, then opens Onboarding for a brand-new account or Dashboard for
     * a returning one. Ignored while another sign-in is already loading.
     */
    private fun launchSignIn(name: String, action: suspend () -> SignInOutcome) {
        Log.d(TAG, "$name clicked")
        _uiState.update { it.copy(errorMessage = null) }
        if (getLoadingState().value is LoadingState.Loading) return

        viewModelScope.launch {
            updateLoadingState(LoadingState.Loading())
            try {
                val outcome = action()
                val isNewProfile = authRepository.ensureUserDocument(outcome.user)
                if (isNewProfile) {
                    navigate(NavigateTo(to = Onboarding(verifyEmail = outcome.verifyEmail), popCurrent = true))
                } else {
                    outcome.verifyEmail?.let(::showVerifyEmailDialog)
                    navigate(NavigateTo(to = Dashboard, popCurrent = true))
                }
            } catch (e: GetCredentialCancellationException) {
                // User dismissed the Google account picker: not an error.
                Log.d(TAG, "$name cancelled: ${e.message}")
            } catch (e: CancellationException) {
                // The coroutine itself was cancelled (e.g. screen closed); let it propagate.
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "$name failed: $e")
                _uiState.update { it.copy(errorMessage = errorMessageFor(e)) }
            } finally {
                // Loading state lives in the activity-wide AppUi, so always reset it,
                // including on cancellation, or the next screen would be stuck loading.
                updateLoadingState(LoadingState.Idle)
            }
        }
    }

    private fun showVerifyEmailDialog(email: String) {
        showDialog(
            DialogState(
                title = getString(R.string.verify_email_sent_title),
                message = getString(R.string.verify_email_sent_message, email),
                primaryButtonText = getString(R.string.verify_email_sent_ok),
                onPrimaryClick = { dismissDialog() },
                onDismissRequest = { dismissDialog() }
            )
        )
    }

    private data class SignInOutcome(val user: AuthUser, val verifyEmail: String? = null)

    private fun errorMessageFor(e: Exception): String = when (e) {
        is AuthException -> getString(e.failure.messageRes())
        is NoGoogleAccountException -> getString(R.string.google_sign_in_no_account)
        is NoActivityException, is GetCredentialException -> getString(R.string.google_sign_in_failed)
        // Anything else (e.g. a Firestore error writing the profile) gets a generic message
        // rather than a raw, untranslated exception message.
        else -> getString(R.string.sign_in_failed)
    }

    private companion object {
        const val TAG = "LoginViewModel"
    }
}

/**
 * Basic shape check ("something@domain.tld", surrounding whitespace ignored). Anything stricter
 * is left to Firebase, which rejects malformed addresses itself.
 */
internal fun isValidEmail(input: String): Boolean =
    PatternsCompat.EMAIL_ADDRESS.matcher(input.trim()).matches()
