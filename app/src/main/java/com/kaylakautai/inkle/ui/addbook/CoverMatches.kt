package com.kaylakautai.inkle.ui.addbook

import android.util.Log
import com.kaylakautai.inkle.data.RemoteResult
import com.kaylakautai.inkle.repo.BookRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** A Google Books result for a scanned cover. */
data class CoverMatch(
    val bookId: String,
    val title: String,
    /** The authors one by one, as they are saved. */
    val authorNames: List<String> = emptyList(),
    /** Already saved to the shelf, so adding it again would be a duplicate. */
    val onShelf: Boolean = false,
    // What the preview shows, from the search result.
    val imageUrl: String? = null,
    val pageCount: Int? = null,
    val description: String? = null
) {
    /** The authors as one line, for showing. */
    val authors: String get() = authorNames.joinToString(", ")
}

/** How many Google Books matches to offer for a scanned cover. */
const val MAX_COVER_MATCHES = 3

private const val MAX_QUERY_LENGTH = 120
private const val TAG = "CoverMatches"
private val WHITESPACE = Regex("\\s+")

/**
 * The books Google Books has for a scanned cover, at most [limit]: the results of the first
 * [coverSearchQueries] query that finds anything, with books by [guessedAuthors] first.
 *
 * Empty when nothing is found or the lookup fails (for example offline), which just leaves the
 * prefilled form to carry on with.
 */
suspend fun BookRepository.findCoverMatches(
    title: String,
    guessedAuthors: String,
    lines: List<String>,
    limit: Int = MAX_COVER_MATCHES
): List<CoverMatch> {
    for (query in coverSearchQueries(title, lines)) {
        val result = try {
            getBooksByQuery(query).first { it !is RemoteResult.Loading }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't look up the cover", e)
            return emptyList()
        }
        // An error (e.g. offline) won't be fixed by a looser query.
        val books = (result as? RemoteResult.Success)?.data ?: return emptyList()
        val found = books.mapNotNull { book ->
            val id = book.googleBookId ?: return@mapNotNull null
            val bookTitle = book.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            CoverMatch(
                bookId = id,
                title = bookTitle,
                authorNames = book.authors.orEmpty(),
                imageUrl = book.imgUrl?.takeIf { it.isNotBlank() },
                pageCount = book.pageCount,
                description = book.description?.takeIf { it.isNotBlank() }
            )
        }
        // Same results as searching the title in Search; the author only reorders them.
        val matches = rankByAuthor(found, guessedAuthors).take(limit)
        if (matches.isNotEmpty()) return matches
    }
    return emptyList()
}

/**
 * What to ask Google Books about a cover. The first query that finds something wins.
 *
 * The title alone comes first: that is exactly what typing the title into Search does, so the
 * same books come back in the same order. (A "title plus author" or `intitle:`/`inauthor:` query
 * ranks differently and surfaced other books.) The author is used afterwards to put the right
 * editions first, see [rankByAuthor]. If the title finds nothing, everything read off the cover
 * is the fallback, in case the title and author were split wrongly.
 */
fun coverSearchQueries(title: String, lines: List<String>): List<String> {
    val cleanTitle = title.replace('"', ' ').replace(WHITESPACE, " ").trim()
    return buildList {
        if (cleanTitle.isNotEmpty()) add(cleanTitle)
        val everything = lines.joinToString(" ").replace('"', ' ').take(MAX_QUERY_LENGTH).trim()
        if (everything.isNotEmpty()) add(everything)
    }.distinct()
}

/**
 * Puts the matches whose authors include the guessed author first, keeping Google's order within
 * each group. The guess only reorders: it never hides a book, as it may be wrong.
 */
fun rankByAuthor(matches: List<CoverMatch>, guessedAuthors: String): List<CoverMatch> {
    val surname = guessedAuthors.substringBefore(',')
        .trim().split(' ').lastOrNull()
        ?.trim('.', ',')?.lowercase()
        ?.takeIf { it.length >= 2 }
        ?: return matches
    val (written, others) = matches.partition { surname in it.authors.lowercase() }
    return written + others
}
