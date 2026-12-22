package io.github.alexanderop.papier

import io.github.alexanderop.papier.core.*
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.checkAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    @Test fun `an ISBN is read however it is written`() {
        for (raw in listOf("9780735211292", "978-0-7352-1129-2", "978 0735211292", "0735211299", "0-7352-1129-9")) assertEquals(raw, "9780735211292", isbn13(raw))
        assertEquals("9780804429573", isbn13("080442957X"))
        assertEquals("9780804429573", isbn13("0-8044-2957-x"))
    }

    @Test fun `what is no book is no ISBN`() {
        // A misread digit, a grocery barcode, sheet music, an X in the middle, too short, letters, nothing.
        for (raw in listOf("9780735211293", "4006381333931", "9790001012348", "08044X9573", "97807352", "hello world 1", "")) assertNull(raw, isbn13(raw))
    }

    @Test fun `every ISBN with a wrong digit is refused`(): Unit = runBlocking {
        checkAll(Arb.list(Arb.int(0..9), 9..9), Arb.int(0..12), Arb.int(1..9)) { digits, at, off ->
            val body = "978" + digits.joinToString("")
            val good = (0..9).map { "$body$it" }.single { isbn13(it) != null }
            val bad = good.toCharArray().also { it[at] = '0' + (it[at] - '0' + off) % 10 }.concatToString()
            assertNull(bad, isbn13(bad))
        }
    }

    @Test fun `texts say one and many`() {
        assertEquals("1 page", counted(1, "page"))
        assertEquals("12,480 pages", counted(12_480, "page"))
        assertEquals(listOf("0 min", "under 1 min", "45 min", "2 h", "2 h 5 min"), listOf(0L, 40, 2_700, 7_200, 7_500).map(::durationText))
        assertEquals(listOf("0:05", "4:05", "1:04:05"), listOf(5L, 245, 3_845).map(::clockText))
        assertEquals(listOf("4.5", "5"), listOf(9, 10).map(::starsText))
    }

    @Test fun `days are named from today`() {
        assertEquals(listOf("Today", "Yesterday", "Mon, Nov 2", "Dec 31, 2025"), listOf(TODAY, YESTERDAY, "2026-11-02", "2025-12-31").map { dayText(it, TODAY) })
        assertEquals("2026-11-23", mondayOf(TODAY))
        assertEquals("2026-11-23", mondayOf("2026-11-29"))
        // Half past midnight in Berlin is still the evening before in UTC.
        assertEquals("2026-11-25", dayOf(NOW - 34_200_000, BERLIN))
    }

    @Test fun `the shelf follows from the readings`() {
        val book = aBook()
        assertEquals(Shelf.WANT, book.shelf)
        assertEquals(Shelf.READING, book.copy(readings = listOf(Reading("1"))).shelf)
        assertEquals(Shelf.PAUSED, book.copy(readings = listOf(Reading("1", paused = true))).shelf)
        assertEquals(Shelf.FINISHED, book.copy(readings = listOf(Reading("1", outcome = Outcome.FINISHED))).shelf)
        // Read again and put away: the last reading decides.
        assertEquals(Shelf.ABANDONED, book.copy(readings = listOf(Reading("1", outcome = Outcome.FINISHED), Reading("2", outcome = Outcome.ABANDONED))).shelf)
    }

    @Test fun `a cover's file name is safe and its own`() {
        assertEquals("covers-openlibrary-org-b-id-12-L-jpg", coverKey("https://covers.openlibrary.org/b/id/12-L.jpg"))
        assertEquals("---------etc-passwd", coverKey("../../../etc/passwd"))
        assertTrue(coverKey("https://x/" + "a".repeat(500)).length <= 100)
    }
}
