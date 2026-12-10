package com.kaylakautai.inkle.ui.recap

import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiptShareTest {

    @Test
    fun fileName_forAMonth_hasAZeroPaddedMonth() {
        assertEquals("inkle-receipt-2026-03.png", ReceiptShare.fileNameFor(RecapPeriod(2026, 3)))
        assertEquals("inkle-receipt-2026-12.png", ReceiptShare.fileNameFor(RecapPeriod(2026, 12)))
    }

    @Test
    fun fileName_forAYear_hasNoMonth() {
        assertEquals("inkle-receipt-2026.png", ReceiptShare.fileNameFor(RecapPeriod(2026)))
    }
}
