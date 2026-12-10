package com.kaylakautai.inkle.ui.recap

import java.time.LocalDate

data class RecapUiState(
    val period: RecapPeriod,
    val stats: RecapStats,
    /** The day the receipt is printed on. */
    val today: LocalDate,
    /** The books and sessions have been read; until then there's nothing true to print. */
    val loaded: Boolean = false,
    val canGoPrevious: Boolean = false,
    val canGoNext: Boolean = false,
    /** Receipts are fed out of the printer; off, they appear already printed. Not saved. */
    val animate: Boolean = true
)
