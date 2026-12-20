package com.kaylakautai.inkle.ui.account

/** What's wrong with the new email address. */
enum class EmailError {
    /** Doesn't look like an address. */
    INVALID,

    /** Already the account's address, so nothing would change. */
    SAME_AS_CURRENT,

    /** Another account uses it. */
    IN_USE
}

data class ChangeEmailUiState(
    /** The address the account has now. */
    val currentEmail: String? = null,
    val newEmail: String = "",
    /** The account's password, to confirm it's the owner asking. */
    val password: String = "",
    val showPassword: Boolean = false,
    val emailError: EmailError? = null,
    val passwordError: PasswordError? = null,
    /** The request is being made, so Send is off and a second tap doesn't repeat it. */
    val saving: Boolean = false
)
