package io.github.alexanderop.papier

import io.github.alexanderop.papier.app.elm.*
import io.github.alexanderop.papier.app.state.AppState
import io.github.alexanderop.papier.app.state.Loaded
import io.github.alexanderop.papier.app.state.encodeState
import io.github.alexanderop.papier.app.state.loadState
import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.feature.awards.medals
import io.github.alexanderop.papier.feature.find.Candidate
import io.github.alexanderop.papier.feature.reading.*
import io.github.alexanderop.papier.feature.stats.*
import org.junit.Assert.*
import org.junit.Test

class CompletionDaysTest {
    @Test fun `adding an already read book and saving today's date counts immediately and after reload`() {
        val yesterday = aBook("other", title = "Other").copy(readings = listOf(Reading("r", entries = listOf(entry("e", YESTERDAY, 12)))))
        val added = stepOf(AppState(books = listOf(yesterday))).send(Msg.Books.Add(Candidate("Finished", edition = Edition(length = 200)), Shelf.FINISHED))
        val book = added.state.books.last()
        val reading = book.readings.single()
        assertEquals(Sheet.EditReading(book.id, reading.id), added.model.nav.sheet)
        assertEquals(DayRead(), added.model.readToday)
        val edit = Msg.Reading.Edit(book.id, reading.id, null, TODAY, 8, "")
        val saved = added.send(edit)
        assertEquals(DayRead(200), saved.model.readToday)
        assertTrue(dailyProgress(saved.state.goals, saved.model.readToday)!!.met)
        assertEquals(2, streak(readingDays(saved.state.books).keys, TODAY))
        assertEquals(212, readingPlan(saved.state.books, saved.state.goals, TODAY)!!.thisWeek)
        val loaded = (loadState(encodeState(saved.state)) as Loaded.Ok).state
        assertEquals(DayRead(200), stepOf(loaded).model.readToday)
        assertEquals(DayRead(200), saved.send(edit).model.readToday)
        val moved = saved.send(edit.copy(ended = YESTERDAY))
        assertEquals(DayRead(), moved.model.readToday)
        assertEquals(DayRead(212), readingDays(moved.state.books)[YESTERDAY])
        val cleared = moved.send(edit.copy(ended = null))
        assertEquals(mapOf(YESTERDAY to DayRead(12)), readingDays(cleared.state.books))
        assertEquals(212, statsOf(cleared.state.books, null).pages)
    }

    @Test fun `existing dated completions count once across days, yearly totals and awards`() {
        val old = aBook(length = 500).copy(readings = listOf(Reading("r", ended = TODAY, outcome = Outcome.FINISHED, length = 300)))
        val logged = aBook("logged").copy(readings = listOf(Reading("r", ended = TODAY, outcome = Outcome.FINISHED, length = 300, entries = listOf(entry("e1", YESTERDAY, 200), entry("e2", TODAY, 300)))))
        val books = listOf(old, logged)
        assertEquals(mapOf(YESTERDAY to DayRead(200), TODAY to DayRead(400)), readingDays(books))
        val year = statsOf(books, 2026)
        assertEquals(600, year.pages)
        assertEquals(600, year.bars.sumOf { it.pages })
        assertEquals(600, statsOf(books, null).pages)
        assertEquals(2, year.longestStreak)
        assertEquals(600, medals(books).first { it.id == "thousand" }.have)
        assertEquals(400, calendar(books, 2026, TODAY).flatten().filterNotNull().single { it.day == TODAY }.read.pages)
    }

    @Test fun `an undated completion invents no day, an unknown length or audio invents no pages or reading time`() {
        val finished = aBook().copy(readings = listOf(Reading("r", outcome = Outcome.FINISHED, length = 300)))
        val unknown = finished.copy(id = "unknown", edition = Edition(), readings = listOf(Reading("r", ended = TODAY, outcome = Outcome.FINISHED)))
        val audio = finished.copy(id = "audio", edition = Edition(Format.AUDIO, length = 600), readings = listOf(Reading("r", ended = TODAY, outcome = Outcome.FINISHED, length = 600)))
        val abandoned = finished.copy(id = "abandoned", readings = listOf(Reading("r", ended = YESTERDAY, outcome = Outcome.ABANDONED, length = 300)))
        val books = listOf(finished, unknown, audio, abandoned)
        assertEquals(mapOf(TODAY to DayRead()), readingDays(books))
        assertEquals(300, statsOf(books, null).pages)
        assertEquals(0, statsOf(books, 2026).pages)
        assertEquals(0L, statsOf(books, null).seconds)
    }
}
