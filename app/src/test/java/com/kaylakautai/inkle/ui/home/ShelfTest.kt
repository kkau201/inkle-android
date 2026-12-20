package com.kaylakautai.inkle.ui.home

import androidx.compose.ui.unit.dp
import com.google.firebase.Timestamp
import com.kaylakautai.inkle.model.MBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfTest {

    private val started = Timestamp(1_735_689_600, 0)
    private val finished = Timestamp(1_740_000_000, 0)
    private val phoneWidth = 340.dp

    private fun book(
        id: String,
        reading: Boolean = false,
        rating: Double? = null
    ) = MBook(
        id = id,
        googleBookId = "gb-$id",
        title = "Book $id",
        startedReading = started.takeIf { reading || rating != null },
        finishedReading = finished.takeIf { rating != null },
        rating = rating
    )

    @Test
    fun packShelves_emptyShelf_returnsNothing() {
        assertTrue(packShelves(emptyList(), emptyList(), phoneWidth).isEmpty())
    }

    @Test
    fun packShelves_singleShelf_pullsReadingBook() {
        val books = listOf(book("1"), book("2", reading = true), book("3"))
        val widths = List(books.size) { 42.dp }

        val shelves = packShelves(books, widths, phoneWidth)

        assertEquals(1, shelves.size)
        assertEquals(listOf(0, 1, 2), shelves.single().indices)
        assertEquals(1, shelves.single().pulledIndex)
    }

    @Test
    fun packShelves_multipleShelves_pullsOneBookEveryOtherShelf() {
        val books = (1..16).map { index ->
            when (index) {
                1 -> book("1", reading = true)
                else -> book(index.toString())
            }
        }
        val widths = List(books.size) { 44.dp }

        val shelves = packShelves(books, widths, phoneWidth)

        assertTrue("Expected at least 3 shelves, got ${shelves.size}", shelves.size >= 3)
        assertEquals(books.indices.toList(), shelves.flatMap { it.indices })
        shelves.forEachIndexed { shelfIndex, shelf ->
            if (shelfIndex % 2 == 0) {
                assertNotNull("Even shelf $shelfIndex should have a pulled book", shelf.pulledIndex)
                assertTrue(shelf.pulledIndex in shelf.indices)
            } else {
                assertNull("Odd shelf $shelfIndex should be all spines", shelf.pulledIndex)
            }
        }
    }
}
