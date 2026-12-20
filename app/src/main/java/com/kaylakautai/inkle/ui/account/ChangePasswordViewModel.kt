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
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Changing the password of an email and password account. The current password is asked for
 * every time: Firebase wants a recent sign-in for this, and it stops someone with a borrowed
 * phone changing it.
 */
@HiltViewModel
class ChangePasswordViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    services: ViewModelServices
) : BaseViewModel(services) {

    val uiState: StateFlow<ChangePasswordUiState>
        field: MutableStateFlow<ChangePasswordUiState> = MutableStateFlow(ChangePasswordUiState())

    fun onCurrentPasswordChanged(value: String) =
        uiState.update { it.copy(currentPassword = value, currentError = null) }

    fun onNewPasswordChanged(value: String) =
        // The confirmation was judged against the old one.
        uiState.update { it.copy(newPassword = value, newError = null, confirmError = null) }

    fun onConfirmPasswordChanged(value: String) =
        uiState.update { it.copy(confirmPassword = value, confirmError = null) }

    fun onShowPasswordsChanged(show: Boolean) = uiState.update { it.copy(showPasswords = show) }

    fun onSaveClick() {
        val state = uiState.value
        if (state.saving) return
        val errors = passwordChangeErrors(state.currentPassword, state.newPassword, state.confirmPassword)
        if (errors.any) {
            uiState.update {
                it.copy(currentError = errors.current, newError = errors.new, confirmError = errors.confirm)
            }
            return
        }
        viewModelScope.launch {
            uiState.update { it.copy(saving = true) }
            try {
                authRepository.reauthenticateWithPassword(state.currentPassword)
                authRepository.updatePassword(state.newPassword)
                showToast(getString(R.string.change_password_done))
                navigateBack()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthException) {
                Log.d(TAG, "Changing the password failed: $e")
                when (e.failure) {
                    // From confirming the current password: nothing was changed.
                    AuthFailure.INVALID_CREDENTIALS ->
                        uiState.update { it.copy(currentError = PasswordError.WRONG) }
                    AuthFailure.WEAK_PASSWORD ->
                        uiState.update { it.copy(newError = PasswordError.TOO_SHORT) }
                    else -> showToast(getString(e.failure.messageRes()))
                }
            } catch (e: Exception) {
                Log.d(TAG, "Changing the password failed: $e")
                showToast(getString(R.string.change_password_error))
            } finally {
                uiState.update { it.copy(saving = false) }
            }
        }
    }

    private companion object {
        const val TAG = "ChangePasswordViewModel"
    }
}

/** What's wrong with each field of a password change; null for one that's fine. */
internal data class PasswordChangeErrors(
    val current: PasswordError?,
    val new: PasswordError?,
    val confirm: PasswordError?
) {
    val any: Boolean get() = current != null || new != null || confirm != null
}

/**
 * Checks a password change before anything is sent. Whether the current password is right is
 * only known to Firebase, so that's not decided here.
 */
internal fun passwordChangeErrors(current: String, new: String, confirm: String): PasswordChangeErrors =
    PasswordChangeErrors(
        current = PasswordError.MISSING.takeIf { current.isEmpty() },
        new = when {
            new.trim().length < MIN_PASSWORD_LENGTH -> PasswordError.TOO_SHORT
            new == current -> PasswordError.SAME_AS_CURRENT
            else -> null
        },
        confirm = PasswordError.MISMATCH.takeIf { confirm != new }
    )
