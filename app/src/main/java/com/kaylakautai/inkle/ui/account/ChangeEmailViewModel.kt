package com.kaylakautai.inkle.ui.account

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthException
import com.kaylakautai.inkle.auth.AuthFailure
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.messageRes
import com.kaylakautai.inkle.ui.components.DialogState
import com.kaylakautai.inkle.ui.login.isValidEmail
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Changing the email of an email and password account. A verification link goes to the new
 * address and the account's email only changes once it's opened, so a typo can't lock the
 * reader out; until then they keep signing in with the current one.
 */
@HiltViewModel
class ChangeEmailViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    services: ViewModelServices
) : BaseViewModel(services) {

    val uiState: StateFlow<ChangeEmailUiState>
        field: MutableStateFlow<ChangeEmailUiState> = MutableStateFlow(
            ChangeEmailUiState(currentEmail = authRepository.currentUser?.email)
        )

    fun onNewEmailChanged(value: String) =
        uiState.update { it.copy(newEmail = value, emailError = null) }

    fun onPasswordChanged(value: String) =
        uiState.update { it.copy(password = value, passwordError = null) }

    fun onShowPasswordChanged(show: Boolean) = uiState.update { it.copy(showPassword = show) }

    fun onSendClick() {
        val state = uiState.value
        if (state.saving) return
        val newEmail = state.newEmail.trim()
        val emailError = emailChangeError(newEmail, state.currentEmail)
        val passwordError = PasswordError.MISSING.takeIf { state.password.isEmpty() }
        if (emailError != null || passwordError != null) {
            uiState.update { it.copy(emailError = emailError, passwordError = passwordError) }
            return
        }
        viewModelScope.launch {
            uiState.update { it.copy(saving = true) }
            try {
                authRepository.reauthenticateWithPassword(state.password)
                authRepository.requestEmailChange(newEmail)
                navigateBack()
                showDialog(
                    DialogState(
                        title = getString(R.string.change_email_sent_title),
                        message = getString(
                            R.string.change_email_sent_message,
                            newEmail,
                            state.currentEmail.orEmpty()
                        ),
                        primaryButtonText = getString(R.string.verify_email_sent_ok),
                        onPrimaryClick = { dismissDialog() },
                        onDismissRequest = { dismissDialog() }
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthException) {
                Log.d(TAG, "Changing the email failed: $e")
                when (e.failure) {
                    // From confirming the password: nothing was sent.
                    AuthFailure.INVALID_CREDENTIALS ->
                        uiState.update { it.copy(passwordError = PasswordError.WRONG) }
                    AuthFailure.EMAIL_IN_USE -> uiState.update { it.copy(emailError = EmailError.IN_USE) }
                    AuthFailure.INVALID_EMAIL -> uiState.update { it.copy(emailError = EmailError.INVALID) }
                    else -> showToast(getString(e.failure.messageRes()))
                }
            } catch (e: Exception) {
                Log.d(TAG, "Changing the email failed: $e")
                showToast(getString(R.string.change_email_error))
            } finally {
                uiState.update { it.copy(saving = false) }
            }
        }
    }

    private companion object {
        const val TAG = "ChangeEmailViewModel"
    }
}

/** What's wrong with [newEmail] before it's sent anywhere, or null if it can be tried. */
internal fun emailChangeError(newEmail: String, currentEmail: String?): EmailError? = when {
    !isValidEmail(newEmail) -> EmailError.INVALID
    newEmail.trim().equals(currentEmail?.trim(), ignoreCase = true) -> EmailError.SAME_AS_CURRENT
    else -> null
}
