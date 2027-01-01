package io.github.alexanderop.papier.screens

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.github.alexanderop.papier.app.elm.Msg
import io.github.alexanderop.papier.app.elm.Page
import io.github.alexanderop.papier.app.elm.ScanFailure
import io.github.alexanderop.papier.app.elm.Sheet
import io.github.alexanderop.papier.app.runtime.Papier
import io.github.alexanderop.papier.core.NoteKind
import io.github.alexanderop.papier.core.Shelf
import io.github.alexanderop.papier.core.current
import io.github.alexanderop.papier.core.shelf
import io.github.alexanderop.papier.feature.reading.position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** From an empty app to a finished book, and the ways off that path. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FlowsScreenTest {
    @get:Rule val app = AppRule()
    private val screen get() = app.screen
    private fun send(msg: Msg) { screen.runOnUiThread { Papier.dispatch(msg) }; screen.waitForIdle() }
    private fun field(label: String, text: String) { screen.onNodeWithText(label).performTextClearance(); screen.onNodeWithText(label).performTextInput(text); screen.waitForIdle() }

    @Test @Fixture("reader") fun `the adaptive plan and yearly bookshelf are visible from Today and Stats`() {
        screen.has("Reading plan")
        screen.has(Regex("""Today: \d+ .* left|Today's reading done|Week goal reached|Year goal reached"""))
        screen.tab("Stats")
        screen.has("2026 bookshelf")
        screen.has(Regex("""\d+ of \d+ books"""))
        screen.tap("2027")
        screen.has("2027 bookshelf", "0 of 12 books", "Empty bookshelf slot")
        screen.tap("Show all 12 slots")
        screen.has("Show less")
    }

    @Test fun `a missing page count can be supplied while logging and survives restart`() {
        screen.tap("Search by title")
        screen.tap("Write it down yourself")
        field("Title", "Maman")
        screen.tap("Add to library")
        screen.tap("Start reading")
        screen.tap("Log progress")
        screen.tap(Regex("page reached 0"))
        screen.type("50")
        screen.done()
        field("Total pages (optional)", "200")
        screen.has("25% of 200 pages")
        screen.tap("Save progress")
        app.restart()
        screen.has(Regex("Page 50 of 200 · 25%.*"))
    }

    @Test fun `scan one volume, catch up on a series and continue from the library`() {
        app.answers("isbn/9783755501763", "dnb/9783755501763", "series/129957730X")
        app.camera { it(Msg.Find.Scanned("9783755501763")) }
        screen.tap("Search by title")
        screen.tap("Scan a barcode")
        screen.await("Homunculus 1")
        screen.tap("Track entire series")
        screen.await("Track 10 volumes")
        repeat(4) { screen.tap("Increase read through volume") }
        screen.tap("Track 10 volumes")
        screen.has("4 of 10 finished · 40%")
        screen.tap("Not owned")
        screen.has("Not owned · 9")
        screen.back()
        screen.has("4 of 10 read")
        app.restart()
        screen.tab("Library")
        screen.tap("Homunculus")
        screen.tap("Continue · Homunculus 5")
        screen.has("Homunculus 5", "Log progress")
        screen.back()
        screen.tap("Update series")
        screen.await("Mark all as read")
        screen.tap("Mark all as read")
        screen.tap("Save progress")
        screen.has("10 of 10 finished · 100%")
        assertEquals(10, persistedState().books.size)
    }

    @Test fun `scan a publisher-confirmed edition missing from both catalogues`() {
        val isbn = "9781037420894"
        app.answers("isbn/$isbn", "dnb/$isbn")
        app.camera { it(Msg.Find.Scanned(isbn)) }
        screen.tap("Search by title")
        screen.tap("Scan a barcode")
        screen.await("Think Faster, Talk Smarter")
        screen.tap("Start reading")
        screen.has("Log progress")
        app.restart()
        val book = persistedState().books.single()
        assertEquals("Think Faster, Talk Smarter", book.title)
        assertEquals(listOf("Matt Abrahams"), book.authors)
        assertEquals(isbn, book.edition.isbn)
        assertEquals(288, book.edition.length)
        assertTrue(!book.edition.rough)
        assertEquals(Shelf.READING, book.shelf)
    }

    @Test fun `search, start, log, finish and rate a book, and find it after a restart`() {
        app.answers("search/dune", "record/books-OL7500941M", "record/works-OL893414W")
        screen.has("What are you reading?")
        screen.tap("Search by title")
        screen.type("dune")
        screen.tap("Search")
        screen.await("Dune Messiah")
        screen.tap("Dune")
        screen.has("Is this the one?", "Want to read", "Already read")
        screen.tap("Start reading")
        screen.has("Log progress", "Reading")
        screen.tap("Log progress")
        screen.tap(Regex("page reached 0"))
        screen.type("50")
        screen.done()
        screen.tap("Save progress")
        screen.has(Regex("Page 50 of \\d+ · \\d+%.*"))
        screen.tap("Finish")
        screen.tap("Rate 4 of 5")
        screen.has("4 of 5 stars")
        screen.tap("Finish book")
        screen.has("Finished", "Read it again")
        app.restart()
        val book = persistedState().books.single()
        assertEquals(Shelf.FINISHED to 8, book.shelf to book.readings.single().rating)
        assertTrue(book.description!!.isNotBlank())
        screen.back()
        screen.back()
        screen.tab("Stats")
        screen.has("1 book finished", "Medals: 2 of 14")
    }

    @Test fun `an ISBN Open Library does not know comes from the German National Library`() {
        app.answers("isbn/9783446276239", "dnb/9783446276239")
        screen.tap("Search by title")
        screen.tap("Type the ISBN")
        field("ISBN, 10 or 13 digits", "978-3-446-27623-9")
        screen.tap("Look up")
        screen.await("Maman")
        screen.has("Sylvie Schenk", "Hanser")
        screen.tap("Want to read")
        assertEquals("Maman", persistedState().books.single().title)
    }

    @Test fun `without a network the ISBN is kept and the book can be written down`() {
        screen.tap("Search by title")
        screen.tap("Type the ISBN")
        field("ISBN, 10 or 13 digits", "9783446276239")
        screen.tap("Look up")
        screen.await("No connection. Check it and try again.")
        screen.tap("Close")
        screen.tap("Write it down yourself")
        screen.tap("Add to library")
        screen.has("Give the book a title")
        field("Title", "Maman")
        screen.tap("Add to library")
        screen.has("Start reading")
        assertEquals("Maman", persistedState().books.single().title)
    }

    @Test fun `a scanner that is missing leads to typing`() {
        screen.tap("Scan a book")
        screen.has("Find by ISBN", "This phone has no barcode scanner. The ISBN is printed above the barcode.")
        screen.tap("Close")
        screen.has("What are you reading?")
    }

    @Test fun `a shelf is scanned book after book and added together`() {
        app.answers("isbn/9780735211292", "edition/9780735211292", "isbn/9783453317178", "edition/9783453317178", "record/works-OL893414W")
        val shelf = ArrayDeque(listOf("9780735211292", "9783453317178", "4006381333931", "9783551551672"))
        var opened = 0
        app.camera { send -> opened++; send(shelf.removeFirstOrNull()?.let(Msg.Find::Scanned) ?: Msg.Find.ScanFailed(ScanFailure.CANCELLED)) }
        screen.tap("Scan a whole shelf")
        screen.later(5)
        assertEquals("the camera opens again by itself until it is closed", 5, opened)
        screen.await("Der Wüstenplanet")
        screen.await("Atomic Habits")
        screen.await("No connection yet")
        screen.tap("Add 2 books to Want to read")
        assertEquals(setOf("Der Wüstenplanet", "Atomic Habits"), persistedState().books.map { it.title }.toSet())
        assertEquals("the one without an answer waits", listOf("9783551551672"), persistedState().pile.map { it.isbn })
        screen.has("Look up the missing ones again")
        app.answers("isbn/9783551551672", "edition/9783551551672")
        screen.tap("Look up the missing ones again")
        screen.await(Regex("Harry Potter.*"))
    }

    @Test @Fixture("reader") fun `a session runs, survives a restart and is logged with its minutes`() {
        screen.tap("Start session")
        screen.has("Reading session", "0:00")
        screen.later(75)
        screen.has("1:15")
        app.restart()
        screen.tap("1:15 · Open session")
        screen.tap("Pause")
        screen.later(60)
        screen.has("1:15", "Continue")
        screen.tap("Continue")
        screen.later(120)
        screen.tap("Done reading")
        screen.has("Log progress", "minutes read 3")
        screen.tap("Save progress")
        assertNull(persistedState().session)
        assertEquals(195, persistedState().books.first { it.id == "hail" }.current!!.entries.last().seconds)
        screen.has("Today")
    }

    @Test @Fixture("reader") fun `an entry is corrected and deleted, with a way back`() {
        send(Msg.Nav.Open(Page.BookPage("pragmatic")))
        val before = persistedState()
        screen.tap(Regex("Page 96"))
        screen.has("Correct the entry")
        screen.tap("Delete entry")
        screen.tap("Tap again to delete")
        screen.gone("Page 96")
        screen.tap("Undo")
        screen.has("Page 96")
        assertEquals(before, persistedState())
    }

    @Test @Fixture("reader") fun `the last page asks for stars`() {
        screen.tap("Log progress")
        screen.tap("I finished it")
        screen.has("100% of 496 pages")
        screen.tap("Save progress")
        screen.has("Finished it", "Not rated. Tap a star twice for a half")
        screen.tap("Rate 5 of 5")
        screen.tap("Rate 5 of 5")
        screen.has("4.5 of 5 stars")
        screen.tap("Finish book")
        assertEquals(9, persistedState().books.first { it.id == "hail" }.readings.single().rating)
    }

    @Test @Fixture("reader") fun `a quote is kept from Journal, found again and changed`() {
        screen.tab("Journal")
        screen.tap("Add quote")
        field("The passage", "Fist my bump.")
        field("Page (optional)", "300")
        screen.tap("Save quote")
        screen.has("“Fist my bump.”", "Project Hail Mary · Page 300")
        field("Search quotes and notes", "bump")
        screen.gone("“The Beauty of the House is immeasurable; its Kindness infinite.”")
        screen.tap("“Fist my bump.”")
        screen.tap("Note")
        screen.tap("Save note")
        assertEquals(NoteKind.NOTE, persistedState().books.first { it.id == "hail" }.notes.single().kind)
    }

    @Test @Fixture("reader") fun `the library filters, sorts and searches`() {
        screen.tab("Library")
        screen.has("15 books")
        screen.tap(Regex("Want to read · 3"))
        screen.has("3 books", "The Dispossessed")
        screen.gone("Piranesi")
        screen.tap(Regex("All · 15"))
        field("Search your library", "ishiguro")
        screen.has("3 books", "Klara and the Sun")
        screen.tap("Clear search")
        screen.tap("Sort: Recent")
        screen.tap("Title")
        screen.has("Sort: Title")
        screen.tap("Circe")
        screen.has("Did not finish", "Madeline Miller")
        screen.back()
        screen.has("Sort: Title")
    }

    @Test fun `classify manga from the edit screen and filter without changing its reading`() {
        screen.tap("Search by title")
        screen.tap("Write it down yourself")
        field("Title", "A Manga Volume")
        screen.tap("Manga")
        screen.find("Manga").assertIsSelected()
        screen.tap("Pages")
        field("Pages", "200")
        screen.tap("Subjects, separated by commas")
        field("Subjects, separated by commas", "Fantasy")
        screen.tap("Add to library")
        screen.tap("Start reading")
        screen.tap("Finish")
        screen.tap("Finish book")
        val saved = persistedState().books.single()
        assertEquals(io.github.alexanderop.papier.core.BookKind.MANGA, saved.kind)
        screen.back()
        screen.back()
        screen.tab("Stats")
        screen.has("0 books finished", "1 manga volume · 0 comics finished")
        screen.tab("Library")
        screen.tap("Manga · 1")
        screen.has("1 manga volume", "A Manga Volume")
        screen.tap("Books · 0")
        screen.has("No book here")
        screen.tap("Show all books")
        screen.tap("Filters")
        screen.tap("E-book")
        screen.tap("Done")
        screen.has("No book here")
        screen.tap("Filters (1)")
        screen.tap("Clear filters")
        screen.tap("Fantasy")
        screen.tap("Done")
        screen.has("A Manga Volume")
        screen.tap("A Manga Volume")
        screen.tap("More options")
        screen.tap("Edit book")
        screen.find("Manga").assertIsSelected()
        screen.tap("Book")
        screen.find("Book").assertIsSelected()
        // The finish Undo is still visible; saving must be possible immediately.
        screen.has("Finished “A Manga Volume”")
        screen.tap("Save book")
        screen.has("Read it again")
        assertEquals(saved.readings, persistedState().books.single().readings)
        assertEquals(io.github.alexanderop.papier.core.BookKind.BOOK, persistedState().books.single().kind)
        screen.back()
        screen.tab("Stats")
        screen.has("1 book finished")
    }

    @Test @Fixture("reader") fun `a book joins a new collection and is deleted with a way back`() {
        send(Msg.Nav.Open(Page.BookPage("circe")))
        screen.tap("More options")
        screen.tap("Collections")
        field("New collection", "Myths")
        screen.tap("Create and add")
        screen.tap("Close")
        screen.has("Myths")
        screen.tap("More options")
        screen.tap("Delete book")
        assertEquals(14, persistedState().books.size)
        screen.tap("Undo")
        assertEquals(15, persistedState().books.size)
    }

    @Test @Fixture("reader") fun `Today's cards are resized, removed and brought back`() {
        screen.tap("Edit cards")
        screen.tap("Streak: Simple")
        screen.tap("Remove A quote")
        screen.has("Add A quote")
        screen.tap("Move This week up")
        screen.back()
        screen.gone("A quote")
        assertEquals(io.github.alexanderop.papier.feature.home.DEFAULT_CARDS.filterNot { it.kind == io.github.alexanderop.papier.feature.home.CardKind.QUOTE }.size, persistedState().today.size)
        assertTrue(persistedState().today.any { it.kind == io.github.alexanderop.papier.feature.home.CardKind.DAILY_REVIEW })
        screen.tap("Edit cards")
        screen.tap("Back to the standard cards")
        assertEquals(io.github.alexanderop.papier.feature.home.DEFAULT_CARDS, persistedState().today)
    }

    @Test @Fixture("reader") fun `leaving a changed form asks, an unchanged one does not`() {
        send(Msg.Nav.Open(Page.Edit("circe")))
        screen.back()
        send(Msg.Nav.Open(Page.Edit("circe")))
        field("Publisher", "Bloomsbury")
        screen.back()
        screen.has("Discard your changes?")
        screen.tap("Keep editing")
        screen.tap("Save book")
        assertEquals("Bloomsbury", persistedState().books.first { it.id == "circe" }.edition.publisher)
    }

    /** A control shows a rounded value, and a form that writes back what it shows loses the rest. */
    @Test @Fixture("reader") fun `a form saved untouched changes nothing`() {
        val book = persistedState().books.first { it.id == "piranesi" }
        val reading = book.readings.single()
        val forms = listOf(
            Msg.Nav.Open(Page.Edit("piranesi")) to "Save book",
            Msg.Nav.Show(Sheet.EditReading("piranesi", reading.id)) to "Save",
            Msg.Nav.Show(Sheet.WriteNote("piranesi", book.notes.first().id, book.notes.first().kind)) to "Save quote",
        ) + reading.entries.map { Msg.Nav.Show(Sheet.Log("piranesi", it.id)) to "Save changes" }
        val before = persistedState()
        for ((open, save) in forms) {
            send(open)
            screen.tap(save)
            assertEquals("$open", before, persistedState())
        }
        assertEquals(318, position(before.books.first { it.id == "hail" }.current!!))
    }

    @Test @Fixture("reader") fun `goals and the colour are set in Settings`() {
        screen.tap("Settings")
        screen.tap("Minutes")
        screen.tap("Increase daily goal")
        screen.tap("Mint")
        screen.tap("Yearly goal")
        with(persistedState()) {
            assertEquals(30, goals.daily)
            assertNull(goals.yearly)
            assertEquals("Mint", settings.accent.label)
        }
        screen.back()
        screen.has("8 min to go")
    }
}
