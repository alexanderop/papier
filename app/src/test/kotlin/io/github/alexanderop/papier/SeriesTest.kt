package io.github.alexanderop.papier

import io.github.alexanderop.papier.app.elm.*
import io.github.alexanderop.papier.app.state.*
import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.feature.find.*
import io.github.alexanderop.papier.feature.library.*
import io.github.alexanderop.papier.feature.stats.statsOf
import org.junit.Assert.*
import org.junit.Test

class SeriesTest {
    private val isbn = "9783755501763"
    private val seed = (dnbAnswer(200, answer("dnb/$isbn"), isbn) as LookupAnswer.Found).book.asSeed()
    private val siblings = seriesRecords(answer("series/129957730X"), "129957730X", isbn)

    @Test fun `one scan tracks ten distinct German volumes and four undated finishes with undo`() {
        assertEquals("129957730X", seriesParent(answer("dnb/$isbn")))
        assertEquals(10, siblings.size)
        val start = stepOf().send(Msg.Nav.Show(Sheet.Track(seed)))
        val request = start.cmds.filterIsInstance<Cmd.FindSeries>().single()
        val found = Msg.Find.SeriesFound(request.request, siblings)
        assertIgnored(start.send(Msg.Nav.CloseSheet), found)
        val saved = start.send(found).send(Msg.Books.Track("Homunculus", 1, 10, 4))
        val books = saved.state.books
        assertEquals((1..10).map { "Homunculus $it" }, books.map { it.title })
        assertEquals("9783755502036", books[5].edition.isbn)
        assertEquals(4, books.readThrough())
        assertEquals(6, books.count { it.shelf == Shelf.WANT })
        assertEquals(1332, statsOf(books, null).pages)
        assertEquals(0, statsOf(books, 2026).finished.size)
        assertEquals(Loaded.Ok(saved.state), loadState(encodeState(saved.state)))
        assertEquals(AppState(), saved.act().state)
    }

    @Test fun `English omnibus pairs stay separate and repeated updates preserve history`() {
        val english = Book("", "Homunculus (Omnibus) Vol. 1-2", edition = Edition(isbn = "9781685797294", length = 672))
        val german = seed.copy(id = "g")
        val saved = stepOf(AppState(books = listOf(german))).send(Msg.Nav.Show(Sheet.Track(english)))
            .send(Msg.Books.Track("Homunculus (Omnibus)", 1, 5, 2))
        val books = saved.state.books.drop(1)
        assertEquals(5, books.size)
        assertEquals("9798888434727", books.last().edition.isbn)
        val updated = saved.send(Msg.Books.Ownership(books[2].id)).send(Msg.Nav.Show(Sheet.Track(books.first())))
            .send(Msg.Books.Track("Homunculus (Omnibus)", 1, 5, 5))
        assertEquals(books.first(), updated.book(books.first().id))
        assertEquals(german, updated.book("g"))
        assertTrue(updated.book(books[2].id).volume?.owned == true)
        assertEquals(5, statsOf(updated.state.books, null).finished.size)
    }

    @Test fun `an ongoing series grows around existing books without erasing a log`() {
        val book = aBook(title = "One Piece 2").copy(readings = listOf(Reading("r", TODAY, entries = listOf(entry("e", TODAY, 5)))))
        val saved = stepOf(AppState(books = listOf(book))).send(Msg.Nav.Show(Sheet.Track(book)))
            .send(Msg.Books.Track("One Piece", 2, 3, 2))
        val first = saved.state.books.volumes((saved.model.nav.page as Page.Series).group).first()
        val more = saved.send(Msg.Nav.Show(Sheet.Track(first))).send(Msg.Books.Track("One Piece", 1, 5, 3))
        assertEquals(5, more.state.books.size)
        assertEquals(book.current?.entries, more.book(book.id).readings.single().entries)
        assertEquals(Shelf.FINISHED, more.book(book.id).shelf)
        assertEquals(3, more.state.books.count { it.finishedOnce })
        assertNull(first.edition.isbn)
        assertNull(first.edition.length)
        assertEquals(5, more.send(Msg.Books.Ungroup(first.volume!!.group)).state.books.count { it.volume == null })
    }

    @Test fun `a later scan fills an unmatched volume without losing its reading`() {
        val first = Book("", "One Piece 1", listOf("Eiichiro Oda"), Edition(language = "eng", publisher = "Viz Media"))
        val saved = stepOf().send(Msg.Nav.Show(Sheet.Track(first))).send(Msg.Books.Track("One Piece", 1, 2, 2))
        val old = saved.state.books.last()
        val second = Candidate("One Piece, Vol. 2", first.authors, first.edition.copy(isbn = "9781591160571", length = 200))
        val scanned = saved.send(Msg.Find.LookUp("9781591160571")).send(Msg.Find.Looked("9781591160571", LookupAnswer.Found(second)))
        assertEquals(Page.BookPage(old.id), scanned.model.nav.page)
        assertEquals(2, scanned.state.books.size)
        assertEquals(second.edition, scanned.book(old.id).edition)
        assertEquals(old.readings, scanned.book(old.id).readings)
    }

    @Test fun `English discovery excludes other languages and publishers and leaves gaps editable`() {
        val records = (searchAnswer(200, answer("series/9781974709939")) as SearchAnswer.Found).books
        val first = records.first().asSeed()
        val start = stepOf().send(Msg.Nav.Show(Sheet.Track(first)))
        val request = start.cmds.filterIsInstance<Cmd.FindSeries>().single()
        assertEquals("Chainsaw Man", request.englishTitle)
        val other = records.first().copy(title = "Chainsaw Man, Vol. 5", edition = Edition(isbn = isbn, language = "ger"))
        val found = start.send(Msg.Find.SeriesFound(request.request, records + other))
        val saved = found.send(Msg.Books.Track("Chainsaw Man", 1, 5, 0))
        assertEquals("9781974709946", saved.state.books[1].edition.isbn)
        assertNull(saved.state.books[4].edition.isbn)
        assertTrue(saved.state.books.all { it.edition.language == "eng" })
    }

    @Test fun `version one libraries migrate with standalone books and original readings`() {
        val old = java.io.File("../fixtures/reader.json").readText()
        assertTrue(old.contains(Regex(""""version"\s*:\s*1""")))
        val state = (loadState(old) as Loaded.Ok).state
        assertEquals(io.github.alexanderop.papier.app.state.STATE_VERSION, state.version)
        assertTrue(state.books.all { it.volume == null })
        assertTrue(state.books.any { it.readings.isNotEmpty() })
        assertEquals(Loaded.Ok(state), loadState(encodeState(state)))
    }
}
