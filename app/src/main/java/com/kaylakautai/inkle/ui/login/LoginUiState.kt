package com.kaylakautai.inkle.ui.login

data class LoginUiState(
    val email: String = "",
    val isEmailValid: Boolean = false,
    val password: String = "",
    val isPasswordValid: Boolean = false,
    val passwordVisibility: Boolean = false,
    val loginScreenState: LoginScreenState = LoginScreenState.LOGIN,
    val errorMessage: String? = null,
    /** Debug builds with a dev account set: long-pressing the logo fills in the form. */
    val devLoginAvailable: Boolean = false
)

enum class LoginScreenState {
    LOGIN, SIGN_UP;

    companion object {
        fun switch(state: LoginScreenState): LoginScreenState {
            return when (state) {
                LOGIN -> SIGN_UP
                SIGN_UP -> LOGIN
            }
        }
    }

}