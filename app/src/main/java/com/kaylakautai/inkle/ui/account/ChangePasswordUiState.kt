package com.kaylakautai.inkle.ui.account

/** What's wrong with a password the reader typed. */
enum class PasswordError {
    /** Nothing typed. */
    MISSING,

    /** The current password isn't the account's. */
    WRONG,

    /** Under [MIN_PASSWORD_LENGTH] characters. */
    TOO_SHORT,

    /** The same as the current one, so nothing would change. */
    SAME_AS_CURRENT,

    /** The confirmation isn't the new password. */
    MISMATCH
}

/** The shortest password Firebase accepts, as the sign-up screen also says. */
internal const val MIN_PASSWORD_LENGTH = 6

data class ChangePasswordUiState(
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    /** Shows what's typed in all three fields. */
    val showPasswords: Boolean = false,
    val currentError: PasswordError? = null,
    val newError: PasswordError? = null,
    val confirmError: PasswordError? = null,
    /** The change is being made, so Save is off and a second tap doesn't repeat it. */
    val saving: Boolean = false
)
