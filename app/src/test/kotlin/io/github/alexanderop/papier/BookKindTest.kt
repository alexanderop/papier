package io.github.alexanderop.papier

import io.github.alexanderop.papier.app.elm.*
import io.github.alexanderop.papier.app.state.*
import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.feature.find.*
import io.github.alexanderop.papier.feature.library.*
import io.github.alexanderop.papier.feature.reading.*
import io.github.alexanderop.papier.feature.stats.*
import org.junit.Assert.*
import org.junit.Test

class BookKindTest {
    private fun completed(id: String, kind: BookKind?, date: String? = "2027-01-05", length: Int = 200) =
        Book(id, id, edition = Edition(length = length), kind = kind,
            readings = listOf(Reading("r$id", ended = date, outcome = Outcome.FINISHED, length = length)))

    @Test fun `filters combine with format, subject, search, collection and shelf`() {
        val manga = completed("Blue Manga", BookKind.MANGA).copy(subjects = listOf("Science fiction"),
            collections = listOf("favourites"), edition = Edition(Format.EBOOK, length = 200))
        val print = manga.copy(id = "Print", edition = Edition(Format.PAPER, length = 200))
        val regular = manga.copy(id = "Book", kind = BookKind.BOOK)
        val comic = manga.copy(id = "Comic", kind = BookKind.COMIC)
        val notRead = manga.copy(id = "Unread", readings = emptyList())
        val otherGenre = manga.copy(id = "Other genre", subjects = listOf("Nonfiction"))
        val all = listOf(manga, print, regular, comic, notRead, otherGenre)
        val view = LibraryView(query = "blue", shelf = Shelf.FINISHED, collection = "favourites",
            kind = BookKind.MANGA, format = Format.EBOOK, subject = "science fiction")
        assertEquals(listOf(manga), visible(all, view))
        assertEquals(6, visible(all, LibraryView()).size)
        assertEquals(4, visible(all, LibraryView(kind = BookKind.MANGA)).size)
        assertEquals(listOf(otherGenre), visible(all, LibraryView(subject = "NONFICTION")))
        assertTrue(visible(all, LibraryView(subject = "fiction")).isEmpty())
    }

    @Test fun `regular book target, manga and comic counts are separate while total reading remains shared`() {
        val book = completed("novel", BookKind.BOOK, "2027-01-04", 300)
        val manga = completed("manga", BookKind.MANGA)
        val comic = completed("comic", BookKind.COMIC, "2027-01-06")
        val reread = manga.copy(readings = manga.readings + Reading("again", ended = "2027-01-07", outcome = Outcome.FINISHED, length = 200))
        val old = completed("old-manga", BookKind.MANGA, "2026-12-31")
        val noDate = completed("undated", BookKind.MANGA, null)
        val books = listOf(book, reread, comic, old, noDate)
        assertEquals(1, yearProgress(books, 50, "2027-01-07")?.done)
        assertEquals(listOf("novel", null), bookshelf(books, 2027, 2).map { it?.book?.id })
        val stats = statsOf(books, 2027)
        assertEquals(listOf(1, 2, 1), listOf(stats.booksFinished, stats.mangaFinished, stats.comicsFinished))
        assertEquals(listOf(1, 2, 1), with(stats.bars.first()) { listOf(this.books, this.manga, this.comics) })
        assertEquals(900, stats.pages)
        assertEquals(4, streak(readingDays(books).keys, "2027-01-07"))
        assertEquals(4, statsOf(books, null).mangaFinished)
        assertTrue(recapText(stats).contains("2 manga volumes finished"))
        val baseline = readingPlan(listOf(book), Goals(yearly = 50), "2027-01-07")
        assertEquals(baseline, readingPlan(books, Goals(yearly = 50), "2027-01-07"))
    }

    @Test fun `manga added through the normal shelf flow can be corrected without losing the reading`() {
        val start = stepOf().send(Msg.Books.Add(Candidate("Volume one", edition = Edition(length = 200),
            subjects = listOf("Manga")), Shelf.FINISHED))
        val original = start.state.books.single()
        assertEquals(BookKind.MANGA, original.readingKind)
        val dated = start.send(Msg.Reading.Edit(original.id, original.readings.single().id, null, TODAY, null, ""))
        assertEquals(0, yearProgress(dated.state.books, 50, TODAY)?.done)
        assertEquals(200, readingDays(dated.state.books)[TODAY]?.pages)
        val updated = dated.send(Msg.Books.Save(original.id, draftOf(dated.book(original.id)).copy(kind = BookKind.BOOK)))
        assertEquals(1, yearProgress(updated.state.books, 50, TODAY)?.done)
        assertEquals(dated.book(original.id).readings, updated.book(original.id).readings)
        assertEquals(readingDays(dated.state.books), readingDays(updated.state.books))
        assertEquals(Loaded.Ok(updated.state), loadState(encodeState(updated.state)))
    }

    @Test fun `explicit category wins over tags, and bulk correction affects only the selected series`() {
        val first = completed("one", null).copy(subjects = listOf("Graphic novels"), volume = Volume("series", "Series", 1))
        val second = completed("two", null).copy(volume = Volume("series", "Series", 2))
        val other = completed("other", null).copy(volume = Volume("different", "Other", 1))
        val initial = stepOf(AppState(books = listOf(first, second, other)))
        val updated = initial.send(Msg.Books.Save(first.id, draftOf(first).copy(kind = BookKind.MANGA, applyKindToSeries = true)))
        assertEquals(listOf(BookKind.MANGA, BookKind.MANGA, BookKind.BOOK), updated.state.books.map { it.readingKind })
        assertEquals(initial.state.books.map { it.readings }, updated.state.books.map { it.readings })
        assertEquals(other, updated.book(other.id))
    }

    @Test fun `version three migration preserves data and inherits only a known series kind`() {
        val json = """{"app":"papier","version":3,"books":[
            {"id":"a","title":"Volume one","subjects":["Manga"],"volume":{"group":"s","name":"S","number":1},
             "readings":[{"id":"r","outcome":"finished","ended":"2027-01-05","length":120}]},
            {"id":"b","title":"Volume two","volume":{"group":"s","name":"S","number":2}},
            {"id":"c","title":"Novel 2","volume":{"group":"n","name":"Novel","number":2}}
        ]}"""
        val state = (loadState(json) as Loaded.Ok).state
        assertEquals(STATE_VERSION, state.version)
        assertEquals(listOf(BookKind.MANGA, BookKind.MANGA, BookKind.BOOK), state.books.map { it.readingKind })
        assertEquals("2027-01-05", state.books.first().readings.single().ended)
        assertEquals(120, readingDays(state.books)["2027-01-05"]?.pages)
        assertEquals(0, yearProgress(state.books, 50, "2027-01-05")?.done)
        assertEquals(Loaded.Ok(state), loadState(encodeState(state)))
    }

    @Test fun `structured Open Library manga labels count as manga not books without losing pages`() {
        // Explicit form labels occur on Hunter x Hunter Volume 6 (OL8490520M).
        // Minimal search response for each label, not a title-based classifier.
        val date = "2027-01-05"
        val now = java.time.ZonedDateTime.of(2027, 1, 5, 10, 0, 0, 0, BERLIN).toInstant().toEpochMilli()
        for (tag in listOf("form:manga", "form:manga volume")) {
            val raw = """{"docs":[{"title":"Hunter × Hunter Volume 6","subject":["$tag"]}]}"""
            val candidate = (searchAnswer(200, raw) as SearchAnswer.Found).books.single()
            assertEquals(BookKind.MANGA, candidate.kind)
            val added = stepOf().send(Msg.Books.Add(candidate.copy(edition = Edition(length = 200)), Shelf.FINISHED), now = now)
            val book = added.state.books.single()
            val dated = added.send(Msg.Reading.Edit(book.id, book.readings.single().id, null, date, null, ""), now = now)
            assertEquals(BookKind.MANGA, dated.state.books.single().readingKind)
            assertEquals(1, visible(dated.state.books, LibraryView(kind = BookKind.MANGA)).size)
            assertEquals(0, yearProgress(dated.state.books, 50, date)?.done)
            assertEquals(1, statsOf(dated.state.books, 2027).mangaFinished)
            assertEquals(200, readingDays(dated.state.books)[date]?.pages)
        }
        assertNull(subjectKind(listOf("Manga history", "form:manga history")))
    }

    @Test fun `catalogue kind comes from explicit graphic classification before subject cleanup`() {
        val monster = (searchAnswer(200, answer("isbn/9783551737151"), "9783551737151") as SearchAnswer.Found).books.single()
        assertEquals(BookKind.MANGA, monster.kind)
        val homunculus = (dnbAnswer(200, answer("dnb/9783755501763"), "9783755501763") as LookupAnswer.Found).book
        assertEquals(BookKind.MANGA, homunculus.kind)
        val novel = (dnbAnswer(200, answer("dnb/9783498002947"), "9783498002947") as LookupAnswer.Found).book
        assertNull(novel.kind)
        assertNull(subjectKind(listOf("Manga history", "Japan", "Fiction")))
        assertEquals(BookKind.COMIC, subjectKind(listOf("Graphic novels")))
        assertTrue(omnibusBooks("9781685797294").all { it.readingKind == BookKind.MANGA })
        val saved = stepOf().send(Msg.Nav.Show(Sheet.Track(homunculus.asSeed())))
        val req = saved.cmds.filterIsInstance<Cmd.FindSeries>().single()
        val series = saved.send(Msg.Find.SeriesFound(req.request, emptyList()))
            .send(Msg.Books.Track("Homunculus", 1, 3, 0))
        assertEquals(listOf(BookKind.MANGA, BookKind.MANGA, BookKind.MANGA), series.state.books.map { it.readingKind })
    }
}
