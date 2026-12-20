package com.kaylakautai.inkle.ui.account

import android.util.Log
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthException
import com.kaylakautai.inkle.auth.AuthFailure
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.auth.GoogleIdTokenProvider
import com.kaylakautai.inkle.auth.NoActivityException
import com.kaylakautai.inkle.auth.NoGoogleAccountException
import com.kaylakautai.inkle.auth.ReauthMethod
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.messageRes
import com.kaylakautai.inkle.nav.ChangeEmail
import com.kaylakautai.inkle.nav.ChangePassword
import com.kaylakautai.inkle.nav.Login
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.ui.components.DialogPasswordInput
import com.kaylakautai.inkle.ui.components.DialogState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * The account: how the reader signs in, with the ways to change it, and the two things that end
 * a session or the account itself, logging out and deleting it.
 */
@HiltViewModel
class AccountViewModel @Inject constructor(
    private val fireRepository: FireRepository,
    private val authRepository: AuthRepository,
    private val googleIdTokenProvider: GoogleIdTokenProvider,
    services: ViewModelServices
) : BaseViewModel(services) {

    val uiState: StateFlow<AccountUiState>
        field: MutableStateFlow<AccountUiState> = MutableStateFlow(currentAccount())

    private fun currentAccount() = AccountUiState(
        email = authRepository.currentUser?.email,
        usesPassword = authRepository.reauthMethod() == ReauthMethod.PASSWORD
    )

    /** Each time the screen is shown, so an email changed by its verification link shows up. */
    fun onResume() {
        uiState.value = currentAccount()
    }

    fun onChangeEmailClick() = navigate(NavigateTo(ChangeEmail))

    fun onChangePasswordClick() = navigate(NavigateTo(ChangePassword))

    fun onLogoutClick() {
        showDialog(
            DialogState(
                title = getString(R.string.logout_title),
                message = getString(R.string.logout_message),
                primaryButtonText = getString(R.string.logout_yes),
                onPrimaryClick = {
                    dismissDialog()
                    logOut()
                },
                secondaryButtonText = getString(R.string.logout_no),
                onSecondaryClick = { dismissDialog() }
            )
        )
    }

    /**
     * Firebase only deletes an account after a recent sign-in, so the user confirms who they are
     * on the spot: with the Google account picker, or by typing their password.
     */
    fun onDeleteAccountClick() {
        when (authRepository.reauthMethod()) {
            ReauthMethod.GOOGLE -> showGoogleDeleteDialog()
            ReauthMethod.PASSWORD -> showPasswordDeleteDialog(password = "", error = null)
        }
    }

    private fun showGoogleDeleteDialog() {
        showDialog(
            DialogState(
                title = getString(R.string.delete_account_title),
                message = getString(R.string.delete_account_message_google),
                primaryButtonText = getString(R.string.delete_account_confirm),
                onPrimaryClick = {
                    dismissDialog()
                    deleteAccount {
                        authRepository.reauthenticateWithGoogle(googleIdTokenProvider.requestIdToken())
                    }
                },
                secondaryButtonText = getString(R.string.update_cancel),
                onSecondaryClick = { dismissDialog() }
            )
        )
    }

    private fun showPasswordDeleteDialog(password: String, error: String?) {
        showDialog(
            DialogState(
                title = getString(R.string.delete_account_title),
                message = getString(R.string.delete_account_message_password),
                passwordInput = DialogPasswordInput(
                    label = getString(R.string.delete_account_password_label),
                    value = password,
                    error = error,
                    onValueChange = { showPasswordDeleteDialog(password = it, error = null) }
                ),
                primaryButtonText = getString(R.string.delete_account_confirm),
                onPrimaryClick = {
                    if (password.isEmpty()) {
                        showPasswordDeleteDialog(
                            password = password,
                            error = getString(R.string.delete_account_password_required)
                        )
                    } else {
                        dismissDialog()
                        deleteAccount(
                            onWrongPassword = {
                                showPasswordDeleteDialog(
                                    password = "",
                                    error = getString(R.string.delete_account_wrong_password)
                                )
                            }
                        ) {
                            authRepository.reauthenticateWithPassword(password)
                        }
                    }
                },
                secondaryButtonText = getString(R.string.update_cancel),
                onSecondaryClick = { dismissDialog() }
            )
        )
    }

    /**
     * Runs [reauthenticate], then deletes the account. Nothing is deleted unless the user
     * successfully confirms who they are first.
     */
    private fun deleteAccount(
        onWrongPassword: (() -> Unit)? = null,
        reauthenticate: suspend () -> Unit
    ) {
        if (getLoadingState().value is LoadingState.Loading) return
        viewModelScope.launch {
            updateLoadingState(LoadingState.Loading(LoadingState.LoadingType.FULL_SCREEN))
            try {
                reauthenticate()
                authRepository.deleteAccount()
                fireRepository.clearUserData()
                showToast(getString(R.string.delete_account_done))
                navigate(NavigateTo(Login, clearBackStack = true))
            } catch (e: GetCredentialCancellationException) {
                // User closed the Google account picker: they changed their mind.
                Log.d(TAG, "Delete account cancelled: ${e.message}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthException) {
                Log.d(TAG, "Delete account failed: $e")
                if (e.failure == AuthFailure.INVALID_CREDENTIALS && onWrongPassword != null) {
                    onWrongPassword()
                } else {
                    showToast(getString(e.failure.messageRes()))
                }
            } catch (e: Exception) {
                Log.d(TAG, "Delete account failed: $e")
                val message = when (e) {
                    is NoGoogleAccountException -> R.string.google_sign_in_no_account
                    is NoActivityException, is GetCredentialException -> R.string.google_sign_in_failed
                    else -> R.string.delete_account_error
                }
                showToast(getString(message))
            } finally {
                updateLoadingState(LoadingState.Idle)
            }
        }
    }

    private fun logOut() {
        viewModelScope.launch {
            authRepository.signOut()
            fireRepository.clearUserData()
            // Drop every signed-in screen so Back can't return to them.
            navigate(NavigateTo(Login, clearBackStack = true))
        }
    }

    private companion object {
        const val TAG = "AccountViewModel"
    }
}
