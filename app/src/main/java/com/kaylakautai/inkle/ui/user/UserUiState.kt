package com.kaylakautai.inkle.ui.user

import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.model.MUser
import com.kaylakautai.inkle.settings.WeekStart

data class UserUiState(
    val user: MUser? = null,
    /** The current year, for this year's stamps and reward. Refreshed each time the screen loads. */
    val year: Int = 0,
    val books: List<MBook> = emptyList(),
    val sessions: List<MSession> = emptyList(),
    /** Which day the weekly reading strip starts on. */
    val weekStart: WeekStart = WeekStart.MONDAY,
    /** True when the saved books couldn't be loaded, so [books] being empty isn't real. */
    val booksFailed: Boolean = false,
    /** True once the saved books have loaded, so [books] being empty is real. */
    val booksLoaded: Boolean = false,
    /** Set while the "Verify your email" card should show; it's the address the link went to. */
    val unverifiedEmail: String? = null,
    /** True once a verification email has been resent from the card, to avoid repeat sends. */
    val verificationResent: Boolean = false,
    /** True briefly after the app notices the email was just verified, to say thanks. */
    val emailJustVerified: Boolean = false,
    /** Non-null while the Edit profile dialog is open. */
    val profileEdit: ProfileEditState? = null
)

/** State for the Edit profile dialog shown over the Profile screen. */
data class ProfileEditState(
    val displayNameInput: String = "",
    /** Set when Save is tapped with a blank name; cleared when the name is edited. */
    val displayNameError: Boolean = false,
    val bioInput: String = "",
    val saving: Boolean = false
)