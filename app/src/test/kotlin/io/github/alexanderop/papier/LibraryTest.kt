package io.github.alexanderop.papier

import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.core.Collection
import io.github.alexanderop.papier.feature.awards.medals
import io.github.alexanderop.papier.feature.home.*
import io.github.alexanderop.papier.feature.journal.*
import io.github.alexanderop.papier.feature.library.*
import io.github.alexanderop.papier.feature.stats.*
import org.junit.Assert.*
import org.junit.Test

class LibraryTest {
    private val books = fixture().books

    @Test fun `search ignores accents, case and order`() {
        val book = aBook(title = "Der Wüstenplanet").copy(edition = Edition(isbn = "9783453317178"))
        for (query in listOf("wusten", "HERBERT wüsten", "978-3-453-31717-8", " ")) assertTrue(query, matches(book, query))
        assertFalse(matches(book, "wusten kafka"))
        assertTrue(matches(aBook(title = "Große Straße"), "grosse strasse"))
    }

    @Test fun `titles sort without their article, authors by family name, gaps last`() {
        assertEquals(listOf("hobbit", "process", "arbre", "them", "a"), listOf("The Hobbit", "Der Process", "L'arbre", "Them", "A").map(::titleKey))
        val sorted = visible(listOf(aBook("1", author = "Ursula K. Le Guin"), aBook("2", author = ""), aBook("3", author = "Isaac Asimov")).map { if (it.id == "2") it.copy(authors = emptyList()) else it }, LibraryView(sort = Sort.AUTHOR))
        assertEquals(listOf("3", "1", "2"), sorted.map { it.id })
        assertEquals("hail", visible(books, LibraryView()).first().id)
        assertNotNull(visible(books, LibraryView(sort = Sort.LENGTH)).first { it.id == "verwandlung" })
    }

    @Test fun `a shelf, a collection and a query narrow together`() {
        assertEquals(setOf("hail", "pragmatic"), visible(books, LibraryView(shelf = Shelf.READING)).map { it.id }.toSet())
        assertEquals(listOf("empire"), visible(books, LibraryView(shelf = Shelf.PAUSED, collection = "c-space", query = "memory")).map { it.id })
    }

    @Test fun `an edit leaves what was not touched exactly as it was`() {
        val book = aBook().copy(authors = listOf("Strunk, Jr., William"), subjects = listOf("a, b"), edition = Edition(length = 604, rough = true))
        assertEquals(book, edited(book, draftOf(book)))
        val shorter = edited(book, draftOf(book).let { it.copy(edition = it.edition.copy(length = 500)) })
        assertFalse("a typed length is the exact one", shorter.edition.rough)
        assertEquals(listOf("A", "B C"), edited(book, draftOf(book).copy(authors = " A ;  B C, ,A")).authors)
        assertEquals("a draft with a problem changes nothing", book, edited(book, draftOf(book).copy(isbn = "123")))
    }

    @Test fun `the same book is found by ISBN or by title and author`() {
        val dune = aBook().copy(edition = Edition(isbn = "9780441172719"))
        assertEquals(dune, owned(listOf(dune), "9780441172719", "Another title", emptyList()))
        assertEquals(dune, owned(listOf(dune), null, "DUNE", listOf("Frank Herbert")))
        assertNull(owned(listOf(dune), null, "Dune", listOf("Somebody Else")))
    }

    @Test fun `authors are suggested for what the reader loved`() {
        assertEquals("Kazuo Ishiguro", lovedAuthors(books).first())
        assertFalse("three and a half stars are no love", "Franz Kafka" in lovedAuthors(books))
        assertTrue(lovedAuthors(emptyList()).isEmpty())
    }

    @Test fun `a collection's name is taken once`() {
        val one = listOf(Collection("1", "Space"))
        assertSame(one, withCollection(one, "2", " space "))
        assertSame(one, withCollection(one, "2", "  "))
        assertEquals(2, withCollection(one, "2", "Sea").size)
    }

    // ---- statistics

    @Test fun `a year counts what was finished and read in it`() {
        val stats = statsOf(books, 2026)
        assertEquals(setOf("piranesi", "tomorrow", "klara", "never", "remains", "exhalation", "stoner"), stats.finished.map { it.book.id }.toSet())
        assertEquals(stats.finished.size, stats.bars.sumOf { it.books })
        assertEquals(stats.pages, stats.bars.sumOf { it.pages })
        assertEquals("Kazuo Ishiguro", stats.authors.first().name)
        assertEquals(3, stats.authors.first().count)
        assertEquals("tomorrow", stats.longest?.book?.id)
        assertEquals(stats.finished.size, stats.ratings.sum())
    }

    @Test fun `a book without dates counts for all years and for no single one`() {
        assertTrue(statsOf(books, null).finished.any { it.book.id == "verwandlung" })
        assertTrue(years(books, TODAY).none { year -> statsOf(books, year).finished.any { it.book.id == "verwandlung" } })
        assertEquals("read twice", 2, statsOf(books, null).finished.count { it.book.id == "stoner" })
    }

    @Test fun `a book ticked off in one tap adds its pages to the year but no record day`() {
        val book = aBook(length = 900).copy(readings = listOf(Reading("r", ended = TODAY, outcome = Outcome.FINISHED, length = 900)))
        val stats = statsOf(listOf(book), 2026)
        assertEquals(900, stats.pages)
        assertEquals(0, stats.activeDays)
        assertFalse(medals(listOf(book)).first { it.id == "sprint" }.earned)
        assertTrue(medals(listOf(book)).first { it.id == "brick" }.earned)
    }

    @Test fun `the length a book had when it was read stays`() {
        val book = aBook(length = 500).copy(readings = listOf(Reading("r", ended = TODAY, outcome = Outcome.FINISHED, length = 300)))
        assertEquals(300, statsOf(listOf(book), 2026).pages)
    }

    @Test fun `the year's goal knows an even pace`() {
        val done = List(3) { aBook("$it").copy(readings = listOf(Reading("r$it", ended = "2026-02-0${it + 1}", outcome = Outcome.FINISHED))) }
        assertEquals("1 book ahead", yearProgress(done, 12, "2026-03-15")?.text)
        assertEquals("Right on pace", yearProgress(done, 12, "2026-04-15")?.text)
        assertEquals("7 books behind", yearProgress(done, 12, TODAY)?.text)
        assertEquals("Goal reached", yearProgress(done, 3, TODAY)?.text)
        assertNull(yearProgress(done, null, TODAY))
    }

    @Test fun `the calendar has each day of the year once, up to today`() {
        val squares = calendar(books, 2026, TODAY).flatten().filterNotNull()
        assertEquals("2026-01-01" to TODAY, squares.first().day to squares.last().day)
        assertEquals(squares.size, squares.map { it.day }.toSet().size)
        assertEquals(statsOf(books, 2026).activeDays, squares.count { it.level > 0 })
        assertEquals(365, calendar(books, 2025, TODAY).flatten().count { it != null })
        assertTrue(calendar(emptyList(), 2026, TODAY).flatten().filterNotNull().all { it.level == 0 })
    }

    @Test fun `the recap tells the year and keeps the notes private`() {
        val text = recapText(statsOf(books, 2026))
        assertTrue(text, text.startsWith("My 2026 in books") && "7 books finished" in text && "Piranesi by Susanna Clarke, 5 of 5 stars" in text)
        assertFalse(text, "kindest place" in text || "tides" in text)
    }

    // ---- today and journal

    @Test fun `cards of one size share a row and a lone one gets the room`() {
        fun card(kind: CardKind, size: CardSize) = TodayCard(kind, size)
        val cards = listOf(card(CardKind.READING, CardSize.FULL), card(CardKind.GOAL, CardSize.MEDIUM), card(CardKind.STREAK, CardSize.MEDIUM), card(CardKind.WEEK, CardSize.MEDIUM), card(CardKind.YEAR, CardSize.SIMPLE), card(CardKind.NEXT, CardSize.SIMPLE))
        assertEquals(listOf(1 to CardSize.FULL, 2 to CardSize.MEDIUM, 1 to CardSize.FULL, 2 to CardSize.MEDIUM), rowsOf(cards).map { it.cards.size to it.size })
        assertTrue("one column", rowsOf(cards, 1).all { it.cards.size == 1 && it.size == CardSize.FULL })
        assertEquals(cards.map { it.kind }, rowsOf(cards, 2).flatMap { it.cards })
        assertSame(cards, moved(cards, CardKind.READING, -1))
        assertEquals(CardKind.GOAL, moved(cards, CardKind.READING, 1).first().kind)
    }

    @Test fun `the quote of the day stays all day`() {
        assertEquals(quoteOfTheDay(books, TODAY), quoteOfTheDay(books.reversed(), TODAY))
        assertEquals(NoteKind.QUOTE, quoteOfTheDay(books, TODAY)?.note?.kind)
        assertNull(quoteOfTheDay(emptyList(), TODAY))
        assertTrue((0L..20).map { quoteOfTheDay(books, plusDays(TODAY, it))?.note?.id }.toSet().size == 2)
    }

    @Test fun `notes are found by their text and their book`() {
        assertEquals(1, notes(books, "tides winter", null).size)
        assertEquals(2, notes(books, "piranesi", null).size)
        assertEquals(1, notes(books, "piranesi", NoteKind.QUOTE).size)
    }

    @Test fun `the end of a book stands above the pages that led to it`() {
        val (day, events) = timeline(books.filter { it.id == "piranesi" }).first()
        assertEquals("2026-11-03", day)
        assertTrue(events.first() is Event.Ended && events.last() is Event.Read)
    }
}
