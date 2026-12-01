package com.kaylakautai.inkle.ui.login

/**
 * A throwaway test account for development: long-pressing the logo on the login screen fills the
 * form with it. Debug builds only. It comes from the local secrets file (DEV_LOGIN_EMAIL and
 * DEV_LOGIN_PASSWORD), and a release build gets an empty one, so it's never [available] there.
 */
data class DevLogin(
    val email: String = "",
    val password: String = ""
) {
    val available: Boolean get() = email.isNotBlank() && password.isNotBlank()
}
