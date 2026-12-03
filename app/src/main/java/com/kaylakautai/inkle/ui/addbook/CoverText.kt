package com.kaylakautai.inkle.ui.addbook

import java.util.Locale

/** One line of text read from a cover: what it says, how tall it is and where it sits. */
data class OcrLine(
    val text: String,
    /** The height of the line's box in pixels. Bigger type means bigger height. */
    val height: Int,
    /** The top edge in pixels, so lines can be read top to bottom. */
    val top: Int
)

/** What a cover most likely says. Only a guess: the form it fills is always editable. */
data class CoverGuess(
    val title: String,
    /** Comma separated, as the add-book route takes them. Blank if no author was found. */
    val authors: String
)

/**
 * Guesses the title and author from the lines read off a cover, or null if nothing usable.
 *
 * The biggest type on a cover is almost always the title, so the title is the group of adjacent
 * lines with the tallest text (a wrapped title is joined top to bottom). The author is the
 * next candidate: a group starting with "by", else one that looks like a name.
 */
fun guessTitleAndAuthor(lines: List<OcrLine>): CoverGuess? {
    val groups = lines
        .map { it.copy(text = it.text.trim().replace(WHITESPACE, " ")) }
        .filterNot { it.isNoise() }
        .sortedBy { it.top }
        .groupAdjacentBySize()
    // The tallest group wins; on a tie the higher one on the page does (sortedBy is stable).
    val titleGroup = groups.maxByOrNull { group -> group.maxOf { it.height } } ?: return null
    val title = titleGroup.joinToString(" ") { it.text }.tidy()
    if (title.isEmpty()) return null

    val others = groups.filter { it !== titleGroup }
    val author = others.firstOrNull { it.first().text.startsWithBy() }
        ?: others.filter { group -> group.joinToString(" ") { it.text }.looksLikeName() }
            .maxByOrNull { group -> group.maxOf { it.height } }
    return CoverGuess(title = title, authors = author?.toAuthors().orEmpty())
}

/**
 * The readable lines on a cover, top to bottom, for the reader to pick from when the guess is
 * wrong. Noise, repeats and fragments are left out, and there are at most [MAX_COVER_LINES].
 */
fun readableCoverLines(lines: List<OcrLine>): List<String> =
    lines
        .asSequence()
        .map { it.copy(text = it.text.trim().replace(WHITESPACE, " ")) }
        .filterNot { it.isNoise() }
        .sortedBy { it.top }
        .map { it.text.replace(BY_PREFIX, "").tidy() }
        .distinctBy { it.lowercase() }
        .take(MAX_COVER_LINES)
        .toList()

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

const val MAX_COVER_LINES = 12
private const val MAX_QUERY_LENGTH = 120
private val WHITESPACE = Regex("\\s+")
private val AND = Regex("\\s+(and|&)\\s+", RegexOption.IGNORE_CASE)
private val BY_PREFIX = Regex("^by\\s+", RegexOption.IGNORE_CASE)
private val NOISE = Regex(
    "novel|bestsell|new york times|a memoir|a thriller|winner|award|foreword|" +
        "introduction by|www\\.|http|\\.com|isbn|©|^the \\w+ series$",
    RegexOption.IGNORE_CASE
)
private const val MIN_LETTERS = 3
private const val SAME_SIZE = 0.75

private fun String.startsWithBy() = BY_PREFIX.containsMatchIn(this)

private fun OcrLine.isNoise(): Boolean {
    val letters = text.count { it.isLetter() }
    val digits = text.count { it.isDigit() }
    return letters < MIN_LETTERS ||
        digits > letters ||
        // Blurbs are quoted.
        text.first() in "\"“‘'" ||
        NOISE.containsMatchIn(text)
}

/** Top to bottom, lines whose text is about the same size belong to one block (a wrapped title). */
private fun List<OcrLine>.groupAdjacentBySize(): List<List<OcrLine>> {
    val groups = mutableListOf<MutableList<OcrLine>>()
    for (line in this) {
        val last = groups.lastOrNull()
        val previous = last?.last()
        if (previous != null && minOf(previous.height, line.height) >= SAME_SIZE * maxOf(previous.height, line.height)) {
            last.add(line)
        } else {
            groups.add(mutableListOf(line))
        }
    }
    return groups
}

/** Nearly all letters, in names of two to four words ("A and B" is two names). */
private fun String.looksLikeName(): Boolean {
    val name = replace(BY_PREFIX, "")
    // Initials ("J. R. R."), apostrophes and hyphens are part of names.
    val letters = name.count { it.isLetter() || it in ".'’-" }
    val characters = name.count { !it.isWhitespace() }
    return letters >= 0.9 * characters && name.split(AND).all { person ->
        person.split(' ').count { it.isNotEmpty() } in 2..4
    }
}

private fun List<OcrLine>.toAuthors(): String =
    joinToString(" ") { it.text }
        .replace(BY_PREFIX, "")
        .replace(AND, ", ")
        .tidy()

/** Covers are often ALL CAPS; "THE HOBBIT" reads better in the form as "The Hobbit". */
private fun String.tidy(): String {
    val text = trim()
    if (text.any { it.isLowerCase() }) return text
    return text.split(' ').joinToString(" ") { word ->
        word.lowercase(Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }
}
