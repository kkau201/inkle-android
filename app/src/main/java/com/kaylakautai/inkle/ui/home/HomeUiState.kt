package com.kaylakautai.inkle.ui.home

import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.BookStatus

data class HomeUiState(
    val displayName: String? = null,
    val readingList: List<MBook> = emptyList(),
    val hasReadToday: Boolean = false
) {
    val currentReadingList: List<MBook>
        get() = readingList.filter { it.bookStatus == BookStatus.READING }
}