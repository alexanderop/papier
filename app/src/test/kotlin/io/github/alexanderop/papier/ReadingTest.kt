package io.github.alexanderop.papier

import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.feature.reading.*
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.checkAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReadingTest {
    private fun reading(vararg entries: Entry) = Reading("r", started = "2026-11-20", entries = entries.toList())

    @Test fun `each entry starts where the one before it ended`() {
        // Logged out of order: yesterday's page is entered today, after today's.
        val steps = steps(reading(entry("b", TODAY, 80), entry("a", YESTERDAY, 50)))
        assertEquals(listOf(0 to 50, 50 to 80), steps.map { it.from to it.entry.position })
        assertEquals(listOf(50, 30), steps.map { it.read })
    }

    @Test fun `correcting one entry moves the next one's start with it`() {
        val before = reading(entry("a", YESTERDAY, 50), entry("b", TODAY, 80))
        val after = before.copy(entries = before.entries.map { if (it.id == "a") it.copy(position = 60) else it })
        assertEquals(listOf(60, 20), steps(after).map { it.read })
    }

    @Test fun `going back a chapter is not negative reading`() {
        assertEquals(listOf(50, 0, 40), steps(reading(entry("a", "2026-11-23", 50), entry("b", YESTERDAY, 30), entry("c", TODAY, 70))).map { it.read })
    }

    @Test fun `progress stays within the book, whatever is logged`(): Unit = runBlocking {
        val entries = Arb.bind(Arb.int(0..40), Arb.int(0..MAX_LENGTH)) { ago, page -> plusDays(TODAY, -ago.toLong()) to page }
        checkAll(Arb.list(entries, 0..30), Arb.int(1..MAX_LENGTH)) { days, length ->
            val one = Reading("r", entries = days.mapIndexed { i, (day, page) -> Entry("e$i", day, NOW + i, page.coerceAtMost(length)) })
            assertTrue(fraction(position(one), length)!! in 0f..1f)
            assertTrue(steps(one).all { it.read in 0..length })
            // What was read is never less than how far the reader is.
            assertTrue(steps(one).sumOf { it.read } >= position(one))
        }
    }

    @Test fun `100 percent waits for the last page`() {
        assertEquals("99%", percentText(fraction(999, 1000)!!))
        assertEquals("99%", percentText(fraction(9_999, 10_000)!!))
        assertEquals("100%", percentText(fraction(1000, 1000)!!))
        assertNull(fraction(10, null))
        assertEquals(150, positionAt(50, 300))
    }

    @Test fun `the pace counts the days without reading`() {
        // 100 pages in 5 days, 20 a day: 200 left are 10 days.
        val book = aBook().copy(readings = listOf(Reading("r", started = "2026-11-21", entries = listOf(entry("a", "2026-11-21", 60), entry("b", TODAY, 100)))))
        assertEquals(10, daysLeft(book, TODAY))
        assertNull(daysLeft(book.copy(edition = Edition()), TODAY))
        assertNull("nothing read in two weeks", daysLeft(book, "2027-01-10"))
    }

    @Test fun `a streak lasts until midnight and breaks after it`() {
        val days = setOf("2026-11-22", "2026-11-23", YESTERDAY)
        assertEquals(3, streak(days, TODAY))
        assertEquals(4, streak(days + TODAY, TODAY))
        assertEquals(0, streak(days, "2026-11-26"))
        assertEquals(3, longestStreak(days + "2026-11-01"))
        assertEquals(0, longestStreak(emptySet()))
    }

    @Test fun `minutes of an audiobook are time and never pages`() {
        val audio = aBook("a").copy(edition = Edition(Format.AUDIO, length = 600), readings = listOf(reading(entry("1", TODAY, 45))))
        val print = aBook("p").copy(readings = listOf(reading(entry("2", TODAY, 30, seconds = 1_800))))
        assertEquals(DayRead(30, 45 * 60L + 1_800), readingDays(listOf(audio, print))[TODAY])
        assertEquals("45 min of 10 h · 7%", progressText(audio))
    }

    @Test fun `the daily goal counts in the reader's unit`() {
        assertEquals("5 pages to go", dailyProgress(Goals(GoalUnit.PAGES, 20), DayRead(15, 600))!!.leftText)
        assertTrue(dailyProgress(Goals(GoalUnit.MINUTES, 10), DayRead(0, 600))!!.met)
        assertNull(dailyProgress(Goals(daily = null), DayRead(10)))
    }

    @Test fun `a session counts its running time only, and a clock set back takes nothing away`() {
        assertEquals(90, elapsed(Session("b", NOW, before = 30_000), NOW + 60_000))
        assertEquals(30, elapsed(Session("b", null, before = 30_000), NOW + 60_000))
        assertEquals(30, elapsed(Session("b", NOW, before = 30_000), NOW - 60_000))
        assertEquals(MAX_SECONDS.toLong(), elapsed(Session("b", 0), NOW))
    }
}
