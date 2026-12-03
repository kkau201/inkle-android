package com.kaylakautai.inkle.nav

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/*
 * Every screen the app can navigate to. A route is also its own navigation arguments, so the
 * compiler checks that a screen is opened with what it needs, and the back stack can be saved
 * across process death. The entries that show them are in InkleNavHost.
 */

@Serializable
data object Splash : NavKey

@Serializable
data object Login : NavKey

/** Home, Session, Search and Profile are tabs inside this one destination. */
@Serializable
data object Dashboard : NavKey

/** A book's details, by its Google Books id. */
@Serializable
data class Details(val bookId: String) : NavKey

/** Edit a saved book's status, rating, notes and dates, by its Google Books id. */
@Serializable
data class UpdateBook(val bookId: String) : NavKey

/**
 * Add a book by hand. The arguments prefill the form (for a scanned or searched book later on);
 * [authors] is one line, comma separated.
 */
@Serializable
data class AddBook(
    val title: String = "",
    val authors: String = "",
    val pageCount: Int? = null,
    /** The fields were read off a cover photo, so the form asks the reader to check them. */
    val fromCover: Boolean = false,
    /** The readable lines on the cover, offered as chips and used to look for matches. */
    val coverLines: List<String> = emptyList(),
    /**
     * Edit the details of this saved manual book (its `manual:` id) instead of adding a new one.
     * The form starts from the saved copy and the other arguments are ignored.
     */
    val editBookId: String? = null
) : NavKey

@Serializable
data object UpdateUser : NavKey
