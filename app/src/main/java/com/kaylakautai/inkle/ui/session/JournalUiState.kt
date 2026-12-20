package com.kaylakautai.inkle.ui.session

import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession

data class JournalUiState(
    val book: MBook? = null,
    val sessions: List<MSession> = emptyList(),
    /** True when the book is currently being read, so sessions can be logged or removed here. */
    val isReading: Boolean = false
)
