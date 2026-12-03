package com.kaylakautai.inkle.ui.addbook

import com.kaylakautai.inkle.model.BookStatus

/** A Google Books result for a scanned cover. */
data class CoverMatch(
    val bookId: String,
    val title: String,
    val authors: String,
    /** Already saved to the shelf, so adding it again would be a duplicate. */
    val onShelf: Boolean = false,
    // What the preview shows, from the search result.
    val imageUrl: String? = null,
    val pageCount: Int? = null,
    val description: String? = null,
    /** The authors one by one, as they are saved. [authors] is the same, for showing. */
    val authorNames: List<String> = emptyList()
)

/**
 * The form for adding a book by hand. Text fields hold what was typed; the errors are already
 * resolved to text, shown under their field, and cleared when that field changes.
 */
data class AddBookUiState(
    /** Editing the details of a saved manual book: no status, and saving changes it in place. */
    val isEditing: Boolean = false,
    /** The fields were guessed from a cover photo: show a reminder to check them. */
    val checkBeforeSaving: Boolean = false,
    /** Lines read from the cover; each can be used as the title or added as an author. */
    val coverLines: List<String> = emptyList(),
    /** Books Google Books found for the cover, to open instead of adding by hand. */
    val matches: List<CoverMatch> = emptyList(),
    /** Still looking for [matches]. */
    val findingMatches: Boolean = false,
    /** The match whose preview is open, if any. */
    val previewMatchId: String? = null,
    val title: String = "",
    val titleError: String? = null,
    /** The authors added so far, shown as removable pills. */
    val authors: List<String> = emptyList(),
    /** The name being typed; it becomes a pill on Enter (or on save). */
    val authorInput: String = "",
    val authorsError: String? = null,
    val pages: String = "",
    val pagesError: String? = null,
    val status: BookStatus = BookStatus.LIBRARY,
    /** Reading only: the page the reader is on. Blank means not set. */
    val currentPage: String = "",
    val currentPageError: String? = null,
    /** Finished only: the year, which can't be later than this year. */
    val finishedYear: Int = 0,
    val maxFinishedYear: Int = 0,
    val finishedMonth: Int? = null,
    val finishedDay: String = "",
    /** The day doesn't exist in the chosen month. */
    val finishedDayError: Boolean = false,
    /** The date is after today. */
    val finishedDateError: String? = null,
    /** True from a save until it fails or the screen leaves, so a second tap is ignored. */
    val saving: Boolean = false
)
