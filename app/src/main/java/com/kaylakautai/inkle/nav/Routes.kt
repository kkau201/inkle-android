package com.kaylakautai.inkle.nav

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/*
 * Every screen the app can navigate to. A route is also its own navigation arguments, so the
 * compiler checks that a screen is opened with what it needs, and the back stack can be saved
 * across process death. The entries that show them are in InkleNavHost.
 */

@Serializable
data object Login : NavKey

/**
 * First-run setup shown once after a brand-new account is created. [verifyEmail] carries the
 * address a verification link was just sent to, so the confirmation dialog shows once the reader
 * reaches the Dashboard instead of interrupting step 1.
 */
@Serializable
data class Onboarding(val verifyEmail: String? = null) : NavKey

/** Home, Session, Search and Profile are tabs inside this one destination. */
@Serializable
data object Dashboard : NavKey

/** A book's details, by its Google Books id. */
@Serializable
data class Details(val bookId: String) : NavKey

/**
 * Edit a saved book's status, rating, notes and dates, by its Google Books id (or its `manual:`
 * id, for a book added by hand, which also has its title, authors and pages editable here).
 */
@Serializable
data class UpdateBook(val bookId: String) : NavKey

/**
 * Add a book by hand. The arguments prefill the form: what was searched for, or what was read
 * off a scanned cover. [authors] is one line, comma separated.
 */
@Serializable
data class AddBook(
    val title: String = "",
    val authors: String = "",
    val pageCount: Int? = null,
    /** The fields were read off a cover photo, so the form asks the reader to check them. */
    val fromCover: Boolean = false,
    /** The readable lines on the cover, offered as chips and used to look for matches. */
    val coverLines: List<String> = emptyList()
) : NavKey

/** The app's settings, opened from Profile. */
@Serializable
data object Settings : NavKey

/** How the reader signs in, with log out and delete account. Opened from Settings. */
@Serializable
data object Account : NavKey

/** Change the password of an email and password account. Opened from Account. */
@Serializable
data object ChangePassword : NavKey

/** Change the email of an email and password account. Opened from Account. */
@Serializable
data object ChangeEmail : NavKey

/** The reading receipt for a month ([month] 1 to 12) of [year], or the whole year when null. */
@Serializable
data class Recap(val year: Int, val month: Int? = null) : NavKey

/** A book's reading journal (all logged sittings and notes), by its shelf id. */
@Serializable
data class Journal(val bookId: String) : NavKey
