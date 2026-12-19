package com.kaylakautai.inkle.ui.home

import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.BookStatus

data class HomeUiState(
    val displayName: String? = null,
    val readingList: List<MBook> = emptyList(),
    val hasReadToday: Boolean = false,
    /** The year whose receipt Home is offering right now, or null when there's nothing to offer. */
    val recapPromptYear: Int? = null
) {
    val currentReadingList: List<MBook>
        get() = readingList.filter { it.bookStatus == BookStatus.READING }
}