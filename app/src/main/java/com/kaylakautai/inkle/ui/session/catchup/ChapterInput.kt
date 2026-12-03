package com.kaylakautai.inkle.ui.session.catchup

/** How the reader names a chapter: by its number, or (for books that don't number them) its title. */
internal enum class ChapterMode { NUMBER, TITLE }

/** The chapter the reader asked for. */
internal sealed interface ChapterQuery {
    data class Number(val value: Int) : ChapterQuery

    data class Title(val text: String) : ChapterQuery
}

internal const val MAX_CHAPTER_NUMBER = 999
internal const val MAX_TITLE_LENGTH = 80

private val WHITESPACE = Regex("""\s+""")

/**
 * What the field should hold after [raw] is typed or pasted. A number is digits only, as many
 * as [MAX_CHAPTER_NUMBER] has; a title is one line of at most [MAX_TITLE_LENGTH] characters.
 * The typed chapter goes into a prompt, so it is kept short and plain.
 */
internal fun cleanChapterInput(mode: ChapterMode, raw: String): String = when (mode) {
    ChapterMode.NUMBER -> raw.filter(Char::isDigit).take(MAX_CHAPTER_NUMBER.toString().length)
    ChapterMode.TITLE -> raw.replace(WHITESPACE, " ").trimStart().take(MAX_TITLE_LENGTH)
}

/** The chapter [raw] names, or null if it names none (blank, 0, or over [MAX_CHAPTER_NUMBER]). */
internal fun parseChapterInput(mode: ChapterMode, raw: String): ChapterQuery? = when (mode) {
    ChapterMode.NUMBER -> cleanChapterInput(mode, raw).toIntOrNull()
        ?.takeIf { it in 1..MAX_CHAPTER_NUMBER }
        ?.let { ChapterQuery.Number(it) }
    ChapterMode.TITLE -> cleanChapterInput(mode, raw).trim()
        .takeIf { title -> title.any { it.isLetterOrDigit() } }
        ?.let { ChapterQuery.Title(it) }
}
