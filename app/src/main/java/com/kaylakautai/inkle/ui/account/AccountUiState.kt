package com.kaylakautai.inkle.ui.account

data class AccountUiState(
    /** The address the account signs in with, if it has one. */
    val email: String? = null,
    /**
     * An email and password account, whose email and password can be changed here. A Google
     * account's are managed in Google.
     */
    val usesPassword: Boolean = false
)
