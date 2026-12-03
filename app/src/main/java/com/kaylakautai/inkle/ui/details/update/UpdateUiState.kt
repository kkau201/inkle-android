package com.kaylakautai.inkle.ui.details.update

import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.BookStatus

data class UpdateUiState(
    val bookId: String? = null,
    val book: MBook? = null,
    val isSaved: Boolean = false,
    val noteInput: String = "",
    val selectedStatus: BookStatus = BookStatus.LIBRARY,
    val selectedRating: Int = 0,
    val finishedYear: Int = 0,
    /** The latest year the finished date can be set to: this year. */
    val maxFinishedYear: Int = 0,
    val finishedMonth: Int? = null,
    val finishedDay: String = "",
    val finishedOnError: Boolean = false,
    /**
     * The page the reader is on, while the book is Reading. Blank means none is saved, so
     * progress comes from the logged sessions.
     */
    val currentPageInput: String = "",
    val currentPageError: Boolean = false,
    /** A book added by hand: its title, authors and pages can be fixed here too. */
    val isManual: Boolean = false,
    val titleInput: String = "",
    val titleError: String? = null,
    /** The authors so far, shown as removable pills. */
    val authors: List<String> = emptyList(),
    /** The name being typed; it becomes a pill on Enter (or on save). */
    val authorInput: String = "",
    val authorsError: String? = null,
    val pagesInput: String = "",
    val pagesError: String? = null
)