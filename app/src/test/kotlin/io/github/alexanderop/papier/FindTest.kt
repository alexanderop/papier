package io.github.alexanderop.papier

import io.github.alexanderop.papier.core.Format
import io.github.alexanderop.papier.feature.find.*
import org.junit.Assert.*
import org.junit.Test

/** The catalogues' answers in `src/test/resources/catalog` are recorded from the real ones. */
class FindTest {
    private fun found(name: String) = (searchAnswer(200, answer(name)) as SearchAnswer.Found).books

    @Test fun `a search result carries the edition, not only the work`() {
        val dune = found("search/dune").first()
        assertEquals("Dune", dune.title)
        assertEquals(listOf("Frank Herbert"), dune.authors)
        assertEquals("9780425038918", dune.edition.isbn)
        assertEquals("https://covers.openlibrary.org/b/id/9705237-L.jpg", dune.edition.cover)
        assertEquals("/works/OL893414W", dune.work)
        assertEquals("/books/OL7500941M", dune.source)
        assertTrue("604 is the usual length, not this edition's", dune.edition.rough)
        assertEquals("https://covers.openlibrary.org/b/id/9705237-M.jpg", thumbnail(dune.edition.cover!!))
    }

    @Test fun `an ISBN finds the German edition with its own title and cover, and the record its exact length`() {
        val book = found("isbn/9783453317178").first()
        assertEquals("Der Wüstenplanet", book.title)
        assertEquals("https://covers.openlibrary.org/b/id/15247677-L.jpg", book.edition.cover)
        val exact = book.with(editionDetails(answer("edition/9783453317178")))
        assertEquals(800, exact.edition.length)
        assertFalse(exact.edition.rough)
    }

    @Test fun `bot tags stay out of the subjects`() {
        val subjects = found("isbn/9783453317178").first().subjects
        assertTrue("$subjects", subjects.isNotEmpty() && subjects.size <= 6)
        assertTrue("$subjects", subjects.none { ':' in it || "award" in it.lowercase() || "bestseller" in it.lowercase() })
        assertEquals(listOf("Science fiction", "Ecology"), cleanSubjects(listOf("Fiction, science fiction, general", "Science fiction", "nyt:mass-market=2021", "Ecology.", "Large type books")))
    }

    @Test fun `a description is text, whichever of its forms the record has`() {
        assertTrue(editionDetails(answer("edition/9780735211292")).description!!.startsWith("Learn how to make time"))
        val dune = workRecord(answer("record/works-OL893414W"))
        assertTrue(dune.description!!.startsWith("Set on the desert planet Arrakis"))
        assertFalse(dune.description!!, "\r" in dune.description!! || "----" in dune.description!!)
        assertEquals("Short [really].", workRecord("""{"description": "Short [really].\n\n----------\nAlso in: x"}""").description)
        assertEquals("/works/OL1W", workRecord("""{"type":{"key":"/type/redirect"},"location":"/works/OL1W"}""").movedTo)
    }

    @Test fun `nonsense in the catalogue costs a field, not the book`() {
        val body = """{"docs":[{"title":"A","author_name":"not a list","cover_i":-1,"number_of_pages_median":"many","editions":{"docs":[]}},{"no":"title"},7,
            {"title":"B","number_of_pages_median":9999999,"first_publish_year":"1990"}]}"""
        val books = (searchAnswer(200, body) as SearchAnswer.Found).books
        assertEquals(listOf("A", "B"), books.map { it.title })
        assertTrue(books.all { it.edition.cover == null && it.edition.length == null && it.authors.isEmpty() })
    }

    @Test fun `no network, an error and an empty answer are told apart`() {
        assertEquals(SearchAnswer.Offline, searchAnswer(0, null))
        assertEquals(SearchAnswer.Failed, searchAnswer(503, "<html>"))
        assertEquals(SearchAnswer.Failed, searchAnswer(200, "<html>"))
        assertEquals(SearchAnswer.Found(emptyList()), searchAnswer(200, answer("isbn/9783446276239")))
    }

    @Test fun `only a record's own address is ever asked for`() {
        assertTrue(isRecord("/works/OL893414W"))
        for (key in listOf("/works/../admin", "https://example.org", "/authors/OL1A", "/books/OL1M?x=1")) assertFalse(key, isRecord(key))
    }

    @Test fun `an audiobook's record does not lend its print pages as minutes`() {
        assertEquals(Details(audio = true), editionDetails("""{"physical_format":"Audio CD","number_of_pages":320}"""))
    }

    @Test fun `the covers of a work's editions come once each`() {
        val covers = editionCovers(answer("record/works-OL893414W-editions"))
        assertTrue("${covers.size}", covers.size in 3..24)
        assertEquals(covers.distinct(), covers)
    }

    @Test fun `a German manga scan keeps the series title and the volume's own details`() {
        val isbn = "9783755501763"
        val book = (dnbAnswer(200, answer("dnb/$isbn"), isbn) as LookupAnswer.Found).book
        assertEquals("Homunculus 1", book.title)
        assertEquals(listOf("Hideo Yamamoto"), book.authors)
        assertEquals("Egmont Manga", book.edition.publisher)
        assertEquals(322, book.edition.length)
        assertEquals("2023", book.edition.published)
        assertEquals("ger", book.edition.language)
        assertEquals(isbn, book.edition.isbn)
    }

    @Test fun `another volume counts both numbered and unnumbered pages`() {
        val isbn = "9783755501770"
        val book = (dnbAnswer(200, answer("dnb/$isbn"), isbn) as LookupAnswer.Found).book
        assertEquals("Homunculus 2", book.title)
        assertEquals(344, book.edition.length)
    }

    @Test fun `the German National Library knows what Open Library does not`() {
        val maman = (dnbAnswer(200, answer("dnb/9783446276239"), "9783446276239") as LookupAnswer.Found).book
        assertEquals("Maman" to listOf("Sylvie Schenk"), maman.title to maman.authors)
        assertEquals(172, maman.edition.length)
        assertEquals("Hanser", maman.edition.publisher)
        assertEquals("9783446276239", maman.edition.isbn)
        // The translator is also in the record.
        val ravera = (dnbAnswer(200, answer("dnb/9783498002947"), "9783498002947") as LookupAnswer.Found).book
        assertEquals("Sprich mit mir" to listOf("Lidia Ravera"), ravera.title to ravera.authors)
        assertEquals(LookupAnswer.Unknown, dnbAnswer(200, "<searchRetrieveResponse><numberOfRecords>0</numberOfRecords></searchRetrieveResponse>", "x"))
        assertEquals(LookupAnswer.Offline, dnbAnswer(0, null, "x"))
        assertEquals(LookupAnswer.Failed, dnbAnswer(500, null, "x"))
    }

    @Test fun `publisher fallback is limited to the exact ISBN`() {
        val edition = publisherEdition("9781037420894")
        assertNotNull(edition)
        assertEquals(288, edition?.edition?.length)
        assertEquals("9781037420894", edition?.edition?.isbn)
        // The previous UK paperback and unrelated books must not inherit the revised edition.
        assertNull(publisherEdition("9781035024971"))
        assertNull(publisherEdition("9780735211292"))
    }

    @Test fun `an old answer never shows under new words`() {
        var ids = 0
        fun Search.after(event: SearchEvent) = searchAfter(this, event) { "r${++ids}" }
        val dune = Search().after(SearchEvent.Type("dune")).search.after(SearchEvent.Submit)
        assertEquals(SearchRequest("r1", "dune"), dune.request)
        val oats = dune.search.after(SearchEvent.Type("kafka")).search.after(SearchEvent.Submit)
        assertEquals("r2", oats.request?.id)
        assertEquals(oats.search, oats.search.after(SearchEvent.Answered("r1", SearchAnswer.Offline)).search)
        assertEquals(Results.Offline, oats.search.after(SearchEvent.Answered("r2", SearchAnswer.Offline)).search.results)
        // Offline can be tried again with the same words; a search that runs cannot be doubled.
        assertNull(oats.search.after(SearchEvent.Submit).request)
        assertNull(Search("a").after(SearchEvent.Submit).request)
        assertEquals(Search(), oats.search.after(SearchEvent.Type("")).search)
    }

    @Test fun `the pile keeps each book once, newest on top`() {
        val book = Candidate("Dune")
        val pile = scanned(scanned(scanned(emptyList(), "1", null), "2", null), "1", null)
        assertEquals(listOf("1", "2"), pile.map { it.isbn })
        val found = answered(pile, "1", LookupAnswer.Found(book))
        assertEquals(PileItem("1", PileStatus.FOUND, book), found.first())
        assertSame("nobody waits any more", found, answered(found, "1", LookupAnswer.Unknown))
        assertEquals("scanned again, known already", PileStatus.FOUND, scanned(found, "1", null).first().status)
        assertEquals(PileStatus.OWNED, scanned(found, "1", book).first().status)
        assertEquals("after an unknown one, a new try", PileStatus.LOOKING, scanned(answered(pile, "2", LookupAnswer.Unknown), "2", null).first().status)
    }

    @Test fun `a cover photo searches for its title and author, not its praise`() {
        val lines = listOf(
            PhotoLine("THE NEW YORK TIMES BESTSELLER", 60, 10), PhotoLine("Atomic", 210, 200), PhotoLine("Habits", 205, 420),
            PhotoLine("Tiny Changes, Remarkable Results", 40, 640), PhotoLine("James Clear", 95, 900), PhotoLine("|| —", 300, 0),
        )
        assertEquals("Atomic Habits James Clear", coverQuery(lines))
        assertEquals("", coverQuery(emptyList()))
    }

    @Test fun `a photographed passage is one text with its words whole`() {
        fun lines(vararg text: String) = text.mapIndexed { i, one -> PhotoLine(one, 20, i * 30) }
        assertEquals("It is good to have an end to journey toward.", quoteText(lines("It is good to have an end to jour-", "ney toward.")))
        assertEquals("Le- Guin wrote it", quoteText(lines("Le-", "Guin wrote it")))
        assertEquals("", quoteText(emptyList()))
    }

    @Test fun `format is only audio when the record says so`() = assertEquals(Format.PAPER, found("search/dune").first().edition.format)
}
