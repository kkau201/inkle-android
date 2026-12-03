package com.kaylakautai.inkle.ui.session.catchup

/** Summarise just the chapter, or the story up to and including it. */
internal enum class RecapScope { THIS_CHAPTER, UP_TO_CHAPTER }

/**
 * Everything that is sent to the AI for a summary: the book's title, authors and description, the
 * chapter the reader typed, and the scope. Nothing else goes in, in particular nothing the reader
 * wrote elsewhere in the app, and **not how far the reader is**: told that, the model repeats it
 * back as where the chapter ends, which defeats the check that compares the two.
 */
internal data class CatchUpRequest(
    val title: String,
    val authors: List<String>,
    /** The publisher's description, which carries no spoilers. Null if there is none. */
    val blurb: String?,
    val chapter: ChapterQuery,
    val scope: RecapScope
)

internal const val MAX_BLURB_LENGTH = 1200

private val TAGS = Regex("""<[^>]*>""")
private val LINE_BREAKS = Regex("""(?i)<br\s*/?>|</p>|</li>""")
private val WHITESPACE = Regex("""\s+""")

/** The instruction that frames every request. Kept short, as the on-device and cloud docs advise. */
internal fun catchUpSystemInstruction(): String =
    "You help a reader remember one chapter of a book they have already read, without spoiling " +
        "anything after it. Find the chapter the reader names. Summarise only that chapter, or " +
        "everything up to and including it if asked, in at most 4 plain sentences. Never mention " +
        "anything that happens later. If you are not sure which chapter is meant, or what happens " +
        "in it, say so. Report which chapter you understood, where in the whole book it ends as " +
        "a percentage, your confidence (high or low), and how far into the book the latest event " +
        "you mentioned occurs, as a percentage. Work the percentages out from what you know of the " +
        "book's own length and structure, and use null if you do not know."

/** The request text for [request]. */
internal fun catchUpPrompt(request: CatchUpRequest): String = buildString {
    appendLine("Title: ${request.title.oneLine()}")
    request.authors.filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let {
        appendLine("Authors: ${it.joinToString(", ") { author -> author.oneLine() }}")
    }
    request.blurb?.let { stripHtml(it) }?.takeIf { it.isNotBlank() }?.let {
        appendLine("Publisher description (no spoilers): ${it.take(MAX_BLURB_LENGTH)}")
    }
    when (val chapter = request.chapter) {
        is ChapterQuery.Number -> appendLine("Chapter number: ${chapter.value}")
        is ChapterQuery.Title -> appendLine("Chapter title: \"${chapter.text.replace('"', '\'')}\"")
    }
    appendLine(
        when (request.scope) {
            RecapScope.THIS_CHAPTER -> "Summarise only that chapter."
            RecapScope.UP_TO_CHAPTER -> "Summarise everything up to and including that chapter."
        }
    )
}.trimEnd()

/** A publisher description as plain text: tags removed, line breaks and runs of spaces collapsed. */
internal fun stripHtml(html: String): String =
    html.replace(LINE_BREAKS, " ")
        .replace(TAGS, "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace(WHITESPACE, " ")
        .trim()

private fun String.oneLine(): String = replace(WHITESPACE, " ").trim()
