package com.kaylakautai.inkle.model

/*
 * Reading what is typed into the title, authors and pages fields, shared by the screens that add a
 * book by hand and edit one, so both follow the same rules (which match firestore.rules).
 */

/** Keeps the digits typed, up to [maxDigits] (a page can't have more than the page limit does). */
internal fun String.digitsOnly(maxDigits: Int = StoredBook.MAX_PAGE.toString().length): String =
    filter(Char::isDigit).take(maxDigits)

/** A typed page from 1 to [max], or null if blank or out of range. */
internal fun String.toPageOrNull(max: Int): Int? =
    takeIf { it.isNotEmpty() }?.toIntOrNull()?.takeIf { it in 1..max }

/** A number with thousands separators, for messages ("100,000"). */
internal fun Int.grouped(): String = "%,d".format(this)

/** What entering a typed author name (Enter, or the add button) does. */
internal sealed interface AuthorEntry {
    /** Nothing was typed. */
    data object Blank : AuthorEntry

    /** The name is already there (ignoring case): the input is just cleared. */
    data object Duplicate : AuthorEntry

    /** There are already [StoredBook.MAX_AUTHORS] authors. */
    data object TooMany : AuthorEntry

    /** The name joined the list. */
    data class Added(val authors: List<String>) : AuthorEntry
}

internal fun List<String>.enter(typed: String): AuthorEntry {
    val name = typed.trim()
    return when {
        name.isEmpty() -> AuthorEntry.Blank
        any { it.equals(name, ignoreCase = true) } -> AuthorEntry.Duplicate
        size >= StoredBook.MAX_AUTHORS -> AuthorEntry.TooMany
        else -> AuthorEntry.Added(this + name)
    }
}

/**
 * These authors plus a name typed but not yet entered, so it isn't lost on save. May be over
 * [StoredBook.MAX_AUTHORS]: the caller reports that.
 */
internal fun List<String>.withPending(typed: String): List<String> {
    val pending = typed.trim()
    return if (pending.isNotEmpty() && none { it.equals(pending, ignoreCase = true) }) this + pending else this
}
