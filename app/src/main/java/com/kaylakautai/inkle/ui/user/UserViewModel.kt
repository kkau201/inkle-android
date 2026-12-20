package com.kaylakautai.inkle.ui.user

import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.auth.EmailVerificationStatus
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.currentYear
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.common.ErrorType
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.model.DISPLAY_NAME
import com.kaylakautai.inkle.model.QUOTE
import com.kaylakautai.inkle.model.READING_GOAL
import com.kaylakautai.inkle.model.REWARD
import com.kaylakautai.inkle.model.REWARD_YEAR
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.model.asReadingGoal
import com.kaylakautai.inkle.model.limitTo
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.nav.Recap
import com.kaylakautai.inkle.nav.Settings
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.repo.getProfileOrThrow
import com.kaylakautai.inkle.settings.AppSettings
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
    private val appSettings: AppSettings,
    private val clock: Clock,
    services: ViewModelServices
) : BaseViewModel(services), DefaultLifecycleObserver {
    val uiState: StateFlow<UserUiState>
        field: MutableStateFlow<UserUiState> = MutableStateFlow(
            UserUiState(year = clock.currentYear(), weekStart = appSettings.weekStart.value)
        )

    private var isWatchingProfile = false

    /** "Not now" on the verify-email card hides it until the app is next opened. */
    private var verifyReminderDismissed = false

    init {
        viewModelScope.launch {
            appSettings.weekStart.collect { weekStart ->
                uiState.update { it.copy(weekStart = weekStart) }
            }
        }
    }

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

    /** Opens the in-place name and bio editor, prefilled from the loaded profile. */
    fun onStartProfileEdit() {
        val user = uiState.value.user ?: return
        uiState.update {
            it.copy(
                profileEdit = ProfileEditState(
                    // Trim values stored under older, longer limits so a save isn't rejected by rules.
                    displayNameInput = user.displayName.limitTo(TextLimits.DISPLAY_NAME),
                    bioInput = user.quote.limitTo(TextLimits.QUOTE)
                )
            )
        }
    }

    fun onDisplayNameInputChange(input: String) {
        uiState.update { state ->
            val edit = state.profileEdit ?: return@update state
            state.copy(
                profileEdit = edit.copy(
                    displayNameInput = input.limitTo(TextLimits.DISPLAY_NAME),
                    displayNameError = false
                )
            )
        }
    }

    fun onBioInputChange(input: String) {
        uiState.update { state ->
            val edit = state.profileEdit ?: return@update state
            state.copy(profileEdit = edit.copy(bioInput = input.limitTo(TextLimits.QUOTE)))
        }
    }

    fun onCancelProfileEdit() {
        if (uiState.value.profileEdit?.saving == true) return
        uiState.update { it.copy(profileEdit = null) }
    }

    fun onSaveProfileEdit() {
        val edit = uiState.value.profileEdit ?: return
        if (edit.saving) return
        val displayName = displayNameForSave(edit.displayNameInput)
        if (displayName == null) {
            uiState.update { it.copy(profileEdit = edit.copy(displayNameError = true)) }
            return
        }
        val userId = uiState.value.user?.id ?: authRepository.currentUserId ?: return
        viewModelScope.launch {
            uiState.update { it.copy(profileEdit = edit.copy(saving = true)) }
            val result = try {
                fireRepository.updateUser(
                    userId = userId,
                    userUpdates = mapOf(
                        DISPLAY_NAME to displayName,
                        QUOTE to edit.bioInput
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Saving profile failed: $e")
                uiState.update { state ->
                    state.copy(profileEdit = state.profileEdit?.copy(saving = false))
                }
                showToast(getString(R.string.update_user_error))
                return@launch
            }
            uiState.update { it.copy(profileEdit = null) }
            showWriteToast(result, savedRes = R.string.update_user_saved)
        }
    }

    fun navigateToSettings() {
        navigate(NavigateTo(Settings))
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

    private companion object {
        const val TAG = "UserViewModel"
    }
}

/**
 * The display name to save: the input with surrounding spaces removed, or null if nothing is
 * left (a name is required, and firestore.rules rejects an empty one).
 */
internal fun displayNameForSave(input: String): String? = input.trim().takeIf { it.isNotEmpty() }

/**
 * The reward fields to save: the reward for this year, or both removed (null) when it's left
 * blank. Saved with the year, so a reward doesn't carry into the next year's goal.
 */
internal fun rewardUpdates(input: String, year: Int): Map<String, Any?> {
    val reward = input.trim().takeIf { it.isNotEmpty() }
    return mapOf(REWARD to reward, REWARD_YEAR to reward?.let { year })
}
