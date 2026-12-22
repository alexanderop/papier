package io.github.alexanderop.papier

import io.github.alexanderop.papier.app.elm.merged
import io.github.alexanderop.papier.app.state.*
import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.feature.reading.Session
import io.github.alexanderop.papier.feature.transfer.*
import org.junit.Assert.*
import org.junit.Test

class StateTest {
    @Test fun `a saved library comes back equal`() {
        val state = fixture()
        assertEquals(15, state.books.size)
        assertEquals(Loaded.Ok(state), loadState(encodeState(state)))
        assertEquals(Loaded.Ok(AppState()), loadState(encodeState(AppState())))
    }

    @Test fun `a file that is not ours, is newer or is damaged says so`() {
        assertEquals(Loaded.NotPapier, loadState("not json"))
        assertEquals(Loaded.NotPapier, loadState("""{"app":"eisen","version":1}"""))
        assertEquals(Loaded.TooNew(99), loadState("""{"app":"papier","version":99}"""))
        assertTrue(loadState("""{"app":"papier","version":1,"books":7}""") is Loaded.Broken)
        assertTrue(loadState("""{"app":"papier"}""") is Loaded.Broken)
    }

    @Test fun `a goal that is switched off stays off`() {
        val off = AppState(goals = AppState().goals.copy(daily = null, yearly = null))
        assertEquals(Loaded.Ok(off), loadState(encodeState(off)))
    }

    @Test fun `unknown fields of a later app are skipped`() = assertEquals(Loaded.Ok(AppState()), loadState("""{"app":"papier","version":1,"shelfies":[1]}"""))

    @Test fun `a file edited by hand is put right`() {
        val broken = AppState(
            books = listOf(
                aBook("a", length = -4).copy(collections = listOf("gone"), readings = listOf(Reading("1", paused = true), Reading("1"), Reading("2", started = "yesterday", rating = 99, entries = listOf(entry("e", "2026-13-40", 5), entry("f", TODAY, 999_999))))),
                aBook("a"),
            ),
            session = Session("nobody", NOW),
        )
        val state = repaired(broken)
        assertRules(state)
        assertEquals(1, state.books.size)
        assertEquals(listOf(Outcome.ABANDONED, null), state.books.first().readings.map { it.outcome })
        assertNull(state.session)
        assertEquals(state, repaired(state))
    }

    private val csv = java.io.File("src/test/resources/goodreads.csv").readText()

    private fun read(): List<Imported> { var id = 0; return (goodreads(csv, BERLIN) { "g${++id}" } as ImportAnswer.Read).books }

    @Test fun `a Goodreads export keeps shelves, dates, stars and reviews`() {
        val (dune, prozess, circe, ulysses) = read().also { assertEquals(4, it.size) }
        assertEquals("Dune, Part \"One\"", dune.book.title)
        assertEquals(listOf("Frank Herbert", "Brian Herbert", "Kevin Anderson"), dune.book.authors)
        assertEquals("9780441172719", dune.book.edition.isbn)
        assertEquals(412, dune.book.edition.length)
        assertEquals("Ace" to "1990", dune.book.edition.publisher to dune.book.edition.published)
        with(dune.book.readings.single()) { assertEquals(listOf<Any?>("2024-05-01", 8, "Great.\nTwo\nlines, really.", Outcome.FINISHED), listOf(ended, rating, review, outcome)) }
        assertEquals(listOf("Sci fi", "Favourites"), dune.shelves)
        assertEquals(Shelf.WANT to Format.EBOOK, prozess.book.shelf to prozess.book.edition.format)
        assertEquals(Shelf.READING, circe.book.shelf)
        assertNull("the pages of an audiobook are not its minutes", circe.book.edition.length)
        assertEquals(Shelf.ABANDONED, ulysses.book.shelf)
    }

    @Test fun `importing twice adds nothing twice`() {
        var id = 0
        val once = merged(AppState(), read()) { "c${++id}" }
        assertRules(once)
        assertEquals(4, once.books.size)
        assertEquals(listOf("Sci fi", "Favourites"), once.collections.map { it.name })
        assertEquals(once.collections.map { it.id }, once.books.first().collections)
        assertEquals(once, merged(once, read()) { "d${++id}" })
    }

    @Test fun `another CSV is refused`() {
        assertEquals(ImportAnswer.NotGoodreads, goodreads("a,b\n1,2", BERLIN) { "x" })
        assertEquals(ImportAnswer.NotGoodreads, goodreads("", BERLIN) { "x" })
        assertEquals(listOf(listOf("a", "b\nc", ""), listOf("d")), csvRows("a,\"b\nc\",\r\n\r\nd"))
    }
}
