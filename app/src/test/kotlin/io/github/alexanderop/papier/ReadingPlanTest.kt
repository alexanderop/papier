package io.github.alexanderop.papier

import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.Edition
import io.github.alexanderop.papier.core.Entry
import io.github.alexanderop.papier.core.Format
import io.github.alexanderop.papier.core.Outcome
import io.github.alexanderop.papier.core.Reading
import io.github.alexanderop.papier.feature.reading.GoalUnit
import io.github.alexanderop.papier.feature.reading.Goals
import io.github.alexanderop.papier.feature.stats.bookshelf
import io.github.alexanderop.papier.feature.stats.readingPlan
import org.junit.Assert.*
import org.junit.Test

class ReadingPlanTest {
    private val goal = Goals(yearly = 50)
    private fun finished(id: String, date: String?, length: Int?, format: Format = Format.PAPER) =
        Book(id, id, edition = Edition(format, length = length), readings = listOf(Reading("r", ended = date, outcome = Outcome.FINISHED, length = length)))
    private fun logged(day: String, amount: Int, format: Format = Format.PAPER) =
        Book("open", "Open book", edition = Edition(format), readings = listOf(Reading("r", entries = listOf(Entry("e", day, 1, amount)))))

    @Test fun `a 50 book year has an estimated and flexible weekly page goal`() {
        val start = readingPlan(emptyList(), goal, "2027-01-04")!!
        assertEquals(300, start.typicalBook)
        assertTrue(start.estimated)
        assertEquals(291, start.weeklyTarget)
        assertEquals(42, start.todayLeft)
        val tuesday = readingPlan(emptyList(), goal, "2027-01-05")!!
        assertEquals(start.weeklyTarget, tuesday.weeklyTarget)
        assertEquals(49, tuesday.todayLeft)
        val read = readingPlan(listOf(logged("2027-01-05", 30)), goal, "2027-01-05")!!
        assertEquals(19, read.todayLeft)
        assertEquals(30, read.thisWeek)
        val caughtUp = readingPlan(listOf(logged("2027-01-05", 400)), goal, "2027-01-05")!!
        assertEquals("Week goal reached", caughtUp.mission)
    }

    @Test fun `learn book lengths without treating audiobooks as pages or future readings as history`() {
        val books = listOf(finished("one", "2026-12-01", 100), finished("two", "2026-11-01", 300),
            finished("audio", "2026-12-03", 900, Format.AUDIO), finished("unknown", "2026-12-05", null),
            finished("future", "2027-01-08", 1000))
        val plan = readingPlan(books, goal, "2027-01-04")!!
        assertFalse(plan.estimated)
        assertEquals(200, plan.typicalBook)
        assertEquals(0, readingPlan(listOf(logged("2027-01-04", 60, Format.AUDIO)), goal, "2027-01-04")!!.thisWeek)
        val time = readingPlan(books + logged("2027-01-04", 60, Format.AUDIO), goal.copy(unit = GoalUnit.MINUTES), "2027-01-04")!!
        assertEquals(900, time.typicalBook)
        assertEquals(60, time.thisWeek)
    }

    @Test fun `partial weeks and leap years use only days in the current calendar year`() {
        val first = readingPlan(listOf(logged("2026-12-31", 100)), goal, "2027-01-01")!!
        assertEquals(124, first.weeklyTarget)
        assertEquals(0, first.thisWeek)
        val last = readingPlan(emptyList(), Goals(yearly = 1), "2027-12-31")!!
        assertEquals(300, last.weeklyTarget)
        assertEquals(300, last.todayLeft)
        val leap = readingPlan(emptyList(), goal, "2028-01-01")!!
        assertEquals(82, leap.weeklyTarget)
    }

    @Test fun `finishing books lowers the next week estimate and reaching the year goal ends the mission`() {
        val book = finished("one", "2027-01-04", 300)
        val nextWeek = readingPlan(listOf(book), goal, "2027-01-11")!!
        val without = readingPlan(emptyList(), goal, "2027-01-11")!!
        assertTrue(nextWeek.weeklyTarget < without.weeklyTarget)
        assertEquals("Year goal reached", readingPlan(listOf(book), Goals(yearly = 1), "2027-01-04")!!.mission)
        assertNull(readingPlan(emptyList(), Goals(), "2027-01-04"))
    }

    @Test fun `an unfinished book carries its progress over to the next week`() {
        val partial = logged("2027-01-03", 150).copy(edition = Edition(length = 300))
        val newWeek = readingPlan(listOf(partial), Goals(yearly = 1), "2027-01-04")!!
        assertEquals(3, newWeek.weeklyTarget)
        assertEquals(0, newWeek.thisWeek)
        assertEquals(1, newWeek.todayLeft)
    }

    @Test fun `bookshelf has dated completions in order including rereads, extra books and empty places`() {
        val one = finished("one", "2027-01-10", 100)
        val two = finished("two", "2027-01-04", 300)
        val old = finished("old", "2026-12-31", 200)
        val reread = one.copy(readings = one.readings + Reading("again", ended = "2027-02-02", outcome = Outcome.FINISHED))
        val books = listOf(reread, two, old, finished("unknown", null, 100))
        val slots = bookshelf(books, 2027, 50)
        assertEquals(50, slots.size)
        assertEquals(listOf("two", "one", "one"), slots.take(3).map { it?.book?.id })
        assertTrue(slots.drop(3).all { it == null })
        assertEquals(3, bookshelf(books, 2027, 1).size)
        assertEquals(1, bookshelf(books, 2026, null).size)
    }
}
