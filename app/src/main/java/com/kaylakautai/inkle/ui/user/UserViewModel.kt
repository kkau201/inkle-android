package com.kaylakautai.inkle.ui.user

import android.util.Log
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthException
import com.kaylakautai.inkle.auth.AuthFailure
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.auth.EmailVerificationStatus
import com.kaylakautai.inkle.auth.GoogleIdTokenProvider
import com.kaylakautai.inkle.auth.NoGoogleAccountException
import com.kaylakautai.inkle.auth.NoActivityException
import com.kaylakautai.inkle.auth.ReauthMethod
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.DebugFlag
import com.kaylakautai.inkle.common.DebugFlagReset
import com.kaylakautai.inkle.common.currentYear
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.ErrorType
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.common.messageRes
import com.kaylakautai.inkle.model.READING_GOAL
import com.kaylakautai.inkle.model.REWARD
import com.kaylakautai.inkle.model.REWARD_YEAR
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.model.asReadingGoal
import com.kaylakautai.inkle.model.limitTo
import com.kaylakautai.inkle.nav.Login
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.Recap
import com.kaylakautai.inkle.nav.Settings
import com.kaylakautai.inkle.nav.UpdateUser
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.repo.getProfileOrThrow
import com.kaylakautai.inkle.ui.components.DialogPasswordInput
import com.kaylakautai.inkle.ui.components.DialogState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

@HiltViewModel
class UserViewModel @Inject constructor(
    private val fireRepository: FireRepository,
    private val authRepository: AuthRepository,
    private val googleIdTokenProvider: GoogleIdTokenProvider,
    private val clock: Clock,
    private val debugFlags: DebugFlagReset,
    services: ViewModelServices
) : BaseViewModel(services), DefaultLifecycleObserver {
    val uiState: StateFlow<UserUiState>
        field: MutableStateFlow<UserUiState> = MutableStateFlow(UserUiState(year = clock.currentYear()))

    private var isWatchingProfile = false

    /** "Not now" on the verify-email card hides it until the app is next opened. */
    private var verifyReminderDismissed = false

    fun loadUser() {
        // Runs on every resume, so a link clicked in the email app is picked up on return.
        checkEmailVerification()
        uiState.update { it.copy(year = clock.currentYear()) }
        if (!isWatchingProfile) {
            isWatchingProfile = true
            viewModelScope.launch {
                fireRepository.user.collect { user ->
                    uiState.update { it.copy(user = user) }
                }
            }
            viewModelScope.launch {
                fireRepository.savedBooks.collect { books ->
                    uiState.update { it.copy(books = books) }
                }
            }
            viewModelScope.launch {
                fireRepository.sessions.collect { sessions ->
                    uiState.update { it.copy(sessions = sessions) }
                }
            }
        }
        viewModelScope.launch {
            try {
                updateLoadingState(LoadingState.Loading())
                val currentUserId = authRepository.currentUserId
                    ?: throw ErrorType.UnknownUserException
                fireRepository.fetchUser(currentUserId).getProfileOrThrow()
                // A books failure doesn't stop the profile showing; the screen says so in place.
                fetchBooks()
                updateLoadingState(LoadingState.Success)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateLoadingState(LoadingState.Failed(e.message))
                showErrorDialog(e)
            }
        }
    }

    fun onRetryBooksClick() {
        viewModelScope.launch {
            updateLoadingState(LoadingState.Loading())
            fetchBooks()
            updateLoadingState(LoadingState.Success)
        }
    }

    private suspend fun fetchBooks() {
        val failed = try {
            fireRepository.fetchSavedBooksByUser().isFailure
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Loading books failed: $e")
            true
        }
        uiState.update { it.copy(booksFailed = failed, booksLoaded = it.booksLoaded || !failed) }
    }

    fun navigateToUpdateUser() {
        navigate(NavigateTo(UpdateUser))
    }

    fun navigateToSettings() {
        navigate(NavigateTo(Settings))
    }

    /**
     * Debug builds only, from the developer menu on the version: forgets what the app remembers
     * having shown, so first-time experiences can be retested (see [DebugFlagReset]). Just [flag],
     * or every flag when it's null. Does nothing in a release build.
     */
    fun onResetDebugFlag(flag: DebugFlag?) {
        val done = if (flag == null) debugFlags.resetAll() else debugFlags.reset(flag)
        if (!done) return
        showToast(
            if (flag == null) {
                getString(R.string.debug_reset_all_done)
            } else {
                getString(R.string.debug_reset_one_done, getString(flag.label))
            }
        )
    }

    /** Opens the reading receipt on the current month. */
    fun navigateToRecap() {
        val today = LocalDate.now(clock)
        navigate(NavigateTo(Recap(year = today.year, month = today.monthValue)))
    }

    /** Saves the year's goal and reward from the back of the stamp card. A blank reward removes it. */
    fun onSaveGoalAndReward(goal: Int, reward: String) {
        val userId = authRepository.currentUserId ?: return
        viewModelScope.launch {
            val result = try {
                fireRepository.updateUser(
                    userId = userId,
                    userUpdates = mapOf(READING_GOAL to goal.asReadingGoal()) +
                        rewardUpdates(reward.limitTo(TextLimits.REWARD), year = clock.currentYear())
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Saving goal and reward failed: $e")
                showToast(getString(R.string.stamp_card_save_error))
                return@launch
            }
            // The card shows the change through the repository's listener.
            showWriteToast(result, savedRes = R.string.stamp_card_saved)
        }
    }

    private fun checkEmailVerification() {
        viewModelScope.launch {
            val email = authRepository.currentUser?.email
            when (authRepository.checkEmailVerification()) {
                EmailVerificationStatus.PENDING -> uiState.update {
                    it.copy(unverifiedEmail = email.takeUnless { verifyReminderDismissed })
                }
                // Shown even if "Not now" was tapped: it's good news, and shown only once.
                EmailVerificationStatus.JUST_VERIFIED -> uiState.update {
                    it.copy(unverifiedEmail = null, emailJustVerified = true)
                }
                EmailVerificationStatus.NOT_NEEDED -> uiState.update {
                    it.copy(unverifiedEmail = null)
                }
            }
        }
    }

    /** The "Email verified" card has been on screen long enough; let it go. */
    fun onEmailVerifiedShown() {
        uiState.update { it.copy(emailJustVerified = false) }
    }

    fun onResendVerificationClick() {
        if (uiState.value.verificationResent) return
        viewModelScope.launch {
            if (authRepository.sendEmailVerification()) {
                uiState.update { it.copy(verificationResent = true) }
                showToast(getString(R.string.verify_email_resent))
            } else {
                showToast(getString(R.string.verify_email_resend_failed))
            }
        }
    }

    fun onDismissVerificationClick() {
        verifyReminderDismissed = true
        uiState.update { it.copy(unverifiedEmail = null) }
    }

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
        const val TAG = "UserViewModel"
    }
}

/**
 * The reward fields to save: the reward for this year, or both removed (null) when it's left
 * blank. Saved with the year, so a reward doesn't carry into the next year's goal.
 */
internal fun rewardUpdates(input: String, year: Int): Map<String, Any?> {
    val reward = input.trim().takeIf { it.isNotEmpty() }
    return mapOf(REWARD to reward, REWARD_YEAR to reward?.let { year })
}
