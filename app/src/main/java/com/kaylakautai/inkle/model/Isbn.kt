package com.kaylakautai.inkle.model

/** Reads the value of a scanned book barcode. */
internal object Isbn {
    private const val LENGTH = 13

    /**
     * The ISBN-13 in [raw], or null if it isn't one. Hyphens and spaces are ignored. An ISBN-13 is
     * an EAN-13 that starts 978 or 979 and has a correct check digit, which rules out other
     * barcodes (a UPC, a magazine's 977, a QR code).
     */
    fun parse(raw: String?): String? {
        val digits = raw?.filterNot { it == '-' || it.isWhitespace() } ?: return null
        if (digits.length != LENGTH || !digits.all { it in '0'..'9' }) return null
        if (!digits.startsWith("978") && !digits.startsWith("979")) return null
        return digits.takeIf { hasValidCheckDigit(it) }
    }

    /** EAN-13: digits are weighted 1, 3, 1, 3, ... and the total must be a multiple of 10. */
    private fun hasValidCheckDigit(digits: String): Boolean {
        val sum = digits.mapIndexed { index, c -> (c - '0') * if (index % 2 == 0) 1 else 3 }.sum()
        return sum % 10 == 0
    }
}
