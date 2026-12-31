package io.github.alexanderop.papier

import io.github.alexanderop.papier.app.elm.*
import io.github.alexanderop.papier.app.state.AppState
import io.github.alexanderop.papier.app.state.Loaded
import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.feature.find.*
import io.github.alexanderop.papier.feature.library.BookDraft
import io.github.alexanderop.papier.feature.library.draftOf
import io.github.alexanderop.papier.feature.reading.Session
import io.github.alexanderop.papier.feature.reading.position
import io.github.alexanderop.papier.feature.reading.steps
import org.junit.Assert.*
import org.junit.Test

class UpdateTest {
    private val dune = Candidate("Dune", listOf("Frank Herbert"), Edition(isbn = "9780441172719", length = 604, rough = true, cover = coverById(7)), work = "/works/OL1W", source = "/books/OL2M")
    private fun reading(length: Int? = 300) = stepOf(AppState(books = listOf(aBook(length = length)))).send(Msg.Reading.Start("b"))
    private fun Step.log(page: Int, day: String = TODAY, seconds: Int = 0, now: Long = NOW) = send(Msg.Reading.Log("b", page, day, seconds), now)

    // ---- adding

    @Test fun `a book is added once, from whichever side it comes`() {
        val added = stepOf().send(Msg.Nav.Open(Page.Add)).send(Msg.Books.Add(dune, Shelf.WANT))
        assertEquals(Shelf.WANT, added.state.books.single().shelf)
        assertTrue(Cmd.Save(added.state) in added.cmds)
        val again = added.send(Msg.Books.Add(dune.copy(edition = Edition()), Shelf.READING))
        assertEquals(1, again.state.books.size)
        assertEquals(Page.BookPage(added.state.books.single().id), again.model.nav.page)
        assertEquals("the snackbar leads to the book", Page.BookPage(added.state.books.single().id), added.act().model.nav.page)
    }

    @Test fun `already read asks for dates and stars, and closing keeps the book without them`() {
        val added = stepOf().send(Msg.Books.Add(dune, Shelf.FINISHED))
        val book = added.state.books.single()
        assertEquals(Sheet.EditReading(book.id, book.readings.single().id), added.model.nav.sheet)
        val closed = added.send(Msg.Nav.CloseSheet)
        assertEquals(Shelf.FINISHED, closed.state.books.single().shelf)
        assertNull(closed.state.books.single().readings.single().ended)
    }

    @Test fun `details that come late still reach the book on its shelf`() {
        val step = stepOf().send(Msg.Find.Choose(dune))
        assertTrue(Cmd.FetchDetails("/books/OL2M", "/works/OL1W") in step.cmds)
        val details = Msg.Find.Detailed("/books/OL2M", "/works/OL1W", Details(length = 612, description = "Sand."))
        assertEquals(612, (step.send(details).model.nav.sheet as Sheet.Preview).book.edition.length)
        val book = step.send(Msg.Books.Add(dune, Shelf.WANT)).send(details).state.books.single()
        assertEquals(Triple(612, false, "Sand."), Triple(book.edition.length, book.edition.rough, book.description))
        // A length the reader typed is theirs.
        val typed = step.send(Msg.Books.Add(dune, Shelf.WANT)).let { it.send(Msg.Books.Save(it.state.books.single().id, draftOf(it.state.books.single()).let { d -> d.copy(edition = d.edition.copy(length = 600)) })) }
        assertEquals(600, typed.send(details).state.books.single().edition.length)
    }

    // ---- reading

    @Test fun `logging moves the position, and Undo takes it back`() {
        val step = reading().log(40).log(60)
        assertEquals(60, position(step.book("b").current!!))
        assertEquals("Page 60 of 300 · 20%", step.snackbar?.text)
        assertEquals(40, position(step.act().book("b").current!!))
    }

    @Test fun `a total supplied with progress belongs to the edition and undoes with the entry`() {
        val start = reading(null)
        val log = Msg.Reading.Log("b", 50, TODAY, 0, totalPages = 200)
        val saved = start.send(log)
        assertEquals(200, saved.book("b").edition.length)
        assertEquals("Daily goal reached · Page 50 of 200 · 25%", saved.snackbar?.text)
        assertEquals(start.book("b"), saved.act().book("b"))
        assertEquals("Page 100 of 200 · 50%", saved.log(100).snackbar?.text)
        assertIgnored(start, log.copy(totalPages = 49))
        assertIgnored(start, log.copy(totalPages = MAX_LENGTH + 1))
        assertEquals(Sheet.Finish("b"), start.send(log.copy(totalPages = 50)).model.nav.sheet)
    }

    @Test fun `a reader can replace a catalogue estimate while logging`() {
        val added = stepOf().send(Msg.Books.Add(dune, Shelf.READING))
        val book = added.state.books.single()
        val saved = added.send(Msg.Reading.Log(book.id, 50, TODAY, 0, totalPages = 600))
        assertEquals(book.edition.copy(length = 600, rough = false), saved.book(book.id).edition)
        val details = Msg.Find.Detailed("/books/OL2M", "/works/OL1W", Details(length = 612))
        assertEquals(600, saved.send(details).book(book.id).edition.length)
    }

    @Test fun `an Undo that comes after another change is refused, not applied over it`() {
        val first = reading().log(40)
        val undo = first.snackbar!!.onAction!!
        val later = first.log(60).send(undo)
        assertEquals(60, position(later.book("b").current!!))
        assertTrue("Too late" in later.snackbar!!.text)
    }

    @Test fun `reaching the daily goal is said once`() {
        val step = reading().log(25)
        assertEquals("Daily goal reached · Page 25 of 300 · 8%", step.snackbar?.text)
        assertEquals(listOf(Feel.SUCCESS), step.feels)
        assertEquals("Page 30 of 300 · 10%", step.log(30).snackbar?.text)
    }

    @Test fun `the last page opens Finish, and finishing keeps the length of that day`() {
        val step = reading().log(300)
        assertEquals(Sheet.Finish("b"), step.model.nav.sheet)
        assertEquals("closing it leaves the book open", Shelf.READING, step.send(Msg.Nav.CloseSheet).book("b").shelf)
        val done = step.send(Msg.Reading.Finish("b", TODAY, 9, " Good. "))
        with(done.book("b").readings.single()) { assertEquals(listOf<Any?>(Outcome.FINISHED, TODAY, 9, "Good.", 300, 1), listOf(outcome, ended, rating, review, length, entries.size)) }
        assertEquals("b", done.model.celebrating)
        assertNull(done.send(Msg.Nav.Back).model.celebrating)
        assertEquals(Shelf.READING, done.act().book("b").shelf)
    }

    @Test fun `finishing early logs the rest and a completion without entries credits the selected day`() {
        val logged = reading().log(200, YESTERDAY).send(Msg.Reading.Finish("b", TODAY, null, ""))
        assertEquals(listOf(200, 100), steps(logged.book("b").readings.single()).map { it.read })
        val done = reading().send(Msg.Reading.Finish("b", TODAY, null, ""))
        assertTrue(done.book("b").readings.single().entries.isEmpty())
        assertEquals(300, done.model.readToday.pages)
    }

    @Test fun `yesterday can be logged today, tomorrow cannot`() {
        val step = reading().log(80).log(50, YESTERDAY)
        assertEquals(listOf(50, 30), steps(step.book("b").current!!).map { it.read })
        assertEquals("the reading began when its first page was read", YESTERDAY, step.book("b").current!!.started)
        assertIgnored(step, Msg.Reading.Log("b", 90, "2026-11-26", 0))
        assertIgnored(step, Msg.Reading.Log("b", 90, "nonsense", 0))
    }

    @Test fun `positions stay inside the book`() {
        assertEquals(300, position(reading().log(Int.MAX_VALUE).book("b").current!!))
        assertEquals(MAX_LENGTH, position(reading(length = null).log(Int.MAX_VALUE).book("b").current!!))
        assertEquals(0, position(reading().log(-5).book("b").current!!))
    }

    @Test fun `logging a waiting, paused or finished book opens a reading for it`() {
        assertEquals(Shelf.READING, stepOf(AppState(books = listOf(aBook()))).log(10).book("b").shelf)
        assertEquals(Shelf.READING, reading().send(Msg.Reading.Pause("b", true)).log(10).book("b").shelf)
        val again = reading().send(Msg.Reading.Finish("b", TODAY, 8, "")).log(10).book("b")
        assertEquals(2, again.readings.size)
        assertEquals("the first reading keeps its stars", 8, again.readings.first().rating)
    }

    @Test fun `an entry is corrected in the reading it belongs to`() {
        val step = reading().log(100)
        val id = step.book("b").current!!.entries.single().id
        val finished = step.send(Msg.Reading.Finish("b", TODAY, null, "")).send(Msg.Reading.Start("b"))
        val fixed = finished.send(Msg.Reading.Log("b", 120, YESTERDAY, 60, id))
        with(fixed.book("b").readings.first().entries.first { it.id == id }) { assertEquals(Triple(120, YESTERDAY, 60), Triple(position, day, seconds)) }
        assertTrue(fixed.book("b").readings.last().entries.isEmpty())
        assertEquals(100, finished.send(Msg.Reading.DeleteEntry("b", id)).act().book("b").readings.first().entries.first().position)
    }

    // ---- sessions

    @Test fun `a session measures its running time and hands it to the log`() {
        val start = stepOf(AppState(books = listOf(aBook()))).send(Msg.Session.Start("b"))
        assertEquals("starting one starts the book", Shelf.READING, start.book("b").shelf)
        assertEquals(Page.SessionPage, start.model.nav.page)
        assertTrue(start.cmds.any { it is Cmd.ShowSession })
        assertTrue(Sub.SessionClock(NOW) in subscriptions(start.model))
        val paused = start.send(Msg.Session.Pause, NOW + 60_000)
        assertFalse(subscriptions(paused.model).any { it is Sub.SessionClock })
        val stopped = paused.send(Msg.Session.Resume, NOW + 600_000).send(Msg.Session.Stop, NOW + 660_000)
        assertEquals(Sheet.Log("b", seconds = 120), stopped.model.nav.sheet)
        assertNotNull("closing the sheet loses nothing", stopped.send(Msg.Nav.CloseSheet).state.session)
        val logged = stopped.send(Msg.Reading.Log("b", 30, TODAY, 120), NOW + 660_000)
        assertNull(logged.state.session)
        assertTrue(logged.model.nav.pages.isEmpty())
        assertTrue(Cmd.HideSession in logged.cmds)
        assertEquals(120, logged.book("b").current!!.entries.single().seconds)
    }

    @Test fun `only one session runs`() {
        val state = AppState(books = listOf(aBook("a"), aBook("b", title = "Emma")))
        val step = stepOf(state).send(Msg.Session.Start("a")).send(Msg.Nav.Back).send(Msg.Session.Start("b"))
        assertEquals("a", step.state.session?.bookId)
        assertEquals(Page.SessionPage, step.act().model.nav.page)
    }

    @Test fun `logging a book whose session runs takes the session along`() {
        val step = reading().send(Msg.Session.Start("b")).send(Msg.Nav.Show(Sheet.Log("b")), NOW + 90_000)
        assertEquals(Sheet.Log("b", seconds = 90), step.model.nav.sheet)
    }

    @Test fun `a session ends with its book's reading`() {
        val running = reading().send(Msg.Session.Start("b"))
        for (msg in listOf(Msg.Reading.Pause("b", true), Msg.Reading.Abandon("b"), Msg.Reading.Finish("b", TODAY, null, ""), Msg.Books.Delete("b"))) {
            val step = running.send(msg)
            assertNull("$msg", step.state.session)
            assertTrue("$msg", Cmd.HideSession in step.cmds)
        }
    }

    // ---- scanning

    @Test fun `one scan looks the book up and shows it`() {
        val scan = stepOf().send(Msg.Find.Scan(ScanMode.ONE))
        assertEquals(listOf(UiEvent.ScanBarcode), scan.uiEvents)
        val looking = scan.send(Msg.Find.Scanned("9780441172719"))
        assertTrue(Cmd.LookUp("9780441172719") in looking.cmds)
        assertEquals(LookupStatus.LOOKING, (looking.model.nav.sheet as Sheet.Isbn).status)
        assertEquals(Sheet.Preview(dune), looking.send(Msg.Find.Looked("9780441172719", LookupAnswer.Found(dune))).model.nav.sheet)
        assertEquals(LookupStatus.UNKNOWN, (looking.send(Msg.Find.Looked("9780441172719", LookupAnswer.Unknown)).model.nav.sheet as Sheet.Isbn).status)
        assertIgnored(looking.send(Msg.Nav.CloseSheet), Msg.Find.Looked("9780441172719", LookupAnswer.Unknown))
    }

    @Test fun `a grocery barcode is no book and offers another scan`() {
        val step = stepOf().send(Msg.Find.Scan(ScanMode.ONE)).send(Msg.Find.Scanned("4006381333931"))
        assertNull(step.model.nav.sheet)
        assertEquals(ScanMode.ONE, step.act().model.scan)
    }

    @Test fun `a phone without a scanner types the ISBN`() {
        val step = stepOf().send(Msg.Find.Scan(ScanMode.ONE)).send(Msg.Find.ScanFailed(ScanFailure.UNAVAILABLE))
        assertNotNull((step.model.nav.sheet as Sheet.Isbn).hint)
        assertNull(stepOf().send(Msg.Find.Scan(ScanMode.ONE)).send(Msg.Find.ScanFailed(ScanFailure.CANCELLED)).model.nav.sheet)
    }

    @Test fun `a pile scans on by itself until the camera closes, then lands on one shelf`() {
        val own = aBook("own", title = "Atomic Habits").copy(edition = Edition(isbn = "9780735211292"))
        val first = stepOf(AppState(books = listOf(own))).send(Msg.Find.Scan(ScanMode.PILE)).send(Msg.Find.Scanned("9780441172719"))
        assertTrue(Cmd.After(NEXT_SCAN_MILLIS, Msg.Find.ScanNext) in first.cmds)
        assertEquals(listOf(UiEvent.ScanBarcode), first.send(Msg.Find.ScanNext).uiEvents)
        assertFalse("asked once", first.send(Msg.Find.Scanned("9780441172719")).cmds.any { it is Cmd.LookUp })
        val pile = first.send(Msg.Find.Scanned("9780735211292")).send(Msg.Find.Scanned("9783446276239")).send(Msg.Find.Scanned("4006381333931")).send(Msg.Find.ScanFailed(ScanFailure.CANCELLED))
        assertEquals(listOf(PileStatus.LOOKING, PileStatus.OWNED, PileStatus.LOOKING), pile.state.pile.map { it.status })
        assertTrue("the camera stays closed", pile.send(Msg.Find.ScanNext).uiEvents.isEmpty())
        val answered = pile.send(Msg.Find.Looked("9780441172719", LookupAnswer.Found(dune))).send(Msg.Find.Looked("9783446276239", LookupAnswer.Offline))
        val added = answered.send(Msg.Pile.AddAll(Shelf.WANT))
        assertEquals(listOf("own", "Dune"), added.state.books.map { if (it.id == "own") "own" else it.title })
        assertEquals("what is still missing stays", listOf("9783446276239"), added.state.pile.map { it.isbn })
        assertEquals(listOf(Cmd.LookUp("9783446276239")), added.send(Msg.Pile.Retry).cmds.filterIsInstance<Cmd.LookUp>())
    }

    @Test fun `a pile survives the end of the app and asks again`() {
        val state = AppState(pile = listOf(PileItem("9780441172719"), PileItem("9783446276239", PileStatus.FOUND, dune)))
        val (model, cmds) = init(Flags(state, emptySet(), NOW, BERLIN, true))
        assertEquals(listOf(Cmd.LookUp("9780441172719")), cmds.filterIsInstance<Cmd.LookUp>())
        assertEquals(state.pile, model.state.pile)
    }

    // ---- covers

    @Test fun `a cover is asked for once, and again after the app was away`() {
        val added = stepOf().send(Msg.Books.Add(dune, Shelf.WANT))
        val url = coverById(7)
        assertEquals(listOf(url), added.cmds.filterIsInstance<Cmd.FetchCovers>().single().urls)
        assertTrue(added.send(Msg.Nav.Select(Tab.LIBRARY)).cmds.none { it is Cmd.FetchCovers })
        assertTrue(added.send(Msg.App.Background).send(Msg.App.Foreground(true)).cmds.any { it is Cmd.FetchCovers })
        assertTrue(added.send(Msg.App.CoverReady(url)).send(Msg.App.Background).send(Msg.App.Foreground(true)).cmds.none { it is Cmd.FetchCovers })
        assertNull("a picture that does not exist is given up", added.send(Msg.App.CoverMissing(url)).state.books.single().edition.cover)
    }

    @Test fun `results show small covers that are not kept`() {
        val step = stepOf().send(Msg.Find.Type("dune")).send(Msg.Find.Submit)
        val request = step.cmds.filterIsInstance<Cmd.Search>().single().request
        val fetch = step.send(Msg.Find.Searched(request, SearchAnswer.Found(listOf(dune)))).cmds.filterIsInstance<Cmd.FetchCovers>().single()
        assertEquals(listOf("https://covers.openlibrary.org/b/id/7-M.jpg"), fetch.urls)
        assertEquals(fetch.urls.toSet(), fetch.passing)
    }

    @Test fun `a photographed cover is the book's from then on`() {
        val capture = reading().send(Msg.Find.Capture(CaptureFor.Cover("b", ""))).uiEvents.single() as UiEvent.Capture
        val photo = (capture.purpose as CaptureFor.Cover).photo
        assertTrue(photo.isNotEmpty())
        val step = reading().send(Msg.Find.PhotoSaved("b", photo))
        assertEquals("photo:$photo", step.book("b").edition.cover)
        assertTrue("a photo is never fetched", step.cmds.none { it is Cmd.FetchCovers })
    }

    // ---- the rest

    @Test fun `a deleted book comes back where it was`() {
        val step = stepOf(fixture()).send(Msg.Nav.Open(Page.BookPage("piranesi"))).send(Msg.Books.Delete("piranesi"))
        assertNull(step.model.nav.page)
        assertEquals(fixture(), step.act().state)
    }

    @Test fun `a deleted collection comes back with its books`() {
        val step = stepOf(fixture()).send(Msg.Nav.ShowLibrary(io.github.alexanderop.papier.feature.library.LibraryView(collection = "c-space"))).send(Msg.Books.DeleteCollection("c-space"))
        assertNull("the Library does not filter by what is gone", step.model.lenses.library.collection)
        assertEquals(fixture(), step.act().state)
    }

    @Test fun `a new book by hand opens its page, a draft with a problem does not save`() {
        val step = stepOf().send(Msg.Nav.Open(Page.Edit(null)))
        assertIgnored(step, Msg.Books.Save(null, BookDraft(title = " ")))
        assertIgnored(step, Msg.Books.Save(null, BookDraft(title = "A", isbn = "12")))
        val saved = step.send(Msg.Books.Save(null, BookDraft(title = "Zine", authors = "Me")))
        assertEquals(listOf(Page.BookPage(saved.state.books.single().id)), saved.model.nav.pages)
    }

    @Test fun `quotes are kept, changed and deleted`() {
        val step = reading().send(Msg.Nav.Show(Sheet.WriteNote("b"))).send(Msg.Find.TextRead(CaptureFor.Quote, listOf(PhotoLine("Fear is the", 20, 0), PhotoLine("mind-killer.", 20, 30))))
        assertEquals("Fear is the mind-killer.", (step.model.nav.sheet as Sheet.WriteNote).captured)
        val saved = step.send(Msg.Notes.Save("b", null, NoteKind.QUOTE, " Fear is the mind-killer. ", 8))
        val note = saved.book("b").notes.single()
        assertEquals("Fear is the mind-killer.", note.text)
        assertNull(saved.model.nav.sheet)
        assertIgnored(saved, Msg.Notes.Save("b", null, NoteKind.QUOTE, "  ", 8))
        assertEquals(note, saved.send(Msg.Notes.Delete("b", note.id)).act().book("b").notes.single())
    }

    @Test fun `a backup replaces nothing before the yes, and Undo brings the old library back`() {
        val old = reading()
        val asked = old.send(Msg.Data.BackupRead(Loaded.Ok(fixture())))
        assertEquals(old.state, asked.state)
        assertEquals(old.state, asked.send(Msg.Data.Restore(false)).state)
        val restored = asked.send(Msg.Data.Restore(true))
        assertEquals(fixture(), restored.state)
        assertEquals(old.state, restored.act().state)
        assertTrue("newer" in old.send(Msg.Data.BackupRead(Loaded.TooNew(9))).snackbar!!.text)
    }

    @Test fun `back closes the sheet, then the pages, then goes to Today`() {
        var step = reading().send(Msg.Nav.Select(Tab.STATS)).send(Msg.Nav.Open(Page.BookPage("b"))).send(Msg.Nav.Show(Sheet.Log("b")))
        step = step.send(Msg.Nav.Back).also { assertNull(it.model.nav.sheet); assertEquals(1, it.model.nav.pages.size) }
        step = step.send(Msg.Nav.Back).also { assertTrue(it.model.nav.pages.isEmpty()); assertEquals(Tab.STATS, it.model.nav.tab) }
        step = step.send(Msg.Nav.Back).also { assertEquals(Tab.TODAY, it.model.nav.tab) }
        assertFalse(handlesBack(step.model))
    }

    @Test fun `what is gone is not opened again after a restart`() {
        val nav = Nav(Tab.LIBRARY, listOf(Page.BookPage("gone"), Page.BookPage("b"), Page.SessionPage), Sheet.Log("gone"))
        assertEquals(Nav(Tab.LIBRARY, listOf(Page.BookPage("b"))), reading().send(Msg.Nav.Restore(nav, Lenses())).model.nav)
    }

    @Test fun `the widgets follow the open book and reading mission`() {
        val step = reading()
        assertEquals(WidgetContent("b", "Dune", "Page 0 of 300 · 0%", 0, null, "Today: 130 pages left"), step.cmds.filterIsInstance<Cmd.ShowWidget>().single().content)
        val widget = step.log(60).cmds.filterIsInstance<Cmd.ShowWidget>().single().content
        assertEquals(20, widget.percent)
        assertEquals("Today: 70 pages left", widget.mission)
        val changedGoal = step.send(Msg.Settings.SetGoals(step.state.goals.copy(yearly = null)))
        assertEquals("", changedGoal.cmds.filterIsInstance<Cmd.ShowWidget>().single().content.mission)
        assertTrue(step.send(Msg.Nav.Select(Tab.STATS)).cmds.none { it is Cmd.ShowWidget })
        assertNull(step.send(Msg.Reading.Finish("b", TODAY, null, "")).cmds.filterIsInstance<Cmd.ShowWidget>().single().content.book)
    }

    @Test fun `midnight makes Today another day`() {
        val step = reading()
        val midnight = subscriptions(step.model).filterIsInstance<Sub.Midnight>().single().at
        assertEquals("2026-11-26", step.send(Msg.App.Tick, midnight).model.today)
        assertTrue(subscriptions(step.send(Msg.App.Background).model).isEmpty())
    }

    @Test fun `a session restored from the file goes on counting`() {
        val state = AppState(books = listOf(aBook().copy(readings = listOf(Reading("r", TODAY)))), session = Session("b", NOW - 60_000))
        assertEquals(60, init(Flags(state, emptySet(), NOW, BERLIN, true)).first.sessionSeconds())
    }
}
